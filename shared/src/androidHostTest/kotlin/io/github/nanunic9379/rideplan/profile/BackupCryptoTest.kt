package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Optional password for the manual backup file (#174). */
class BackupCryptoTest {
    private fun store() = ProfileStore(read = { null }, write = {}, now = { 1_000L })

    @Test
    fun roundTripWithPassword() {
        val source = store()
        val text = source.backupText("correct horse")
        assertTrue(BackupCrypto.isEncrypted(text))
        assertFalse(text.contains("privateZones\":["), "the profile must not be readable in the file")
        assertEquals(ProfileStore.encode(source.data), BackupCrypto.decrypt(text, "correct horse"))

        val target = store()
        assertNull(target.restoreFile(text))
        assertEquals(text, target.passwordNeeded, "an encrypted file asks for its password")
        assertIs<BackupNotice.Restored>(target.restoreFile(text, "correct horse"))
        assertNull(target.passwordNeeded)
    }

    @Test
    fun eachBackupHasItsOwnSaltAndNonce() {
        val s = store()
        assertTrue(s.backupText("password1") != s.backupText("password1"))
    }

    @Test
    fun wrongPasswordFailsCleanly() {
        val s = store()
        val text = s.backupText("right-password")
        assertEquals(BackupNotice.WrongPassword, s.restoreFile(text, "wrong-password"))
        assertNotNull(runCatching { BackupCrypto.decrypt(text, "wrong-password") }.exceptionOrNull() as? WrongBackupPasswordException)
    }

    @Test
    fun changedFileFailsCleanly() {
        val s = store()
        val text = s.backupText("right-password").replace("\"iterations\":310000", "\"iterations\":310001")
        assertEquals(BackupNotice.WrongPassword, s.restoreFile(text, "right-password"))
    }

    @Test
    fun plainBackupStillRestores() {
        val s = store()
        val text = s.backupText()
        assertFalse(BackupCrypto.isEncrypted(text))
        assertIs<BackupNotice.Restored>(s.restoreFile(text))
        assertNull(s.passwordNeeded)
        assertEquals(BackupNotice.Failed, s.restoreFile("not a backup"))
    }
}
