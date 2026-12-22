package io.github.nanunic9379.rideplan

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import io.github.nanunic9379.rideplan.profile.InstagramLink
import io.github.nanunic9379.rideplan.profile.PhotoLinks
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pictures of photo places (#606). Gallery pictures are decoded, shrunk to [MAX_SIDE] pixels and
 * encoded again, which drops EXIF, location and camera details, then kept in the app's private
 * folder. Pictures from a link are fetched with one plain GET: https only, no cookies, no app
 * details, a size and time limit, and no redirect to anything but https.
 */
internal object PhotoSpotFiles {
    private const val MAX_SIDE = 1280
    private const val MAX_REDIRECTS = 3

    private fun dir(root: File) = File(root, "photo-spots")

    private fun file(root: File, id: String): File? =
        id.takeIf { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '-' || c == '_' } }?.let { File(dir(root), "$it.jpg") }

    fun store(resolver: ContentResolver, root: File, id: String, uri: Uri): Boolean = runCatching {
        val target = file(root, id) ?: return false
        val bitmap = decode(resolver, uri) ?: return false
        dir(root).mkdirs()
        val out = ByteArrayOutputStream()
        // Encoding a new bitmap keeps nothing of the original file.
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)) return false
        target.writeBytes(out.toByteArray())
        true
    }.getOrDefault(false)

    fun load(root: File, id: String): ByteArray? = runCatching { file(root, id)?.takeIf { it.isFile }?.readBytes() }.getOrNull()

    fun delete(root: File, id: String) {
        runCatching { file(root, id)?.delete() }
    }

    fun wipe(root: File) {
        dir(root).deleteRecursively()
    }

    private fun decode(resolver: ContentResolver, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longest
                    decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    /** The picture behind [url]; an Instagram post link goes through its public media and embed addresses. */
    fun download(url: String): ByteArray? {
        val media = InstagramLink.mediaUrl(url) ?: return downloadPicture(url)
        downloadPicture(media)?.let { return it }
        val page = InstagramLink.embedUrl(url)?.let { downloadText(it) } ?: return null
        return InstagramLink.pictureInEmbed(page)?.let { downloadPicture(it) }
    }

    private fun downloadText(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = PhotoLinks.CONNECT_TIMEOUT_MS
            readTimeout = PhotoLinks.READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("User-Agent", "RidePlan")
            setRequestProperty("Accept", "text/html")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
            conn.inputStream.use { it.readNBytes(1_000_000).toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /** The picture behind [url], or null when it is not allowed, too big, slow, or not an image. */
    private fun downloadPicture(url: String): ByteArray? = runCatching {
        var current = url
        repeat(MAX_REDIRECTS + 1) {
            if (!PhotoLinks.isAllowed(current)) return null
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = PhotoLinks.CONNECT_TIMEOUT_MS
                readTimeout = PhotoLinks.READ_TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", "RidePlan")
                setRequestProperty("Accept", "image/*")
            }
            try {
                val code = conn.responseCode
                if (code in 301..308 && code != 304) {
                    current = conn.getHeaderField("Location")?.let { URL(URL(current), it).toString() } ?: return null
                    return@repeat
                }
                if (code != HttpURLConnection.HTTP_OK) return null
                if (conn.contentLengthLong > PhotoLinks.MAX_BYTES) return null
                val buf = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val chunk = ByteArray(8192)
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        buf.write(chunk, 0, n)
                        if (buf.size() > PhotoLinks.MAX_BYTES) throw IOException("picture too big")
                    }
                }
                return buf.toByteArray().takeIf(PhotoLinks::looksLikeImage)
            } finally {
                conn.disconnect()
            }
        }
        null
    }.getOrNull()
}
