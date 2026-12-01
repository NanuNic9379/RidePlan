package io.github.nanunic9379.rideplan.log

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * The ride recording files (#296, #344) in [dir], a folder of the app's private storage
 * (filesDir/recording). The Android backup rules exclude all of the app's files, and the rider's
 * own backup contains only the profile: these files never leave the phone on their own.
 */
class DirRecordingFiles(private val dir: File) : RecordingFiles {
    private fun file(name: String) = File(dir, name)

    override fun create(name: String): RecordingOutput? {
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val stream = BufferedOutputStream(FileOutputStream(file(name), false))
        return object : RecordingOutput {
            override fun write(bytes: ByteArray, length: Int) {
                stream.write(bytes, 0, length)
                // Written through now: if the app is killed the file still has everything up to here.
                stream.flush()
            }

            override fun close() = stream.close()
        }
    }

    override fun read(name: String): ByteArray? = file(name).takeIf { it.isFile }?.readBytes()

    override fun size(name: String): Long? = file(name).takeIf { it.isFile }?.length()

    override fun delete(name: String) {
        file(name).delete()
    }

    override fun replace(from: String, to: String): Boolean {
        val source = file(from)
        if (!source.isFile) return false
        val target = file(to)
        if (source.renameTo(target)) return true
        target.delete()
        return source.renameTo(target)
    }
}
