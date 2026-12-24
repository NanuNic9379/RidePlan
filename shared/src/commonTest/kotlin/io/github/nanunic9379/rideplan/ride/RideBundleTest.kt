package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RideBundleTest {
    private fun ride(name: String, lat: Double, id: String? = null, extraStops: Int = 0): Ride {
        val stops = (0 until 2 + extraStops).map { Stop("S$it", LatLon(lat + it * 0.0137, 16.0 + it * 0.0291)) }
        return Ride(name, emptyList(), stops, Ride.Source.RIDEPLAN_LINK, version = id?.let { RideVersion(it, 1, "", 1000) })
    }

    private fun entries(vararg rides: Ride) = rides.map { RideBundle.Entry(it) }

    @Test
    fun smallBundleIsALinkThatRoundTrips() {
        val a = ride("Gargano loop", 41.0, "id-a")
        val b = ride("Sila", 39.0, "id-b")
        val plan = assertNotNull(RideBundle.plan(entries(a, b), "Marta"))
        assertEquals(RideBundle.Method.LINK, plan.method)
        val link = assertNotNull(plan.link)
        assertTrue(link.length <= RideBundle.MAX_LINK_CHARS)
        val back = assertNotNull(RideBundle.decodeLink("Look: $link thanks."))
        assertEquals("Marta", back.sender)
        assertEquals(listOf("Gargano loop", "Sila"), back.rides.map { it.name })
        assertEquals(a.stops, back.rides[0].stops)
        assertEquals("id-b", back.rides[1].version?.rideId)
    }

    @Test
    fun bigBundleBecomesAFileAtTheThreshold() {
        val rides = (1..40).map { ride("Ride $it", 40.0 + it * 0.1, "id$it", extraStops = 6) }
        val all = entries(*rides.toTypedArray())
        val plan = assertNotNull(RideBundle.plan(all, "Marta"))
        assertEquals(RideBundle.Method.FILE, plan.method)
        assertNull(plan.link)
        val exact = RideBundle.encodeLink(all, "Marta").length
        assertEquals(RideBundle.Method.LINK, RideBundle.plan(all, "Marta", exact)?.method)
        assertEquals(RideBundle.Method.FILE, RideBundle.plan(all, "Marta", exact - 1)?.method)
    }

    @Test
    fun fileRoundTrips() {
        val rides = listOf(ride("One", 41.0, "id-1", 2), ride("Two", 39.0, "id-2"))
        val text = RideBundle.encodeFile(rides, "Marta")
        assertTrue(RideBundle.isFile(text))
        val back = RideBundle.decodeFile(text)
        assertEquals("Marta", back.sender)
        assertEquals(listOf("One", "Two"), back.rides.map { it.name })
        assertEquals(4, back.rides[0].stops.size)
        assertEquals("id-1", back.rides[0].version?.rideId)
    }

    @Test
    fun oneRideStaysAPlainLinkOlderAppsRead() {
        val link = assertNotNull(RideBundle.plan(entries(ride("Solo", 41.0)), null)?.link)
        assertFalse(RideBundle.isLink(link))
        assertNull(RideBundle.decodeLink(link))
        assertEquals("Solo", RideLink.decode(link).ride.name)
    }

    @Test
    fun aBundleLinkIsBrokenForTheSingleRideReader() {
        val link = assertNotNull(RideBundle.plan(entries(ride("A", 41.0), ride("B", 40.0)), "x")?.link)
        val e = assertFailsWith<ImportException> { RideLink.decode(link) }
        assertEquals(ImportError.LINK_BROKEN, e.error)
    }

    @Test
    fun brokenInputIsRefused() {
        assertEquals(ImportError.LINK_BROKEN, assertFailsWith<ImportException> { RideBundle.decodeLink(RideLink.PREFIX + "B.Nxx.AAAA") }.error)
        assertEquals(ImportError.LINK_BROKEN, assertFailsWith<ImportException> { RideBundle.decodeLink(RideLink.PREFIX + "B.Nxx") }.error)
        assertFailsWith<ImportException> { RideBundle.decodeFile("not a bundle") }
        assertFailsWith<ImportException> { RideBundle.decodeFile("RIDEPLAN-BUNDLE/1\nx\n\u001enot gpx") }
        assertEquals(1, RideBundle.decodeFile(RideBundle.encodeFile(listOf(ride("Ok", 41.0)), null) + "\u001egarbage").rides.size)
    }

    @Test
    fun partialImportKeepsSavedOnesUnticked() {
        val saved = SavedRide.from(ride("Gargano loop", 41.0, "id-a"), "x1", 5)
        val sameContentOtherId = SavedRide.from(ride("Sila", 39.0), "x2", 5)
        val received = RideBundle.Received(
            "Marta",
            listOf(ride("Gargano loop", 41.0, "id-a"), ride("Sila", 39.0, "other"), ride("New one", 38.0, "id-n"), ride("Gargano loop", 30.0, "id-z")),
        )
        val ticks = RideBundle.defaultTicks(received, listOf(saved, sameContentOtherId))
        // Same id; same name and stops; new; same name but another road.
        assertEquals(listOf(false, false, true, true), ticks)
        assertEquals(listOf("New one", "Gargano loop"), received.rides.filterIndexed { i, _ -> ticks[i] }.map { it.name })
    }
}
