package io.github.nanunic9379.rideplan.profile

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * One file written so that a crash, a full disk or a failed rename never loses the last good copy.
 * The new content goes to `name.new`, is flushed to the storage (fsync) and only then moved over
 * the file; the original is never deleted first. With [keepBackup] the previous copy is also kept
 * as `name.bak`, the last resort when the file is found damaged.
 */
class DurableFile(val file: File, private val keepBackup: Boolean = false) {
    private val pending = File(file.path + ".new")
    private val backup = File(file.path + ".bak")

    fun write(text: String) = write(text.toByteArray(Charsets.UTF_8))

    fun write(bytes: ByteArray) {
        file.absoluteFile.parentFile?.mkdirs()
        FileOutputStream(pending).use { out ->
            out.write(bytes)
            out.flush()
            out.fd.sync()
        }
        if (keepBackup && file.length() > 0) runCatching { file.copyTo(backup, overwrite = true) }
        try {
            Files.move(pending.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(pending.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (e: IOException) {
            throw IOException("cannot replace ${file.name}: the old file is untouched", e)
        }
    }

    /** The file as it is, null when it does not exist. */
    fun readText(): String? = file.takeIf { it.isFile }?.readText(Charsets.UTF_8)

    fun readBytes(): ByteArray? = file.takeIf { it.isFile }?.readBytes()

    /** The other copies, newest first: a finished write that was not moved yet, then the backup. */
    fun fallbackTexts(): List<String> =
        listOf(pending, backup).mapNotNull { f -> runCatching { f.takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull() }
            .filter { it.isNotBlank() }

    /** Deletes the backup and the unfinished write; [file] stays. */
    fun deleteCopies() {
        pending.delete(); backup.delete()
    }

    fun delete() {
        file.delete(); pending.delete(); backup.delete()
    }
}

/**
 * The profile file on the phone with its recovery copies. Damaged files are kept aside as
 * `profile-rovinato-<time>.json` (at most [MAX_ROVINATO], the oldest go first).
 */
class ProfileFiles(private val dir: File) {
    private val main = DurableFile(File(dir, "profile.json"), keepBackup = true)

    fun read(): String? = main.readText()
    fun write(text: String) = main.write(text)
    fun fallbacks(): List<String> = main.fallbackTexts()

    private val wipeMarker = File(dir, "profile.wipe")

    /** True when a "Delete all data" was started and not finished (see [ProfileStore]). */
    fun wipePending(): Boolean = wipeMarker.exists()

    fun markWipe(on: Boolean) {
        if (on) {
            dir.mkdirs()
            FileOutputStream(wipeMarker).use { it.write(1); it.fd.sync() }
        } else wipeMarker.delete()
    }

    private val extrasMarker = File(dir, "profile.wipe.extras")

    /** True when the extras of a wipe (outside the profile) did not finish; a marker apart from [wipePending]. */
    fun extrasPending(): Boolean = extrasMarker.exists()

    fun markExtras(on: Boolean) {
        if (on) {
            dir.mkdirs()
            FileOutputStream(extrasMarker).use { it.write(1); it.fd.sync() }
        } else extrasMarker.delete()
    }

    /** Removes the backup, the unfinished write and the damaged copies, keeping only `profile.json` ("Delete all data"). */
    fun deleteCopies() {
        main.deleteCopies()
        rovinato().forEach { it.delete() }
    }

    fun setAside(text: String, time: Long = System.currentTimeMillis()) {
        File(dir, "$ROVINATO$time.json").writeText(text)
        val old = rovinato().sortedWith(compareBy({ it.name.length }, { it.name }))
        old.dropLast(MAX_ROVINATO).forEach { it.delete() }
    }

    fun rovinato(): List<File> = dir.listFiles { f -> f.name.startsWith(ROVINATO) }.orEmpty().toList()

    companion object {
        const val ROVINATO = "profile-rovinato-"
        const val MAX_ROVINATO = 3
    }
}
