package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RiderPictureTest {
    private val jpegHead = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private fun jpeg(size: Int = 2000, fill: Int = 1) = jpegHead + ByteArray(size) { (it * fill).toByte() }
    private val webp = "RIFF".encodeToByteArray() + ByteArray(4) + "WEBPVP8 ".encodeToByteArray() + ByteArray(500)

    @Test fun onlySmallJpegOrWebpImagesAreAccepted() {
        assertTrue(RiderPicture.of(jpeg()) != null)
        assertTrue(RiderPicture.of(webp) != null)
        assertNull(RiderPicture.of(null))
        assertNull(RiderPicture.of(ByteArray(2000)), "not an image")
        assertNull(RiderPicture.of("\u0089PNG\r\n\u001a\n0000".encodeToByteArray()), "PNG is not produced by the app")
        assertNull(RiderPicture.of(jpeg(RiderPicture.MAX_BYTES)), "too large")
        assertNull(RiderPicture.of(jpegHead), "too short")
    }

    @Test fun encodesAndDecodesAndComparesByContent() {
        val p = RiderPicture.of(jpeg())!!
        assertEquals(p, RiderPicture.decode(p.encode()))
        assertEquals(p.hashCode(), RiderPicture.decode(p.encode())!!.hashCode())
        assertNotEquals(p, RiderPicture.of(jpeg(fill = 3)))
        assertNull(RiderPicture.decode(null))
        assertNull(RiderPicture.decode(""))
        assertNull(RiderPicture.decode("not base64 !!"))
        assertFalse(p.toString().contains(p.encode().take(8)), "never the image in logs")
        // A copy: changing it does not change the picture.
        p.bytes[5] = 42
        assertEquals(p, RiderPicture.decode(p.encode()))
    }

    @Test fun cropIsTheCentredSquare() {
        assertEquals(RiderPicture.Crop(1000, 0, 3000), RiderPicture.centerSquare(5000, 3000))
        assertEquals(RiderPicture.Crop(0, 500, 3000), RiderPicture.centerSquare(3000, 4000))
        assertEquals(RiderPicture.Crop(0, 0, 96), RiderPicture.centerSquare(96, 96))
        assertEquals(RiderPicture.Crop(0, 0, 1), RiderPicture.centerSquare(1, 2))
    }

    @Test fun initialsFromTheNickname() {
        assertEquals("A", riderInitials("anna"))
        assertEquals("AR", riderInitials("Anna Rossi"))
        assertEquals("AR", riderInitials("  anna   rossi  bianchi "))
        assertEquals("JS", riderInitials("Jo \"Speedy\" \\ O"))
        assertEquals("?", riderInitials("   "))
        assertEquals("?", riderInitials("--"))
        assertEquals("É", riderInitials("élodie"))
        assertEquals("🏍", riderInitials("🏍"), "an emoji stays whole")
        assertEquals("M🏍", riderInitials("Marco 🏍"))
    }

    @Test fun colourIsStableAndSpread() {
        val n = 6
        assertEquals(riderColorIndex("Anna", n), riderColorIndex("  anna ", n), "same rider, same colour")
        val names = listOf("Anna", "Bruno", "Carla", "Dario", "Elena", "Fabio", "Gina", "Hugo", "Ivo", "Lia")
        val indices = names.map { riderColorIndex(it, n) }
        assertTrue(indices.all { it in 0 until n })
        assertTrue(indices.toSet().size >= 3, "colours are spread: $indices")
        assertEquals(0, riderColorIndex("x", 1))
    }

    private fun received(rider: String, seq: Long, p: RiderPicture?) = ReceivedPicture(rider, seq, 0, p)

    @Test fun cacheKeepsTheNewestPerRiderAndForgetsRemovals() {
        val a = RiderPicture.of(jpeg(fill = 1))!!
        val b = RiderPicture.of(jpeg(fill = 2))!!
        var c = PictureCache()
        c = c.with(received("alice", 1, a))
        assertEquals(mapOf("alice" to a), c.pictures)
        val same = c.with(received("alice", 1, b))
        assertSame(c, same, "a replay changes nothing")
        assertSame(c, c.with(received("alice", 0, b)), "older")
        c = c.with(received("alice", 2, b)).with(received("bob", 1, a))
        assertEquals(mapOf("alice" to b, "bob" to a), c.pictures)
        c = c.with(received("alice", 3, null))
        assertEquals(mapOf("bob" to a), c.pictures)
    }

    @Test fun cacheIsBounded() {
        val a = RiderPicture.of(jpeg())!!
        var c = PictureCache(maxRiders = 2)
        c = c.with(received("1", 1, a)).with(received("2", 1, a)).with(received("3", 1, a))
        assertEquals(setOf("2", "3"), c.pictures.keys)
    }

    @Test fun announcerSendsOnceThenOnChangesNewRidersAndNowAndThen() {
        val a = RiderPicture.of(jpeg(fill = 1))!!
        val b = RiderPicture.of(jpeg(fill = 2))!!
        val x = PictureAnnouncer(minGapSeconds = 60, refreshSeconds = 600)
        // Nothing to share, nothing sent; not even a removal.
        assertNull(x.next(null, 0, 0))
        val first = x.next(a, 0, 0)!!
        assertEquals(a, first.picture)
        // Not reached any relay: tried again at the next position.
        assertEquals(first, x.next(a, 0, 10))
        x.sent(first, 0, 10)
        assertNull(x.next(a, 0, 20), "once is enough")
        // A new rider: again, but not within a minute of the last time.
        assertNull(x.next(a, 1, 30))
        assertEquals(a, x.next(a, 1, 70)!!.picture)
        x.sent(PictureAnnouncer.Send(a), 1, 70)
        assertNull(x.next(a, 1, 200))
        // Every ten minutes anyway, for riders who only watch.
        assertEquals(a, x.next(a, 1, 670)!!.picture)
        x.sent(PictureAnnouncer.Send(a), 1, 670)
        // Changed: at once.
        assertEquals(b, x.next(b, 1, 671)!!.picture)
        x.sent(PictureAnnouncer.Send(b), 1, 671)
        // Switched off: a removal, once.
        val removal = x.next(null, 1, 680)!!
        assertNull(removal.picture)
        x.sent(removal, 1, 680)
        assertNull(x.next(null, 5, 2000))
    }

    @Test fun presenceRequestSendsThePictureAtOnceWithAnAntiSpamFloor() {
        val a = RiderPicture.of(jpeg(fill = 1))!!
        val x = PictureAnnouncer(minGapSeconds = 60, refreshSeconds = 600, requestGapSeconds = 10)
        // Nothing to share: nothing to send.
        assertNull(x.onPresenceRequest(null, 0))
        // Never sent: at once, even though the ordinary rules would wait for a new rider and a minute.
        val first = x.onPresenceRequest(a, 100)!!
        assertEquals(a, first.picture)
        x.sent(first, 1, 100)
        // Another joiner within 10 s: floor.
        assertNull(x.onPresenceRequest(a, 105))
        // Later: again, regardless of the one-minute rule.
        assertEquals(a, x.onPresenceRequest(a, 110)!!.picture)
    }

    @Test fun aWithdrawnPictureIsSentAsRemovalToNewRidersToo() {
        val a = RiderPicture.of(jpeg(fill = 1))!!
        val x = PictureAnnouncer(requestGapSeconds = 10)
        // Never shared one: nothing to withdraw.
        assertNull(x.onPresenceRequest(null, 0))
        x.sent(PictureAnnouncer.Send(a), 0, 100)
        x.sent(x.next(null, 0, 200)!!, 0, 200)
        // A rider who was away at the removal asks later: it gets the removal.
        val removal = x.onPresenceRequest(null, 300)!!
        assertNull(removal.picture)
    }

    @Test fun friendsGetTheirPictureApartFromPositions() {
        val a = RiderPicture.of(jpeg())!!
        val s = FriendsState()
        s.receive(listOf(FriendPosition("k1", "Anna Rossi", 45.0, 9.0, 50, false, 1_000)))
        assertNull(s.update(LatLon(45.0, 9.0), null, null, 2_000).friends.single().picture)
        s.pictures(mapOf("k1" to a))
        val f = s.update(LatLon(45.0, 9.0), null, null, 3_000).friends.single()
        assertEquals(a, f.picture)
        assertEquals("AR", f.initial)
        // The map draws the picture, not the letters, over the disc.
        val json = friendsJson(listOf(f)) { it.nickname }
        assertTrue(json.contains(""""i":"""""), json)
        assertTrue(json.contains(""""k":"k1""""), json)
        assertTrue(Regex(""""c":"#[0-9a-f]{6}"""").containsMatchIn(json), json)
        s.clear()
        s.receive(listOf(FriendPosition("k1", "Anna Rossi", 45.0, 9.0, 50, false, 4_000)))
        assertNull(s.update(null, null, null, 4_000).friends.single().picture)
    }
}
