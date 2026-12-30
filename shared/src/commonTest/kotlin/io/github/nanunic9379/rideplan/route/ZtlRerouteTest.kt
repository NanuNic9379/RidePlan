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
    private val pause = ZtlPause()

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
    ) = ZtlAvoid.reroute(ride, zones, ZtlVehicle.MOTORCYCLE, at, "en", pause, { clock }, cancelled, fits, route)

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

    /** Two zones one after the other on the straight road. */
    private val two = listOf(zone(id = "a", west = 9.005, east = 9.01), zone(id = "b", west = 9.02, east = 9.025))

    @Test
    fun aZoneThatCannotBeAvoidedDoesNotStopTheOneNearest() {
        // With both kept out there is no road; with the nearest only there is.
        val road = reroute(zones = two) { r, _ -> if (r.avoid.size > 1) { asked += r.avoid.map { it.id }; error("no road") } else engine(r) }
        assertEquals(around, road?.track)
        assertEquals(listOf("a"), road?.avoid?.map { it.id })
        assertEquals(listOf(emptyList(), listOf("a", "b"), listOf("a")), asked)
    }

    @Test
    fun theNearestOnlyRoadMustNotBeMuchLonger() {
        val road = reroute(zones = two) { r, _ ->
            if (r.avoid.size > 1) error("no road")
            engine(r).let { if (r.avoid.isEmpty()) it else it.copy(track = farAround) }
        }
        assertEquals(through, road?.track)
    }

    @Test
    fun aSecondWayIntoALargeZoneIsClosedInTheSameReroute() {
        val beyond = LatLon(45.0, 9.07)
        val byTheWest = listOf(from, beyond)
        val byTheNorth = listOf(from, LatLon(45.02, 9.0), LatLon(45.02, 9.03), LatLon(45.0, 9.03), beyond)
        val wayRound = listOf(from, LatLon(45.02, 9.0), LatLon(45.02, 9.07), beyond)
        val road = reroute(zones = listOf(large), ride = fresh.copy(stops = listOf(Stop(null, from), Stop(null, beyond)))) { r, _ ->
            r.copy(track = listOf(byTheWest, byTheNorth, wayRound)[r.avoid.size])
        }
        assertEquals(wayRound, road?.track)
        assertEquals(2, road?.avoid?.size)
    }

    @Test
    fun thereAreAtMostThreeTries() {
        // Every road found goes into yet another zone.
        val many = (0..5).map { zone(id = "z$it", west = 9.002 + it * 0.004, east = 9.004 + it * 0.004, south = 44.999 + it * 0.01, north = 45.001 + it * 0.01) }
        var calls = 0
        val road = reroute(zones = many) { r, _ ->
            val lat = 45.0 + calls++ * 0.01
            r.copy(track = listOf(from, LatLon(lat, 9.0), LatLon(lat, 9.03), to))
        }
        // The direct road is kept, and nothing was excluded from it.
        assertEquals(emptyList(), road?.avoid)
        // The direct road and three tries.
        assertEquals(4, calls)
    }

    @Test
    fun noNewTryStartsAfterFiveSeconds() {
        var calls = 0
        val road = reroute(zones = two) { r, _ ->
            calls++
            if (r.avoid.isNotEmpty()) clock += 6000
            engine(r.copy(avoid = emptyList()))
        }
        assertEquals(through, road?.track)
        assertEquals(2, calls)
    }

    @Test
    fun afterTheTimeRanOutNoTryIsMadeForAMinute() {
        reroute { r, _ -> engine(r).also { if (r.avoid.isNotEmpty()) clock += 6000 } }
        asked.clear()
        clock += 59_000
        assertEquals(through, reroute()?.track)
        assertEquals(listOf(emptyList()), asked)
        clock += 2_000
        assertEquals(around, reroute()?.track)
    }

    @Test
    fun aRiderWhoWentIntoAZoneGetsTheDirectRoad() {
        val inside = LatLon(45.0, 9.015)
        reroute(ride = fresh.copy(stops = listOf(Stop(null, inside), Stop(null, to))))
        assertEquals(listOf(emptyList()), asked)
    }
}
