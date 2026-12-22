package io.github.nanunic9379.rideplan.personal

/**
 * What only the platform can do for the pictures of photo places (#606).
 * A picture from the gallery is shrunk and stored privately under the place's id; it is never
 * published. A picture from a link is one plain GET with limits, see
 * [io.github.nanunic9379.rideplan.profile.PhotoLinks].
 */
class PhotoSpotPhotos(
    /** Opens the system photo picker and stores the choice under the id; false when nothing was stored. */
    val pick: suspend (id: String) -> Boolean,
    /** The stored picture of the id, or null. */
    val load: suspend (id: String) -> ByteArray?,
    /** One GET of an allowed https link: no cookies, no app details, size and time limits; null on any failure. */
    val download: suspend (url: String) -> ByteArray?,
    /** Removes the stored picture of the id, if any. */
    val delete: (id: String) -> Unit,
)
