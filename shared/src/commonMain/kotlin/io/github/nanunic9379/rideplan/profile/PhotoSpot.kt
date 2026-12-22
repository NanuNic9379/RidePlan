package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.Serializable

/**
 * The two kinds of saved place (#606, #607). A photographer says "I am here" so riders know where to
 * find them; a photo place is somewhere with a picture. They have different fields, markers and sheets.
 */
@Serializable
enum class PhotoSpotKind { PHOTOGRAPHER, PHOTO }

/** Where a photographer's time window stands at a given moment. */
enum class SpotWindow { ALWAYS, UPCOMING, ACTIVE, ENDED }

/** A locally saved photographer spot or place with a photo. */
@Serializable
data class PhotoSpot(
    val id: String,
    val name: String,
    val details: String = "",
    val lat: Double,
    val lon: Double,
    /** Link to the picture of a [PhotoSpotKind.PHOTO] place (https). */
    val photoUrl: String? = null,
    /** Disabled spots remain saved and can be enabled again on another day. */
    val enabled: Boolean = true,
    /** Public fields are opt-in individually; coordinates are always shared when publishing. */
    val shareName: Boolean = false,
    val shareDetails: Boolean = false,
    val sharePhotoUrl: Boolean = false,
    /** Set only for a spot received from a public Nostr event. */
    val sourceAddress: String? = null,
    val sourceAuthor: String? = null,
    /** Null on spots saved before the two kinds existed: see [effectiveKind]. */
    val kind: PhotoSpotKind? = null,
    /** Who the photographer is (photographer spots). */
    val photographer: String = "",
    /** The time window the photographer is there, in epoch milliseconds; both null = no window. */
    val activeFromMs: Long? = null,
    val activeUntilMs: Long? = null,
    /** Where the photographer will publish the pictures (https), optional. */
    val galleryUrl: String? = null,
    /** A picture picked on this device is stored privately under [id]; it is never published. */
    val photoOnDevice: Boolean = false,
    val shareWindow: Boolean = false,
    val shareGalleryUrl: Boolean = false,
) {
    val point: LatLon get() = LatLon(lat, lon)

    /** Spots saved before the kinds existed keep working: with a picture link they are photo places. */
    val effectiveKind: PhotoSpotKind
        get() = kind ?: if (photoUrl != null || photoOnDevice) PhotoSpotKind.PHOTO else PhotoSpotKind.PHOTOGRAPHER

    val hasPhoto: Boolean get() = photoOnDevice || photoUrl != null

    fun windowAt(nowMs: Long): SpotWindow {
        val from = activeFromMs
        val until = activeUntilMs
        return when {
            from == null && until == null -> SpotWindow.ALWAYS
            from != null && nowMs < from -> SpotWindow.UPCOMING
            until != null && nowMs > until -> SpotWindow.ENDED
            else -> SpotWindow.ACTIVE
        }
    }
}

/** Rules for pictures that come from a link: nothing loads unless it passes these. */
object PhotoLinks {
    const val MAX_URL_LENGTH = 2048
    const val MAX_BYTES = 4 * 1024 * 1024
    const val CONNECT_TIMEOUT_MS = 10_000
    const val READ_TIMEOUT_MS = 20_000

    /** Only https, no spaces or control characters, no credentials in the address. */
    fun isAllowed(url: String): Boolean {
        if (!url.startsWith("https://") || url.length !in 9..MAX_URL_LENGTH) return false
        if (url.any { it <= ' ' || it == '\u007F' }) return false
        val host = url.removePrefix("https://").substringBefore('/').substringBefore('?').substringBefore('#')
        return host.isNotEmpty() && '@' !in host
    }

    /** The host shown to the rider ("this loads from ..."), or null when the link is not allowed. */
    fun host(url: String): String? =
        if (isAllowed(url)) url.removePrefix("https://").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':') else null

    /** Magic numbers of the formats Android's decoder reads: JPEG, PNG, WebP, GIF. */
    fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        fun b(i: Int) = bytes[i].toInt() and 0xFF
        val jpeg = b(0) == 0xFF && b(1) == 0xD8 && b(2) == 0xFF
        val png = b(0) == 0x89 && b(1) == 0x50 && b(2) == 0x4E && b(3) == 0x47
        val gif = b(0) == 'G'.code && b(1) == 'I'.code && b(2) == 'F'.code
        val webp = b(0) == 'R'.code && b(1) == 'I'.code && b(2) == 'F'.code && b(3) == 'F'.code && b(8) == 'W'.code && b(9) == 'E'.code
        return jpeg || png || gif || webp
    }
}

/** The spots the map draws: enabled ones whose own layer switch is on (#607). */
fun ProfileData.visiblePhotoSpots(): List<PhotoSpot> = photoSpots.filter {
    it.enabled && if (it.effectiveKind == PhotoSpotKind.PHOTOGRAPHER) settings.photographerSpots else settings.photoSpots
}

/** Saving the first spot of a kind turns its layer on, so a new spot is never invisible (#607). */
fun ProfileData.savePhotoSpotAndShow(spot: PhotoSpot): ProfileData {
    val saved = savePhotoSpot(spot)
    return if (spot.effectiveKind == PhotoSpotKind.PHOTOGRAPHER) saved.copy(settings = saved.settings.copy(photographerSpots = true))
    else saved.copy(settings = saved.settings.copy(photoSpots = true))
}
