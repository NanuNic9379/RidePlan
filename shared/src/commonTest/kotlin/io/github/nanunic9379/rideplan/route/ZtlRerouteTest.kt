package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** A new road from off the route goes around the restricted zones (#287). */
class ZtlRerouteTest {
    private val from = LatLon(45.0, 9.0)
    private val to = LatLon(45.0, 9.03)

    /** A square zone across the straight road from [from] to [to]. */
    private fun zone(id: String = "a", west: Double = 9.01, east: Double = 9.02) = Ztl(
        id,
        ring = listOf(LatLon(44.999, west), LatLon(44.999, east), LatLon(45.001, east), LatLon(45.001, west), LatLon(44.999, west)),
        tags = mapOf("access" to "no"),
    )

    private val through = listOf(from, to)
    private val around = listOf(from, LatLon(45.01, 9.0), LatLon(45.01, 9.03), to)

    private val fresh = Ride(null, emptyList(), listOf(Stop(null, from), Stop(null, to)), Ride.Source.PLANNED)

    private val asked = mutableListOf<List<String>>()

    /** The engine: the straight road, or the way around once something is excluded. */
    private fun engine(ride: Ride): Ride {
        asked += ride.avoid.map { it.id }
        return ride.copy(track = if (ride.avoid.isEmpty()) through else around)
    }

    private fun reroute(
        zones: List<Ztl> = listOf(zone()),
        ride: Ride = fresh,
        fits: (Ride) -> Boolean = { true },
        route: (Ride) -> Ride = ::engine,
    ) = ZtlAvoid.reroute(ride, zones, ZtlVehicle.MOTORCYCLE, ZtlTime(5, 2, 9 * 60), "en", fits, route)

    @Test
    fun aNewRoadThroughAZoneGoesAroundIt() {
        val road = reroute()
        assertEquals(around, road?.track)
        assertEquals(listOf("a"), road?.avoid?.map { it.id })
        assertEquals(listOf(emptyList(), listOf("a")), asked)
    }

    @Test
    fun aRoadClearOfZonesIsAskedOnce() {
        assertEquals(through, reroute(zones = listOf(zone(west = 9.05, east = 9.06)))?.track)
        assertEquals(through, reroute(zones = emptyList())?.track)
        assertEquals(2, asked.size)
    }

    @Test
    fun theAreasAlreadyExcludedAreKept() {
        val before = AvoidedRoad("b", "Bridge", listOf(LatLon(46.0, 9.0), LatLon(46.0, 9.1), LatLon(46.1, 9.0)))
        val road = reroute(zones = emptyList(), ride = fresh.copy(avoid = listOf(before)))
        assertEquals(listOf("b"), road?.avoid?.map { it.id })
        assertEquals(listOf(listOf("b")), asked)
    }

    @Test
    fun withNoWayAroundTheDirectRoadIsKept() {
        val road = reroute { if (it.avoid.isEmpty()) engine(it) else error("no road") }
        assertEquals(through, road?.track)
        assertEquals(emptyList(), road?.avoid)
    }

    @Test
    fun aWayAroundThatDoesNotFitLeavesTheDirectRoad() {
        val road = reroute(fits = { it.track == through })
        assertEquals(through, road?.track)
        assertEquals(emptyList(), road?.avoid)
    }

    @Test
    fun withoutADirectRoadThereIsNone() {
        assertNull(reroute { error("no road") })
        assertNull(reroute(fits = { false }))
    }

    @Test
    fun aCancelledAttemptIsNotSwallowed() {
        assertFailsWith<CancellationException> { reroute { if (it.avoid.isEmpty()) engine(it) else throw CancellationException() } }
        assertFailsWith<CancellationException> { reroute { throw CancellationException() } }
    }

    @Test
    fun aRiderInsideAZoneIsNotSentBackAndForth() {
        val road = reroute(zones = listOf(zone(west = 8.99, east = 9.01)))
        assertEquals(through, road?.track)
        assertEquals(1, asked.size)
    }
}
