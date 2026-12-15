package io.github.nanunic9379.rideplan.social

import fr.acinq.secp256k1.Secp256k1

/**
 * Where the 32-byte secret key of the rider lives on the phone (#95). The Android version wraps
 * it with a hardware-backed Keystore key; tests use a fake. Never log or copy what it returns.
 */
interface KeyVault {
    /** True when a key is stored (it may still fail to unwrap, see [load]). */
    fun exists(): Boolean

    /** The secret key, or null when there is none or it cannot be unwrapped any more. */
    fun load(): ByteArray?

    fun save(secret: ByteArray)

    fun delete()
}

/** [SignerInfo.packageName] of the key kept on this phone: no signer app is involved. */
const val LOCAL_SIGNER = "rideplan.local-key"

val SignerInfo.isLocal: Boolean get() = packageName == LOCAL_SIGNER

/**
 * A Nostr key generated and kept on this phone (#95), for riders without a signer app. It signs
 * with the same library that checks signatures. [random] must be cryptographically secure
 * (java.security.SecureRandom on Android).
 */
class LocalNostrSigner(private val vault: KeyVault, private val random: (Int) -> ByteArray) : NostrSigner {
    /** There is no signer app here: the app-based [NostrSigner] answers this. */
    override fun installed(): Boolean = false

    /** A key is stored and can be unwrapped. */
    fun exists(): Boolean {
        val secret = vault.load() ?: return false
        secret.fill(0)
        return true
    }

    /** The existing key, or a new one when there is none. */
    override suspend fun connect(): SignerInfo? {
        val secret = vault.load() ?: generate() ?: return null
        return try {
            SignerInfo(publicKey(secret), LOCAL_SIGNER)
        } catch (_: Exception) {
            null
        } finally {
            secret.fill(0)
        }
    }

    override suspend fun sign(unsignedJson: String, id: String, signer: SignerInfo): String? {
        if (!signer.isLocal) return null
        val message = id.unhex(32) ?: return null
        val secret = vault.load() ?: return null
        return try {
            if (publicKey(secret) != signer.pubkey) null
            else Secp256k1.signSchnorr(message, secret, random(32)).hex()
        } catch (_: Exception) {
            null
        } finally {
            secret.fill(0)
        }
    }

    override fun isInstalled(packageName: String): Boolean = packageName != LOCAL_SIGNER || exists()

    /** Forgets the key for good: there is no copy to restore it from. */
    fun delete() = vault.delete()

    private fun generate(): ByteArray? {
        val secret = generateSequence { random(32) }.take(16).firstOrNull { it.size == 32 && Secp256k1.secKeyVerify(it) } ?: return null
        return try {
            vault.save(secret)
            secret.copyOf()
        } catch (_: Exception) {
            null
        } finally {
            secret.fill(0)
        }
    }

    private fun publicKey(secret: ByteArray): String =
        Secp256k1.pubKeyCompress(Secp256k1.pubkeyCreate(secret)).copyOfRange(1, 33).hex()
}

/**
 * The two ways to hold the key, one active at a time: a signer app such as Amber (NIP-55)
 * or the key on this phone. The signer in use is told apart by [SignerInfo.packageName].
 */
class SignerRouter(private val app: NostrSigner, val local: LocalNostrSigner) : NostrSigner {
    override fun installed(): Boolean = app.installed()

    override suspend fun connect(): SignerInfo? = app.connect()

    override suspend fun sign(unsignedJson: String, id: String, signer: SignerInfo): String? =
        (if (signer.isLocal) local else app).sign(unsignedJson, id, signer)

    override fun isInstalled(packageName: String): Boolean =
        if (packageName == LOCAL_SIGNER) local.isInstalled(packageName) else app.isInstalled(packageName)
}
