package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShorterVariantTest {
    private val minute = 60_000L

    // A(0,0) B(0,.5) C(.5,1) D(0,1.5) E(0,2): the main line bends north between B and D.
    private fun stop(lat: Double, lon: Double, overnight: Boolean = false, time: Int? = null) =
        Stop(null, LatLon(lat, lon), Stop.Kind.STOP, overnight, time?.let { StopPlan(time = it) })

    private val baseStops = listOf(stop(0.0, 0.0), stop(0.0, 0.5), stop(0.5, 1.0), stop(0.0, 1.5), stop(0.0, 2.0))
    private val straight = Variant("a1", "Short", 1, 3, listOf(Stop(null, LatLon(0.0, 1.0), Stop.Kind.VIA)))

    /** The sunset of day 0 at the finish, in minutes after midnight (UTC phone, 1 January 1970). */
    private val sunsetMinutes = ((SolarTimes.sunset(12 * 60 * minute, LatLon(0.0, 2.0)) ?: error("no sunset")) / minute).toInt()

    private fun ride(start: Int, vararg v: Variant, stops: List<Stop> = baseStops): Ride {
        val list = stops.mapIndexed { i, s -> if (i == 0) s.copy(plan = StopPlan(time = start)) else s }
        return Ride("t", emptyList(), list, Ride.Source.PLANNED, variants = v.toList())
    }

    private fun km(r: Ride) = Timetable.legKm(r).sum()

    /** One minute per kilometre. */
    private fun basis(r: Ride) = ShorterVariant.Basis(km(r), km(r) * 60, null)

    private val verdictsOf = { r: Ride, t: Timetable -> DayVerdicts.of(DayPlan.of(r, t), r.stops, 0L, 0, 0, emptyList()) }

    private fun original(r: Ride): DayVerdict {
        val b = basis(r)
        return verdictsOf(r, Timetable.of(r, b.km, b.seconds, null)).first()
    }

    /** A ride arriving [late] minutes after sunset, without help. */
    private fun lateRide(late: Int, vararg v: Variant, stops: List<Stop> = baseStops): Ride {
        val probe = ride(0, stops = stops)
        val start = sunsetMinutes + late - km(probe).toInt()
        return ride(start, *v, stops = stops)
    }

    private fun offer(r: Ride, v: DayVerdict = original(r)) = ShorterVariant.offer(r, v, basis(r), 1.0, verdictsOf)

    @Test
    fun offersTheVariantThatArrivesInTheLight() {
        val r = lateRide(20, straight)
        assertTrue(original(r).isDark)
        val o = assertNotNull(offer(r))
        assertEquals("a1", o.variant.id)
        assertTrue(o.newKm < o.currentKm - 40)
        // About 46 km saved at 1 min per km: 20 minutes late becomes about 26 minutes of light.
        assertTrue(o.marginMinutes in 20..32, "margin ${o.marginMinutes}")
        assertEquals(false, o.coldStays)
    }

    @Test
    fun offerAndStoredRideShowTheSameArrival() {
        val r = lateRide(20, straight)
        val o = assertNotNull(offer(r))
        val taken = assertNotNull(ShorterVariant.result(r, straight, basis(r)))
        assertEquals(r.stops.size - 1 - 1 + 1, taken.stops.size - 1) // same stop count here: one stop replaces one
        val legs = assertNotNull(taken.legSeconds)
        assertEquals(taken.stops.size - 1, legs.size)
        assertEquals(taken.seconds!!, legs.sum(), 1e-6)
        assertTrue(taken.seconds!! < km(r) * 60)
        val after = r.copy(stops = taken.stops, variants = taken.variants)
        val shown = verdictsOf(after, Timetable.of(after, taken.km, taken.seconds, taken.legSeconds)).first()
        assertEquals(o.arriveMillis, shown.arriveMillis)
        assertNull(shown.dark)
    }

    @Test
    fun aTimePlannedLaterAbsorbsTheSaving() {
        val probe = lateRide(20, straight)
        val b = basis(probe)
        val rows = Timetable.of(probe, b.km, b.seconds, null).rows
        // The group meets at D at the time it would arrive there now: leaving the bend earlier gains nothing.
        val stops = baseStops.mapIndexed { i, s -> if (i == 3) s.copy(plan = StopPlan(time = rows[3].arrival)) else s }
        val r = lateRide(20, straight, stops = stops)
        assertTrue(original(r).isDark)
        assertNull(offer(r))
    }

    @Test
    fun saysTheColdStays() {
        val r = lateRide(20, straight)
        val cold = original(r).let { v ->
            DayVerdict(v.day, v.dateDay, v.plan, v.sunsetMillis, v.arriveMillis, v.dark, v.darkMinutes, null, null, RideWeather.Cold(2, 1.0, 0L, true), null)
        }
        assertTrue(assertNotNull(offer(r, cold)).coldStays)
    }

    @Test
    fun nothingWithoutVariantsOrWhenNotDark() {
        assertNull(offer(lateRide(20)))
        val light = lateRide(-120, straight)
        assertNull(original(light).dark)
        assertNull(offer(light))
    }

    @Test
    fun nothingWhenItDoesNotGetThereInTheLight() {
        // 10 hours late: even the shortcut (about 46 km at 1 min per km) is not enough.
        assertNull(offer(lateRide(600, straight)))
    }

    @Test
    fun nothingWhenTheVariantIsNotShorter() {
        val longer = Variant("a2", "Long", 1, 3, listOf(Stop(null, LatLon(1.0, 1.0), Stop.Kind.VIA)))
        assertNull(offer(lateRide(20, longer)))
    }

    @Test
    fun nothingWhenItSkipsAnOvernight() {
        val stops = baseStops.toMutableList().also { it[2] = stop(0.5, 1.0, overnight = true) }
        assertNull(offer(lateRide(20, straight, stops = stops)))
    }

    @Test
    fun nothingOutsideTheDay() {
        val r = lateRide(20, straight)
        val v = original(r)
        fun inDay(start: Int?, end: Int?) = DayVerdict(
            v.day, v.dateDay, DayPlan(1, v.plan.startMinutes, v.plan.arriveMinutes, emptyMap(), emptyList(), LatLon(0.0, 2.0), end, start),
            v.sunsetMillis, v.arriveMillis, v.dark, v.darkMinutes, null, null, null, null,
        )
        assertNull(offer(r, inDay(2, 4)))
        assertNull(offer(r, inDay(0, 2)))
        assertNotNull(offer(r, inDay(0, 4)))
    }

    @Test
    fun picksTheOneThatKeepsMostOfTheRide() {
        val valley = Variant("a2", "Valley", 1, 3, listOf(Stop(null, LatLon(0.0, 1.0), Stop.Kind.VIA)))
        val hill = Variant("a3", "Hill", 1, 3, listOf(Stop(null, LatLon(0.15, 1.0), Stop.Kind.VIA)))
        val o = assertNotNull(offer(lateRide(20, valley, hill)))
        assertEquals("a3", o.variant.id)
    }

    @Test
    fun withoutAnyTimeTheRideKeepsNone() {
        val r = lateRide(20, straight)
        val taken = assertNotNull(ShorterVariant.result(r, straight, ShorterVariant.Basis(km(r), null, null)))
        assertNull(taken.seconds)
        assertNull(taken.legSeconds)
        assertTrue(taken.km < km(r) - 40)
    }

    @Test
    fun appliedReplacesTheStretchAndRemapsTheOthers() {
        val after = Variant("b1", "After", 3, 4, listOf(Stop(null, LatLon(0.0, 1.8), Stop.Kind.VIA)))
        val before = Variant("b0", "Before", 0, 1, listOf(Stop(null, LatLon(0.1, 0.2), Stop.Kind.VIA)))
        val overlap = Variant("b2", "Overlap", 1, 2, listOf(Stop(null, LatLon(0.1, 0.7), Stop.Kind.VIA)))
        val (newStops, variants) = ShorterVariant.applied(baseStops, listOf(straight, before, after, overlap), straight)
        assertEquals(listOf(baseStops[0], baseStops[1], straight.stops[0], baseStops[3], baseStops[4]).map { it.point }, newStops.map { it.point })
        assertEquals(listOf("b0", "b1"), variants.map { it.id })
    }
}
