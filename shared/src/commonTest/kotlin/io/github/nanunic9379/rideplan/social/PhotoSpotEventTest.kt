package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.profile.PhotoSpot
import io.github.nanunic9379.rideplan.profile.PhotoSpotKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PhotoSpotEventTest {
    private val photographer = PhotoSpot(
        "id1", "Marco", "After the bridge", 45.0, 9.0, kind = PhotoSpotKind.PHOTOGRAPHER, photographer = "Marco",
        activeFromMs = 1_000, activeUntilMs = 9_000, galleryUrl = "https://example.org/gallery",
        shareName = true, shareDetails = true, shareWindow = true, shareGalleryUrl = true,
    )

    private fun event(draft: NostrDraft) = NostrEvent("e".repeat(64), "a".repeat(64), 1, draft.kind, draft.tags, draft.content, "b".repeat(128))

    @Test
    fun photographerRoundTrip() {
        val parsed = PhotoSpotEvent.parse(event(PhotoSpotEvent.draft(photographer)))!!
        assertEquals(PhotoSpotKind.PHOTOGRAPHER, parsed.effectiveKind)
        assertEquals("Marco", parsed.photographer)
        assertEquals(1_000L, parsed.activeFromMs)
        assertEquals(9_000L, parsed.activeUntilMs)
        assertEquals("https://example.org/gallery", parsed.galleryUrl)
        assertNull(parsed.photoUrl)
    }

    @Test
    fun unsharedFieldsStayOut() {
        val draft = PhotoSpotEvent.draft(photographer.copy(shareWindow = false, shareGalleryUrl = false))
        val parsed = PhotoSpotEvent.parse(event(draft))!!
        assertNull(parsed.activeFromMs)
        assertNull(parsed.galleryUrl)
    }

    @Test
    fun photoPlaceKeepsItsLink() {
        val place = PhotoSpot("id2", "Pass", "View", 45.0, 9.0, "https://example.org/a.jpg", kind = PhotoSpotKind.PHOTO, shareName = true, sharePhotoUrl = true)
        val parsed = PhotoSpotEvent.parse(event(PhotoSpotEvent.draft(place)))!!
        assertEquals(PhotoSpotKind.PHOTO, parsed.effectiveKind)
        assertEquals("https://example.org/a.jpg", parsed.photoUrl)
    }

    @Test
    fun devicePictureIsNeverPublished() {
        val place = PhotoSpot("id3", "Pass", "", 45.0, 9.0, null, kind = PhotoSpotKind.PHOTO, photoOnDevice = true, shareName = true)
        val parsed = PhotoSpotEvent.parse(event(PhotoSpotEvent.draft(place)))!!
        assertNull(parsed.photoUrl)
        assertEquals(false, parsed.photoOnDevice)
    }

    @Test
    fun nothingSelectedFails() {
        assertFailsWith<IllegalArgumentException> { PhotoSpotEvent.draft(photographer.copy(shareName = false, shareDetails = false, shareWindow = false, shareGalleryUrl = false)) }
    }
}
