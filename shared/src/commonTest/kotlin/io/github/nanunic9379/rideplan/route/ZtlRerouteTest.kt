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
    private fun zone(id: String = "a", west: Double = 9.01, east: Double = 9.02, south: Double = 44.999, north: Double = 45.001, tags: Map<String, String> = mapOf("access" to "no")) = Ztl(
        id,
        ring = listOf(LatLon(south, west), LatLon(south, east), LatLon(north, east), LatLon(north, west), LatLon(south, west)),
        tags = tags,
    )

    /** Too big to be excluded whole: only a square where the road goes in. */
    private val large = zone(west = 9.01, east = 9.06, south = 44.99, north = 45.01)

    private val through = listOf(from, to)
    private val around = listOf(from, LatLon(45.012, 9.0), LatLon(45.012, 9.03), to)

    /** Around the zone too, but some 30 km longer. */
    private val farAround = listOf(from, LatLon(45.15, 9.0), LatLon(45.15, 9.03), to)

    private val fresh = Ride(null, emptyList(), listOf(Stop(null, from), Stop(null, to)), Ride.Source.PLANNED)

    private val asked = mutableListOf<List<String>>()
    private val memory = ZtlMemory()

    /** The engine's clock. */
    private var clock = 0L

    /** The engine: the straight road, or the way around once something is excluded. */
    private fun engine(ride: Ride): Ride {
        asked += ride.avoid.map { it.id }
        return ride.copy(track = if (ride.avoid.isEmpty()) through else around)
    }

    private fun reroute(
        zones: List<Ztl> = listOf(zone()),
        ride: Ride = fresh,
        at: ZtlTime = ZtlTime(5, 2, 9 * 60),
        cancelled: () -> Boolean = { false },
        fits: (Ride) -> Boolean = { true },
        route: (Ride, () -> Boolean) -> Ride = { r, _ -> engine(r) },
    ) = ZtlAvoid.reroute(ride, zones, ZtlVehicle.MOTORCYCLE, at, "en", memory, { clock }, cancelled, fits, route)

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
        val road = reroute { r, _ -> if (r.avoid.isEmpty()) engine(r) else error("no road") }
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
    fun aMuchLongerWayAroundIsRefused() {
        val road = reroute { r, _ -> engine(r).let { if (r.avoid.isEmpty()) it else it.copy(track = farAround) } }
        assertEquals(through, road?.track)
        assertEquals(emptyList(), road?.avoid)
    }

    @Test
    fun aSlowWayAroundFallsBackToTheDirectRoad() {
        // It comes too late.
        val late = reroute { r, _ -> engine(r).also { if (r.avoid.isNotEmpty()) clock += 6000 } }
        assertEquals(through, late?.track)
    }

    @Test
    fun aWayAroundStoppedAtTheTimeLimitKeepsTheDirectRoad() {
        val road = reroute { r, stop ->
            if (r.avoid.isNotEmpty()) {
                clock += 6000
                if (stop()) throw CancellationException("route cancelled")
            }
            engine(r)
        }
        assertEquals(through, road?.track)
    }

    @Test
    fun withoutADirectRoadThereIsNone() {
        assertNull(reroute { _, _ -> error("no road") })
        assertNull(reroute(fits = { false }))
    }

    @Test
    fun aCancelledAttemptIsNotSwallowed() {
        var gone = false
        assertFailsWith<CancellationException> {
            reroute(cancelled = { gone }) { r, _ ->
                if (r.avoid.isEmpty()) engine(r) else {
                    // The reroute is given up while the time also runs out: still a cancellation.
                    gone = true
                    clock += 6000
                    throw CancellationException()
                }
            }
        }
        assertFailsWith<CancellationException> { reroute { _, _ -> throw CancellationException() } }
    }

    @Test
    fun aRiderInsideAZoneIsNotSentBackAndForth() {
        val road = reroute(zones = listOf(zone(west = 8.99, east = 9.01)))
        assertEquals(through, road?.track)
        assertEquals(1, asked.size)
    }

    @Test
    fun aZoneJustAheadOfTheBikeIsAvoided() {
        // It starts some 80 m from the rider.
        assertEquals(around, reroute(zones = listOf(zone(west = 9.001, east = 9.01)))?.track)
    }

    @Test
    fun aSecondWayIntoALargeZoneIsAvoidedToo() {
        // The way in from the west is excluded already: the new road goes in from the north.
        val west = ZtlOnRide(large, 0.0, 0.0, LatLon(45.0, 9.01), emptyList()).avoided("en")
        val byTheNorth = listOf(from, LatLon(45.02, 9.0), LatLon(45.02, 9.03), LatLon(45.0, 9.03), to)
        val wayRound = listOf(from, LatLon(45.02, 9.0), LatLon(45.02, 9.07), LatLon(45.0, 9.07))
        val beyond = LatLon(45.0, 9.07)
        val road = reroute(zones = listOf(large), ride = fresh.copy(stops = listOf(Stop(null, from), Stop(null, beyond)), avoid = listOf(west))) { r, _ ->
            asked += r.avoid.map { it.id }
            r.copy(track = if (r.avoid.size < 2) byTheNorth + beyond else wayRound)
        }
        assertEquals(wayRound, road?.track)
        assertEquals(2, road?.avoid?.size)
    }

    @Test
    fun planningAlsoClosesTheSecondWayIntoALargeZone() {
        val byTheWest = listOf(from, LatLon(45.0, 9.07))
        val byTheNorth = listOf(from, LatLon(45.02, 9.0), LatLon(45.02, 9.035), LatLon(45.0, 9.035), LatLon(45.02, 9.04), LatLon(45.02, 9.07), LatLon(45.0, 9.07))
        val wayRound = listOf(from, LatLon(45.02, 9.0), LatLon(45.02, 9.07), LatLon(45.0, 9.07))
        val out = ZtlAvoid.around(byTheWest, { it }, listOf(large), emptyList(), ZtlVehicle.MOTORCYCLE, ZtlTime(5, 2, 9 * 60), "en") { avoid ->
            if (avoid.size < 2) byTheNorth else wayRound
        }
        assertEquals(wayRound, out.result)
        assertEquals(false, out.crossing)
    }

    @Test
    fun theZoneGoneAroundIsNotPaidForAgain() {
        reroute()
        asked.clear()
        val road = reroute()
        assertEquals(around, road?.track)
        assertEquals(listOf("a"), road?.avoid?.map { it.id })
        assertEquals(listOf(listOf("a")), asked)
    }

    @Test
    fun aZoneWithNoWayAroundIsNotTriedAgain() {
        val noWay: (Ride, () -> Boolean) -> Ride = { r, _ -> if (r.avoid.isEmpty()) engine(r) else { asked += r.avoid.map { it.id }; error("no road") } }
        reroute(route = noWay)
        asked.clear()
        assertEquals(through, reroute(route = noWay)?.track)
        assertEquals(listOf(emptyList()), asked)
    }

    @Test
    fun oneOfTwoZonesWithNoWayAroundIsStillTriedAlone() {
        val two = listOf(zone(id = "a", west = 9.01, east = 9.015), zone(id = "b", west = 9.02, east = 9.025))
        reroute(zones = two) { r, _ -> if (r.avoid.isEmpty()) engine(r) else error("no road") }
        assertEquals(around, reroute(zones = listOf(two[1]))?.track)
    }

    @Test
    fun aRememberedZoneNoLongerActiveIsNotExcluded() {
        val hours = listOf(zone(tags = mapOf("access:conditional" to "no @ (Mo-Fr 08:00-10:00)")))
        reroute(zones = hours)
        asked.clear()
        assertEquals(through, reroute(zones = hours, at = ZtlTime(5, 2, 11 * 60))?.track)
        assertEquals(listOf(emptyList()), asked)
    }

    @Test
    fun aRiderWhoWentIntoARememberedZoneGetsTheDirectRoad() {
        reroute()
        asked.clear()
        val inside = LatLon(45.0, 9.015)
        reroute(ride = fresh.copy(stops = listOf(Stop(null, inside), Stop(null, to))))
        assertEquals(listOf(emptyList()), asked)
    }
}
