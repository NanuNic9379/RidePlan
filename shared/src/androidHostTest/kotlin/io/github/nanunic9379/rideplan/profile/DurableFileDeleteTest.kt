package io.github.nanunic9379.rideplan.profile

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** #892: deleting a kept file (a group's pictures) leaves no half-written or backup copy behind. */
class DurableFileDeleteTest {
    @Test
    fun deleteRemovesTheFileItsPendingAndItsBackupCopy() {
        val dir = Files.createTempDirectory("durable-delete").toFile()
        try {
            val main = File(dir, "g1.json")
            val f = DurableFile(main, keepBackup = true)
            f.write("one")
            f.write("two")
            File(main.path + ".new").writeText("half")
            assertTrue(File(main.path + ".bak").exists() && File(main.path + ".new").exists())
            f.delete()
            assertFalse(main.exists() || File(main.path + ".new").exists() || File(main.path + ".bak").exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
