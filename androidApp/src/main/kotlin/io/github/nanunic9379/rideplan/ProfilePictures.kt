package io.github.nanunic9379.rideplan

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import io.github.nanunic9379.rideplan.live.RiderPicture
import java.io.ByteArrayOutputStream

/**
 * The profile picture for group rides, made from a photo the rider picked: turned upright, the
 * centred square cut out, scaled to [RiderPicture.SIZE_PX] and encoded again (WebP, JPEG before
 * Android 11) at the quality that fits [RiderPicture.TARGET_BYTES]. Encoding a new bitmap keeps
 * nothing of the original file: no EXIF, no location, no camera details. Nothing is logged.
 */
internal object ProfilePictures {

    /** The picture of [uri], or null when the photo cannot be read. Off the main thread. */
    fun thumbnail(resolver: ContentResolver, uri: Uri): RiderPicture? = runCatching {
        val photo = decode(resolver, uri) ?: return null
        val crop = RiderPicture.centerSquare(photo.width, photo.height)
        val square = Bitmap.createBitmap(photo, crop.left, crop.top, crop.size, crop.size)
        val small = Bitmap.createScaledBitmap(square, RiderPicture.SIZE_PX, RiderPicture.SIZE_PX, true)
        encode(small)
    }.getOrNull()

    private fun encode(bitmap: Bitmap): RiderPicture? {
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG
        var last: ByteArray? = null
        for (quality in intArrayOf(80, 70, 60, 50, 40, 30)) {
            val out = ByteArrayOutputStream()
            if (!bitmap.compress(format, quality, out)) return null
            last = out.toByteArray()
            if (last.size <= RiderPicture.TARGET_BYTES) break
        }
        return RiderPicture.of(last)
    }

    /** The photo, upright and already reduced to a few times the thumbnail size. */
    private fun decode(resolver: ContentResolver, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder applies the EXIF orientation itself.
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val degrees = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (degrees == 0f) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    }

    /** A power of two that keeps the short side at least twice the thumbnail. */
    private fun sampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (minOf(width, height) / (sample * 2) >= RiderPicture.SIZE_PX * 2) sample *= 2
        return sample
    }
}
