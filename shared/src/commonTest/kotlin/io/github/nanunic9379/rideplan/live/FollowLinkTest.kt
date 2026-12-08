package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ride.RideGroupKey
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Follow links for people at home (#453): building, parsing and what they must never carry. */
class FollowLinkTest {
    private val secret = ByteArray(32) { it.toByte() }
    private val groupKey = RideGroupKey.of(secret)
    private val group = RideGroup(savedId = "s1", key = groupKey.code, nickname = "Anna")
    private val relays = listOf("wss://relay.damus.io", "nos.lol")
    private val route = (0..40).map { LatLon(45.0 + it * 0.001, 9.0 + it * 0.001) }

    @Test
    fun roundTrip() {
        val link = assertNotNull(FollowLink.build(group, relays, "Lake loop", route, emptyList()))
        assertTrue(link.startsWith(FollowLink.PREFIX))
        assertTrue(FollowLink.isLink(link))
        val f = assertNotNull(FollowLink.decode(link))
        assertEquals(LiveGroupKeys(secret).followKey(), f.key)
        assertEquals(listOf("wss://relay.damus.io", "wss://nos.lol"), f.relays)
        assertEquals("Lake loop", f.name)
        assertEquals(1, f.route.size)
        assertEquals(route.first().lat, f.route[0].first().lat, 1e-5)
        assertEquals(route.last().lon, f.route[0].last().lon, 1e-5)
    }

    @Test
    fun followKeyIsNotTheGroupSecret() {
        val link = assertNotNull(FollowLink.build(group, relays, null, route, emptyList()))
        val text = decoded(link)
        assertFalse(groupKey.code in link)
        assertFalse(groupKey.code in text)
        val key = LiveGroupKeys(secret).followKey()
        assertEquals(FollowKey.SIZE, key.bytes.size)
        // Neither half of the follow key is the secret, and the secret is in no part of it.
        assertFalse(key.bytes.copyOfRange(0, 32).contentEquals(secret))
        assertFalse(key.bytes.copyOfRange(32, 64).contentEquals(secret))
        assertEquals("FollowKey", key.toString())
    }

    @Test
    fun followKeyFindsTheSameTopicsAsTheGroup() {
        val fromSecret = LiveGroupKeys(secret)
        val fromFollow = LiveGroupKeys.of(fromSecret.followKey())
        for (w in listOf(0L, 2_941_666L, 2_941_667L)) assertEquals(fromSecret.topic(w), fromFollow.topic(w))
        assertTrue(fromSecret.conversationKey.contentEquals(fromFollow.conversationKey))
        assertNotEquals(LiveGroupKeys(ByteArray(32) { 7 }).followKey(), fromSecret.followKey())
    }

    @Test
    fun noRelayNoLink() {
        assertNull(FollowLink.build(group, emptyList(), null, route, emptyList()))
        assertNull(FollowLink.build(group, listOf("http://not.a.relay", "ws://plain"), null, route, emptyList()))
    }

    @Test
    fun relaysAreCleanedAndCapped() {
        val many = (1..12).map { "wss://r$it.example.org/" } + "wss://r1.example.org"
        val f = assertNotNull(FollowLink.decode(assertNotNull(FollowLink.build(group, many, null, emptyList(), emptyList()))))
        assertEquals(8, f.relays.size)
        assertEquals("wss://r1.example.org", f.relays.first())
        assertTrue(f.route.isEmpty())
        assertNull(f.name)
    }

    @Test
    fun privateZonesAreCutOutOfTheRoute() {
        // Home at the start, a friend's place in the middle: three points of each are inside.
        val home = PrivateZone("h", "Home", route[0].lat, route[0].lon, 300)
        val middle = PrivateZone("m", "Friend", route[20].lat, route[20].lon, 200)
        val pieces = FollowLink.outsideZones(route, listOf(home, middle))
        assertEquals(2, pieces.size)
        val kept = pieces.flatten()
        assertTrue(kept.none { home.contains(it) || middle.contains(it) })
        assertFalse(route[0] in kept)
        assertFalse(route[20] in kept)
        val f = assertNotNull(FollowLink.decode(assertNotNull(FollowLink.build(group, relays, null, route, listOf(home, middle)))))
        assertEquals(2, f.route.size)
        assertTrue(f.route.flatten().none { home.contains(it) || middle.contains(it) })
    }

    @Test
    fun routeInsideAZoneOnlyIsLeftOut() {
        val zone = PrivateZone("z", "All", 45.02, 9.02, 50_000)
        assertTrue(FollowLink.outsideZones(route, listOf(zone)).isEmpty())
    }

    @Test
    fun longRoutesAreSimplified() {
        // A wiggly route of 5000 points: the link keeps at most about MAX_ROUTE_POINTS.
        val long = (0 until 5000).map { LatLon(45.0 + it * 0.0002, 9.0 + (if (it % 2 == 0) 0.0 else 0.003)) }
        val link = assertNotNull(FollowLink.build(group, relays, null, long, emptyList()))
        val f = assertNotNull(FollowLink.decode(link))
        assertTrue(f.route.sumOf { it.size } <= FollowLink.MAX_ROUTE_POINTS + 2, "kept ${f.route.sumOf { it.size }}")
        assertTrue(link.length < 6_000, "link is ${link.length} characters")
    }

    @Test
    fun nameIsCleaned() {
        val f = assertNotNull(FollowLink.decode(assertNotNull(FollowLink.build(group, relays, "  Lake\nloop\u0007 ", route, emptyList()))))
        assertEquals("Lakeloop", f.name)
    }

    @Test
    fun damagedLinksAreRefused() {
        val good = assertNotNull(FollowLink.build(group, relays, "x", route, emptyList()))
        val data = good.substringAfter('#')
        assertNull(FollowLink.decode("https://example.org/#$data"))
        assertNull(FollowLink.decode(FollowLink.PREFIX))
        assertNull(FollowLink.decode(FollowLink.PREFIX + "!!!"))
        assertNull(FollowLink.decode(good.dropLast(20)))
        // Wrong version, short key, no relays.
        val lines = decoded(good).split('\n')
        assertNull(FollowLink.decode(encoded(listOf("f2") + lines.drop(1))))
        assertNull(FollowLink.decode(encoded(listOf(lines[0], lines[1].dropLast(4)) + lines.drop(2))))
        assertNull(FollowLink.decode(encoded(listOf(lines[0], lines[1], "") + lines.drop(3))))
        // A broken route is a broken link, not a crash.
        assertNull(FollowLink.decode(encoded(lines.take(4) + "_")))
        // The ride link of the same group is not a follow link.
        assertFalse(FollowLink.isLink("https://nanunic9379.github.io/RidePlan/r/#abc"))
    }

    private val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    private fun decoded(link: String) = b64.decode(link.substringAfter('#')).decodeToString()

    private fun encoded(lines: List<String>) = FollowLink.PREFIX + b64.encode(lines.joinToString("\n").encodeToByteArray())
}
