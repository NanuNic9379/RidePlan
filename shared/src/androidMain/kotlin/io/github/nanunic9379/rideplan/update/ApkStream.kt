package io.github.nanunic9379.rideplan.update

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** The byte-level part of the update download, apart from the HTTP connection. */
object ApkStream {
    /**
     * Copies [input] to [output], reporting the percent done when the size is known ([total] > 0)
     * and null otherwise. Returns the SHA-256 of what was copied, as lowercase hex.
     */
    fun copyHashed(input: InputStream, output: OutputStream, total: Long, onProgress: (Int?) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            output.write(buf, 0, n)
            digest.update(buf, 0, n)
            done += n
            onProgress(if (total > 0) (done * 100 / total).toInt() else null)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** A download whose checksum differs from the published one is never installed. */
    fun requireChecksum(actual: String, expected: String) {
        if (actual != expected) throw UpdateException(UpdateError.CHECKSUM)
    }

    /** One update at a time: every file in [dir] but [keep] (older APKs, interrupted downloads) goes. */
    fun clearOthers(dir: File, keep: File) {
        dir.listFiles()?.forEach { if (it != keep) it.delete() }
    }

    /**
     * Copies [input] into the part file next to [file], checks its SHA-256 against [expected] and
     * only then moves it to [file]. Whatever goes wrong, no part file is left behind.
     */
    fun store(input: InputStream, file: File, expected: String, total: Long, onProgress: (Int?) -> Unit): File {
        val partial = File(file.parentFile, file.name + ".part")
        try {
            val actual = partial.outputStream().use { output -> copyHashed(input, output, total, onProgress) }
            requireChecksum(actual, expected)
            if (file.exists() && !file.delete()) throw IOException("Could not replace downloaded APK")
            if (!partial.renameTo(file)) throw IOException("Could not finalize downloaded APK")
            return file
        } catch (e: Throwable) {
            partial.delete()
            throw e
        }
    }
}
