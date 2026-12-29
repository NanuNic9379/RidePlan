package io.github.nanunic9379.rideplan

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * Road data packs on the phone's storage (#1031). A pack counts as installed once its name is in a list: if the
 * phone switches off before the system has written its files, the list may survive while the files are cut short.
 */
object PackDisk {
    /** Writes [file] and returns only when its content is on the storage, not just in memory. */
    fun <T> write(file: File, append: Boolean = false, block: (OutputStream) -> T): T =
        FileOutputStream(file, append).use { out ->
            val buffered = out.buffered(1 shl 16)
            block(buffered).also {
                buffered.flush()
                out.fd.sync()
            }
        }

    fun writeText(file: File, text: String, append: Boolean = false) = write(file, append) { it.write(text.encodeToByteArray()) }

    /**
     * The files of a pack hold less than the [tileBytes] they were published with: some are cut short or gone.
     * [list]: the names of its files in [tiles]; without it (data from before #418) nothing can be said.
     */
    fun isShort(list: File, tiles: File, tileBytes: Long): Boolean {
        val names = runCatching { list.takeIf { it.isFile }?.readLines() }.getOrNull() ?: return false
        return names.map { it.trim() }.filter { it.isNotEmpty() }.sumOf { File(tiles, it).length() } < tileBytes
    }
}
