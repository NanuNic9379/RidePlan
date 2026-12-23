package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Malformed, truncated and oversized invite links must end as an import error, never a crash (#388). */
class RideLinkRobustnessTest {
    private val stops = listOf(Stop("A", LatLon(40.0, 16.0)), Stop("B", LatLon(40.5, 16.5)))
    private val link = RideLink.encode(Ride("Trip", emptyList(), stops, Ride.Source.GOOGLE_LINK), RouteOptions())

    private fun assertRejected(text: String) {
        val e = assertFailsWith<ImportException> { RideImport.parse(text) }
        assertTrue(e.error == ImportError.LINK_BROKEN || e.error == ImportError.NO_STOPS || e.error == ImportError.UNKNOWN_FORMAT, "${e.error}")
    }

    @Test
    fun truncatedPayloadsNeverCrash() {
        val data = link.substringAfter('#')
        for (n in 0..data.length) {
            try { RideImport.parse("rideplan://r?d=" + data.take(n)) } catch (_: ImportException) {}
        }
    }

    @Test
    fun garbagePayloads() {
        assertRejected("rideplan://r?d=")
        assertRejected("rideplan://r?d=!!!")
        assertRejected("rideplan://r?d=AAAA")
    }

    @Test
    fun oversizedLinkIsRejected() {
        val e = assertFailsWith<ImportException> { RideLink.decode("rideplan://r?d=" + "A".repeat(RideLink.MAX_PAYLOAD + 1)) }
        assertEquals(ImportError.LINK_BROKEN, e.error)
    }

    @Test
    fun aLinkWithTooManyStopsIsRejected() {
        fun linkOf(n: Int) = RideLink.encode(
            Ride("Trip", emptyList(), (0 until n).map { Stop(null, LatLon(40.0 + it * 0.001, 16.0)) }, Ride.Source.GOOGLE_LINK), RouteOptions(),
        )
        assertEquals(RideLink.MAX_STOPS, RideLink.decode(linkOf(RideLink.MAX_STOPS)).ride.stops.size)
        val e = assertFailsWith<ImportException> { RideLink.decode(linkOf(RideLink.MAX_STOPS + 1)) }
        assertEquals(ImportError.LINK_BROKEN, e.error)
    }

    @Test
    fun linkSurvivesMessengerRewrites() {
        val data = link.substringAfter('#')
        val expected = RideLink.decode(link).ride.stops.size
        for (variant in listOf(
            "https://nanunic9379.github.io/RidePlan/r/%23$data",
            "HTTPS://NANUNIC9379.GITHUB.IO/RidePlan/r/#$data",
            "RidePlan://r?d=$data",
            "Join my ride: rideplan://r?d=$data.",
            "<https://nanunic9379.github.io/RidePlan/r/#$data>",
        )) assertEquals(expected, RideImport.parse(variant).stops.size, variant)
    }
}
