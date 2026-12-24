package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The way through areas in between ([CrossArea.through]) on small synthetic outlines. */
class CrossAreaThroughTest {
    /** An area whose outline is the given rings, each a list of lon, lat pairs. */
    private fun area(id: String, vararg rings: DoubleArray): RoutingArea = RoutingAreas.parse(
        buildString {
            append("""{"format": 1, "areas": [{"id": "$id", "release": "routing-$id", "bbox": [-180, -90, 180, 90], """)
            append(""""outline": {"precision": 3, "rings": [""")
            append(rings.joinToString(",") { "\"${AreaFixtures.json(AreaFixtures.ring(*it))}\"" })
            append("]}}]}")
        },
    ).first { it.id == id }

    private fun rect(w: Double, s: Double, e: Double, n: Double) = doubleArrayOf(w, s, e, s, e, n, w, n)

    @Test
    fun aJunctionFarOffTheLineIsNotWorthSkippingAnAreaInBetween() {
        // A and B meet only far to the north; C joins both on the line between the stops.
        val a = area("a", rect(0.0, 0.0, 12.0, 60.0))
        val b = area("b", doubleArrayOf(18.0, 0.0, 40.0, 0.0, 40.0, 60.0, 10.0, 60.0, 10.0, 50.0, 18.0, 50.0))
        val c = area("c", rect(10.0, 0.0, 20.0, 10.0))
        val way = assertNotNull(CrossArea.through(listOf(a, b, c), a, b, LatLon(5.0, 1.0), LatLon(5.0, 29.0)))
        assertEquals(listOf("c", "b"), way.map { it.first.id })
        // With no C, the long way round is all there is, and it is far off the line: no way.
        assertNull(CrossArea.through(listOf(a, b), a, b, LatLon(5.0, 1.0), LatLon(5.0, 29.0)))
    }

    @Test
    fun aJunctionIsOnThePieceOfTheAreaTheRideIsOn() {
        // X is a mainland and an island; Y holds the island and everything east of it, not the mainland.
        val x = area("x", rect(0.0, 0.0, 10.0, 10.0), rect(20.0, 0.0, 30.0, 10.0))
        val y = area("y", rect(15.0, 0.0, 60.0, 10.0))
        val east = LatLon(5.0, 50.0)
        // From the island: the junction is on the island.
        val fromIsland = assertNotNull(CrossArea.through(listOf(x, y), x, y, LatLon(5.0, 25.0), east))
        assertTrue(fromIsland.single().second.lon in 20.0..30.0)
        // From the mainland: the only place both hold is the island, no road leads there.
        assertNull(CrossArea.through(listOf(x, y), x, y, LatLon(5.0, 5.0), east))
    }

    @Test
    fun theSameRideIsSplitOnceAndAnswersAgain() {
        val a = area("a", rect(0.0, 0.0, 12.0, 10.0))
        val b = area("b", rect(10.0, 0.0, 20.0, 10.0))
        val ride = listOf(LatLon(5.0, 1.0), LatLon(5.0, 19.0))
        val first = CrossArea.split(listOf(a, b), ride)
        assertEquals(first, CrossArea.split(listOf(a, b), ride))
        assertEquals(listOf("a", "b"), first?.map { it.area })
    }
}
