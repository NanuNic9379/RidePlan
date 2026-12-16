package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.profile.ProfileStore
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Nostr key kept on the phone (#95): the Keystore is replaced by a fake vault. No network. */
class LocalNostrSignerTest {

    private class FakeVault : KeyVault {
        var secret: ByteArray? = null
        var broken = false
        override fun exists() = secret != null
        override fun load(): ByteArray? = if (broken) null else secret?.copyOf()
        override fun save(secret: ByteArray) { this.secret = secret.copyOf() }
        override fun delete() { secret = null }
    }

    private fun signer(vault: KeyVault, seed: Int = 7) = Random(seed).let { r -> LocalNostrSigner(vault) { n -> r.nextBytes(n) } }

    private val draft = NostrDraft(1, listOf(listOf("t", "rideplan")), "hello")
    private val at = 1_700_000_000L

    @Test
    fun signsAndVerifies() = runBlocking {
        val vault = FakeVault()
        val local = signer(vault)
        val info = assertNotNull(local.connect())
        assertTrue(info.isLocal)
        assertTrue(info.npub.startsWith("npub1"))
        val id = NostrEvent.idOf(draft, info.pubkey, at)
        val answer = assertNotNull(local.sign(draft.toUnsignedJson(at, info.pubkey), id, info))
        val event = assertNotNull(Signing.signedEvent(answer, draft, info.pubkey, at, Secp256k1Verifier))
        assertTrue(event.verify())
        // A signature from this key does not verify for another author.
        assertNull(Signing.signedEvent(answer, draft, "22".repeat(32), at, Secp256k1Verifier))
    }

    @Test
    fun keyIsKeptAndReused() = runBlocking {
        val vault = FakeVault()
        val first = assertNotNull(signer(vault, 1).connect())
        assertEquals(32, vault.secret!!.size)
        // A new run of the app (another random source) finds the same key.
        val again = assertNotNull(signer(vault, 2).connect())
        assertEquals(first.pubkey, again.pubkey)
    }

    @Test
    fun refusesOtherKeysAndBadIds() = runBlocking {
        val local = signer(FakeVault())
        val info = assertNotNull(local.connect())
        val id = NostrEvent.idOf(draft, info.pubkey, at)
        assertNull(local.sign("{}", id, info.copy(pubkey = "33".repeat(32))))
        assertNull(local.sign("{}", id, info.copy(packageName = "com.example.signer")))
        assertNull(local.sign("{}", "zz", info))
    }

    @Test
    fun deletedOrLostKeyCannotSign() = runBlocking {
        val vault = FakeVault()
        val local = signer(vault)
        val info = assertNotNull(local.connect())
        val id = NostrEvent.idOf(draft, info.pubkey, at)
        assertTrue(local.isInstalled(LOCAL_SIGNER))
        vault.broken = true
        assertFalse(local.isInstalled(LOCAL_SIGNER))
        assertNull(local.sign("{}", id, info))
        vault.broken = false
        local.delete()
        assertFalse(local.exists())
        assertNull(local.sign("{}", id, info))
    }

    private class FakeApp : NostrSigner {
        override fun installed() = true
        override suspend fun connect() = SignerInfo("44".repeat(32), "com.example.signer", "Example")
        override suspend fun sign(unsignedJson: String, id: String, signer: SignerInfo): String? = "app"
    }

    private fun service(vault: FakeVault, seed: Int = 7): NostrService =
        NostrService(
            SocialStore({ null }, {}),
            ProfileStore(read = { null }, write = {}, now = { 1_700_000_000_000L }),
            SignerRouter(FakeApp(), signer(vault, seed)),
            RelayPool(RelayTransport { _, _ -> error("offline") }, timeoutMs = 300),
        )

    @Test
    fun oneSignerAtATime() = runBlocking {
        val vault = FakeVault()
        val s = service(vault)
        assertTrue(s.canCreateLocalKey)
        assertTrue(s.createLocalKey())
        assertTrue(s.data.signer!!.isLocal)
        // While the local key is active neither option can replace it.
        assertFalse(s.connectSigner())
        assertFalse(s.createLocalKey())
        assertTrue(s.data.signer!!.isLocal)
        // Deleting forgets the key; then Amber can be connected.
        s.deleteLocalKey()
        assertNull(s.data.signer)
        assertNull(vault.secret)
        assertTrue(s.connectSigner())
        assertEquals("com.example.signer", s.data.signer!!.packageName)
        assertFalse(s.createLocalKey())
        // Deleting the (absent) local key does not touch the Amber connection.
        s.deleteLocalKey()
        assertEquals("com.example.signer", s.data.signer!!.packageName)
    }

    @Test
    fun lostKeyDisconnectsTheSigner() = runBlocking {
        val vault = FakeVault()
        val s = service(vault)
        assertTrue(s.createLocalKey())
        assertFalse(s.checkSigner())
        vault.broken = true
        assertTrue(s.checkSigner())
        assertNull(s.data.signer)
    }

    @Test
    fun keyDirectoryIsExcludedFromBackups() {
        val rules = File("../androidApp/src/main/res/xml/data_extraction_rules.xml").readText()
        val old = File("../androidApp/src/main/res/xml/backup_rules.xml").readText()
        val keys = Regex("""<exclude\s+domain="file"\s+path="keys"\s*/>""")
        // Once in each of cloud-backup and device-transfer, and once for Android 11 and older.
        assertEquals(2, keys.findAll(rules).count())
        assertEquals(1, keys.findAll(old).count())
        // The vault writes under files/keys.
        val vault = File("../androidApp/src/main/kotlin/io/github/nanunic9379/rideplan/AndroidKeyVault.kt").readText()
        assertTrue(vault.contains("const val DIR = \"keys\""))
        val manifest = File("../androidApp/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:allowBackup=\"false\""))
    }

    /** #96: a code made on phone A opens on phone B and gives the same npub; nothing changes before the confirmation. */
    @Test
    fun backupFromOnePhoneRestoresTheSameIdentityOnAnother() = runBlocking {
        val phoneA = service(FakeVault())
        assertTrue(phoneA.createLocalKey())
        val npubA = phoneA.data.signer!!.npub
        val code = assertNotNull(phoneA.exportEncryptedKey("blue-moto-road-26"))
        assertTrue(code.startsWith("ncryptsec1"))

        val vaultB = FakeVault()
        val phoneB = service(vaultB, seed = 99)
        assertTrue(phoneB.createLocalKey())
        val before = phoneB.data.signer!!.npub
        assertTrue(before != npubA)

        assertTrue(phoneB.openKeyBackup(code, "wrong password") is NostrService.RestoreOutcome.WrongPassword)
        assertTrue(phoneB.openKeyBackup("ncryptsec1abc", "blue-moto-road-26") is NostrService.RestoreOutcome.Invalid)
        val ready = phoneB.openKeyBackup(code, "blue-moto-road-26") as NostrService.RestoreOutcome.Ready
        assertEquals(npubA, ready.pending.npub)
        // Opening the code changed nothing yet.
        assertEquals(before, phoneB.data.signer!!.npub)

        assertTrue(phoneB.restoreKey(ready.pending))
        assertEquals(npubA, phoneB.data.signer!!.npub)
        assertTrue(phoneB.data.signer!!.isLocal)
        // And it signs as the restored identity.
        val info = phoneB.data.signer!!
        val id = NostrEvent.idOf(draft, info.pubkey, at)
        val answer = assertNotNull(phoneB.signer!!.sign(draft.toUnsignedJson(at, info.pubkey), id, info))
        assertTrue(assertNotNull(Signing.signedEvent(answer, draft, info.pubkey, at, Secp256k1Verifier)).verify())
    }

    @Test
    fun plainKeyIsTheNsecOfTheSameKey() = runBlocking {
        val s = service(FakeVault())
        assertTrue(s.createLocalKey())
        val nsec = assertNotNull(s.exportPlainKey())
        assertTrue(nsec.startsWith("nsec1"))
        assertEquals(s.data.signer!!.pubkey, publicKeyOf(assertNotNull(Nsec.decode(nsec))))
    }
}
