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
        return host.isNotEmpty() && '@' !in host && !isLocalHost(host)
    }

    /**
     * True for an address that only means something on the rider's own network or phone: localhost,
     * *.local, loopback, private, link-local and unspecified IPv4/IPv6, and numeric spellings of
     * those. Judged on the text of [authority] (host with an optional port), without any lookup.
     */
    fun isLocalHost(authority: String): Boolean {
        val host = (if (authority.startsWith("[")) authority.substring(1).substringBefore(']') else authority.substringBefore(':'))
            .lowercase().trimEnd('.')
        if (host.isEmpty()) return true
        if (':' in host) return isLocalIpv6(host)
        if (host == "localhost" || host.endsWith(".localhost") || host == "local" || host.endsWith(".local") ||
            host.endsWith(".internal") || host.endsWith(".lan") || host.endsWith(".home.arpa")
        ) return true
        val parts = host.split('.')
        val last = parts.last()
        // A numeric last label is an address, not a name; anything but a plain a.b.c.d is an odd spelling
        // (2130706433, 0x7f.1, 127.1) that the network stack would still read as an address.
        if (last.all { it.isDigit() } || last.startsWith("0x")) {
            if (parts.size != 4 || parts.any { it.isEmpty() || it.length > 3 || !it.all { c -> c.isDigit() } }) return true
            val o = parts.map { it.toInt() }
            if (o.any { it > 255 }) return true
            return o[0] == 0 || o[0] == 10 || o[0] == 127 ||
                (o[0] == 169 && o[1] == 254) ||
                (o[0] == 172 && o[1] in 16..31) ||
                (o[0] == 192 && o[1] == 168) ||
                (o[0] == 100 && o[1] in 64..127)
        }
        return false
    }

    private fun isLocalIpv6(host: String): Boolean {
        val h = host.substringBefore('%')
        if (h == "::" || h == "::1") return true
        // IPv4-mapped or compatible forms hide an IPv4 address: not judged here, refused.
        if (h.startsWith("::ffff:") || h.startsWith("0:0:0:0:0:ffff:") || h.startsWith("64:ff9b:")) return true
        val first = h.substringBefore(':')
        if (first.isEmpty()) return true
        val w = first.toIntOrNull(16) ?: return true
        return (w and 0xFE00) == 0xFC00 || (w and 0xFFC0) == 0xFE80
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

/**
 * Instagram post links are web pages, not pictures. Without a login or API token the public
 * `/p/<code>/media/?size=l` address redirects to the picture itself, and the public `/embed/` page
 * carries the same picture as a fallback (checked with curl, no cookies, any User-Agent).
 */
object InstagramLink {
    private val hosts = setOf("instagram.com", "www.instagram.com", "m.instagram.com", "instagr.am", "www.instagr.am")
    private val kinds = setOf("p", "reel", "reels", "tv")
    private val code = Regex("[A-Za-z0-9_-]{5,40}")

    /** The post's short code for an address like instagram.com/p/CODE/, /reel/CODE, instagr.am/p/CODE?x=y, or null. */
    fun postCode(url: String): String? {
        if (!PhotoLinks.isAllowed(url)) return null
        val rest = url.removePrefix("https://")
        val host = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').lowercase()
        if (host !in hosts) return null
        val segments = rest.substringAfter('/', "").substringBefore('?').substringBefore('#').split('/').filter { it.isNotEmpty() }
        // Posts on a profile look like /<user>/p/CODE/ or /<user>/reel/CODE/.
        val at = segments.indexOfFirst { it in kinds }
        if (at < 0 || at > 1) return null
        return segments.getOrNull(at + 1)?.takeIf { code.matches(it) }
    }

    fun isInstagram(url: String): Boolean = postCode(url) != null

    /** The address that redirects to the picture of the post. */
    fun mediaUrl(url: String): String? = postCode(url)?.let { "https://www.instagram.com/p/$it/media/?size=l" }

    /** The public embed page of the post, used when the media address does not answer. */
    fun embedUrl(url: String): String? = postCode(url)?.let { "https://www.instagram.com/p/$it/embed/" }

    /** The picture address inside an embed page, or null when the page has none. */
    fun pictureInEmbed(html: String): String? {
        val tag = Regex("""<img[^>]*class="[^"]*EmbeddedMediaImage[^"]*"[^>]*>""").find(html)?.value ?: return null
        val src = Regex("""src="([^"]+)"""").find(tag)?.groupValues?.get(1) ?: return null
        val clean = src.replace("&amp;", "&").replace("&#038;", "&")
        return clean.takeIf { PhotoLinks.isAllowed(it) }
    }
}

/** The spots the map draws: enabled ones whose own layer switch is on (#607). */
fun ProfileData.visiblePhotoSpots(): List<PhotoSpot> = photoSpots.filter {
    it.enabled && if (it.effectiveKind == PhotoSpotKind.PHOTOGRAPHER) settings.photographerSpots else settings.photoSpots
}

/**
 * Saving a spot turns its layer on, so a spot the rider can see saved is never invisible (#607, #844): a new spot, an
 * edit that moves it to the other kind, a spot switched on again, a followed one. A switched-off spot changes no layer.
 */
fun ProfileData.savePhotoSpotAndShow(spot: PhotoSpot): ProfileData {
    val saved = savePhotoSpot(spot)
    if (!spot.enabled) return saved
    return if (spot.effectiveKind == PhotoSpotKind.PHOTOGRAPHER) saved.copy(settings = saved.settings.copy(photographerSpots = true))
    else saved.copy(settings = saved.settings.copy(photoSpots = true))
}
