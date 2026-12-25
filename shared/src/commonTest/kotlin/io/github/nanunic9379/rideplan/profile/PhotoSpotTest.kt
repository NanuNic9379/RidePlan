package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoSpotTest {
    private fun data(vararg spots: PhotoSpot) = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), photoSpots = spots.toList())

    private fun spot(id: String = "a", kind: PhotoSpotKind? = null, url: String? = null, device: Boolean = false, from: Long? = null, until: Long? = null) =
        PhotoSpot(id, "Spot", lat = 45.0, lon = 9.0, photoUrl = url, kind = kind, photoOnDevice = device, activeFromMs = from, activeUntilMs = until)

    @Test
    fun oldSpotWithLinkIsAPhotoPlace() {
        assertEquals(PhotoSpotKind.PHOTO, spot(url = "https://example.org/a.jpg").effectiveKind)
    }

    @Test
    fun oldSpotWithoutPictureIsAPhotographer() {
        assertEquals(PhotoSpotKind.PHOTOGRAPHER, spot().effectiveKind)
    }

    @Test
    fun devicePictureMakesAPhotoPlace() {
        assertEquals(PhotoSpotKind.PHOTO, spot(device = true).effectiveKind)
        assertTrue(spot(device = true).hasPhoto)
    }

    @Test
    fun chosenKindWins() {
        assertEquals(PhotoSpotKind.PHOTOGRAPHER, spot(kind = PhotoSpotKind.PHOTOGRAPHER, url = "https://example.org/a.jpg").effectiveKind)
    }

    @Test
    fun windowStates() {
        val s = spot(from = 1_000, until = 2_000)
        assertEquals(SpotWindow.UPCOMING, s.windowAt(999))
        assertEquals(SpotWindow.ACTIVE, s.windowAt(1_000))
        assertEquals(SpotWindow.ACTIVE, s.windowAt(2_000))
        assertEquals(SpotWindow.ENDED, s.windowAt(2_001))
        assertEquals(SpotWindow.ALWAYS, spot().windowAt(5))
    }

    @Test
    fun windowWithoutEndStaysActive() {
        assertEquals(SpotWindow.ACTIVE, spot(from = 10).windowAt(1_000_000))
    }

    @Test
    fun onlyHttpsLinksAreAllowed() {
        assertTrue(PhotoLinks.isAllowed("https://img.example.org/a.jpg?x=1"))
        assertFalse(PhotoLinks.isAllowed("http://img.example.org/a.jpg"))
        assertFalse(PhotoLinks.isAllowed("file:///sdcard/a.jpg"))
        assertFalse(PhotoLinks.isAllowed("https://"))
        assertFalse(PhotoLinks.isAllowed("https://exa mple.org/a.jpg"))
        assertFalse(PhotoLinks.isAllowed("https://user:pw@example.org/a.jpg"))
        assertFalse(PhotoLinks.isAllowed("https://example.org/" + "a".repeat(PhotoLinks.MAX_URL_LENGTH)))
    }

    @Test
    fun hostIsShownWithoutPathOrPort() {
        assertEquals("img.example.org", PhotoLinks.host("https://img.example.org:8443/a/b.jpg?q=1"))
        assertNull(PhotoLinks.host("http://img.example.org/a.jpg"))
    }

    @Test
    fun imageSignaturesAreChecked() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(20)
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47) + ByteArray(20)
        assertTrue(PhotoLinks.looksLikeImage(jpeg))
        assertTrue(PhotoLinks.looksLikeImage(png))
        assertFalse(PhotoLinks.looksLikeImage("<html><body>hello</body></html>".encodeToByteArray()))
        assertFalse(PhotoLinks.looksLikeImage(ByteArray(3)))
    }

    @Test
    fun spotsFollowTheirOwnLayerSwitch() {
        val photographer = spot("p", PhotoSpotKind.PHOTOGRAPHER)
        val place = spot("q", PhotoSpotKind.PHOTO, url = "https://example.org/a.jpg")
        val data = data(photographer, place)
        assertEquals(2, data.visiblePhotoSpots().size)
        val noPlaces = data.copy(settings = data.settings.copy(photoSpots = false))
        assertEquals(listOf("p"), noPlaces.visiblePhotoSpots().map { it.id })
        val noPhotographers = data.copy(settings = data.settings.copy(photographerSpots = false))
        assertEquals(listOf("q"), noPhotographers.visiblePhotoSpots().map { it.id })
    }

    @Test
    fun disabledSpotIsNotDrawn() {
        val data = data(spot("p", PhotoSpotKind.PHOTOGRAPHER).copy(enabled = false))
        assertTrue(data.visiblePhotoSpots().isEmpty())
    }

    @Test
    fun savingASpotTurnsItsLayerOn() {
        val off = data().let { it.copy(settings = it.settings.copy(photoSpots = false, photographerSpots = false)) }
        val withPlace = off.savePhotoSpotAndShow(spot("q", PhotoSpotKind.PHOTO, url = "https://example.org/a.jpg"))
        assertTrue(withPlace.settings.photoSpots)
        assertFalse(withPlace.settings.photographerSpots)
        val withPhotographer = off.savePhotoSpotAndShow(spot("p", PhotoSpotKind.PHOTOGRAPHER))
        assertTrue(withPhotographer.settings.photographerSpots)
        assertFalse(withPhotographer.settings.photoSpots)
    }

    @Test
    fun editingASpotToTheOtherKindShowsItsLayer() {
        // #844: a photographer spot turned into a photo place while that layer is off was saved but never drawn.
        val before = data(spot("a", PhotoSpotKind.PHOTOGRAPHER)).let { it.copy(settings = it.settings.copy(photoSpots = false)) }
        val edited = spot("a", PhotoSpotKind.PHOTO, url = "https://example.org/a.jpg")
        assertTrue(before.savePhotoSpot(edited).visiblePhotoSpots().isEmpty())
        assertEquals(listOf("a"), before.savePhotoSpotAndShow(edited).visiblePhotoSpots().map { it.id })
    }

    @Test
    fun switchingASpotOnShowsItsLayer() {
        val off = data(spot("a", PhotoSpotKind.PHOTOGRAPHER).copy(enabled = false)).let { it.copy(settings = it.settings.copy(photographerSpots = false)) }
        val on = off.savePhotoSpotAndShow(off.photoSpots.first().copy(enabled = true))
        assertEquals(listOf("a"), on.visiblePhotoSpots().map { it.id })
    }

    @Test
    fun savingASwitchedOffSpotLeavesLayersAlone() {
        val off = data().let { it.copy(settings = it.settings.copy(photoSpots = false, photographerSpots = false)) }
        val saved = off.savePhotoSpotAndShow(spot("a", PhotoSpotKind.PHOTOGRAPHER).copy(enabled = false))
        assertFalse(saved.settings.photographerSpots)
    }

    @Test
    fun linksToLocalHostsAreRefused() {
        val local = listOf(
            "localhost", "LOCALHOST:8080", "printer.local", "nas.lan", "127.0.0.1", "127.1.2.3:81", "10.0.0.5", "172.16.0.1", "172.31.255.1",
            "192.168.1.10", "169.254.169.254", "0.0.0.0", "100.64.0.1", "[::1]", "[::]", "[fc00::1]", "[fd12:3456::1]", "[fe80::1]",
            "[::ffff:127.0.0.1]", "2130706433", "0x7f.0.0.1", "127.1", "300.1.1.1",
        )
        for (h in local) assertFalse(PhotoLinks.isAllowed("https://$h/a.jpg"), h)
    }

    @Test
    fun linksToPublicHostsStayAllowed() {
        val public = listOf("img.example.org", "172.15.0.1", "172.32.0.1", "192.169.1.1", "8.8.8.8", "[2001:db8::1]", "localhost.example.com", "cdn1.example.org:8443")
        for (h in public) assertTrue(PhotoLinks.isAllowed("https://$h/a.jpg"), h)
    }
}
