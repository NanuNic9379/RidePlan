package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShorterVariantTest {
    private val sunset = 1_000_000_000L
    private val minute = 60_000L

    // A(0,0) B(0,.5) C(.5,1) D(0,1.5) E(0,2): the main line bends north between B and D.
    private fun stop(lat: Double, lon: Double, overnight: Boolean = false) = Stop(null, LatLon(lat, lon), Stop.Kind.STOP, overnight)
    private val stops = listOf(stop(0.0, 0.0), stop(0.0, 0.5), stop(0.5, 1.0), stop(0.0, 1.5), stop(0.0, 2.0))
    private val straight = Variant("a1", "Short", 1, 3, listOf(Stop(null, LatLon(0.0, 1.0), Stop.Kind.VIA)))
    private fun ride(vararg v: Variant, list: List<Stop> = stops) = Ride("t", emptyList(), list, Ride.Source.PLANNED, variants = v.toList())
    private fun legs(r: Ride) = r.stops.zipWithNext { a, b -> distanceKm(a.point, b.point) }

    private fun verdict(arriveAfterSunset: Long, cold: RideWeather.Cold? = null, start: Int? = 0, end: Int? = 4) = DayVerdict(
        day = 1, dateDay = 0,
        plan = DayPlan(1, 600, 900, emptyMap(), emptyList(), LatLon(0.0, 2.0), end, start),
        sunsetMillis = sunset, arriveMillis = sunset + arriveAfterSunset * minute,
        dark = SunsetWatch.SheetWarning(4, sunset), darkMinutes = arriveAfterSunset.toInt(), lightLeftMinutes = null,
        leaveEarlierMinutes = null, cold = cold, lowestC = null,
    )

    private fun offer(r: Ride, v: DayVerdict, lead: Int = 0): ShorterOffer? {
        val legs = legs(r)
        val total = legs.sum()
        return ShorterVariant.offer(r, v, legs, total, total, lead) // 1 minute per km
    }

    @Test
    fun offersTheVariantThatArrivesInTheLight() {
        val r = ride(straight)
        val o = assertNotNull(offer(r, verdict(30)))
        assertEquals("a1", o.variant.id)
        assertTrue(o.newKm < o.currentKm - 40)
        // About 46 km saved at 1 min per km: 30 minutes late becomes about 16 minutes of light.
        assertTrue(o.marginMinutes in 10..25)
        assertTrue(o.arriveMillis < sunset)
        assertEquals(false, o.coldStays)
    }

    @Test
    fun saysTheColdStays() {
        val r = ride(straight)
        val o = assertNotNull(offer(r, verdict(30, cold = RideWeather.Cold(2, 1.0, 0L, true))))
        assertTrue(o.coldStays)
    }

    @Test
    fun nothingWithoutVariantsOrWhenNotDark() {
        assertNull(offer(ride(), verdict(30)))
        val clear = DayVerdict(1, 0, verdict(0).plan, sunset, sunset - 60 * minute, null, null, 60, null, null, null)
        assertNull(offer(ride(straight), clear))
    }

    @Test
    fun nothingWhenItDoesNotGetThereInTheLight() {
        // Arrives 10 hours after sunset: even the shortcut (about 46 km at 1 min per km) is not enough.
        assertNull(offer(ride(straight), verdict(600)))
    }

    @Test
    fun nothingWhenTheVariantIsNotShorter() {
        val longer = Variant("a2", "Long", 1, 3, listOf(Stop(null, LatLon(1.0, 1.0), Stop.Kind.VIA)))
        assertNull(offer(ride(longer), verdict(30)))
    }

    @Test
    fun nothingWhenItSkipsAnOvernight() {
        val list = stops.toMutableList().also { it[2] = stop(0.5, 1.0, overnight = true) }
        assertNull(offer(ride(straight, list = list), verdict(30)))
    }

    @Test
    fun nothingOutsideTheDay() {
        // The day starts at stop 2: a variant leaving at stop 1 belongs to the day before.
        assertNull(offer(ride(straight), verdict(30, start = 2)))
        assertNull(offer(ride(straight), verdict(30, end = 2)))
    }

    @Test
    fun picksTheOneThatKeepsMostOfTheRide() {
        val shorter = Variant("a2", "Valley", 1, 3, listOf(Stop(null, LatLon(0.0, 1.0), Stop.Kind.VIA)))
        val mid = Variant("a3", "Hill", 1, 3, listOf(Stop(null, LatLon(0.15, 1.0), Stop.Kind.VIA)))
        val o = assertNotNull(offer(ride(shorter, mid), verdict(30)))
        assertEquals("a3", o.variant.id)
    }

    @Test
    fun appliedReplacesTheStretchAndRemapsTheOthers() {
        val after = Variant("b1", "After", 3, 4, listOf(Stop(null, LatLon(0.0, 1.8), Stop.Kind.VIA)))
        val before = Variant("b0", "Before", 0, 1, listOf(Stop(null, LatLon(0.1, 0.2), Stop.Kind.VIA)))
        val overlap = Variant("b2", "Overlap", 1, 2, listOf(Stop(null, LatLon(0.1, 0.7), Stop.Kind.VIA)))
        val (newStops, variants) = ShorterVariant.applied(stops, listOf(straight, before, after, overlap), straight)
        // stops 0,1, the variant's one stop, then 3,4
        assertEquals(listOf(stops[0], stops[1], straight.stops[0], stops[3], stops[4]).map { it.point }, newStops.map { it.point })
        assertEquals(listOf("b0", "b1"), variants.map { it.id })
        val moved = variants.first { it.id == "b1" }
        assertEquals(3 to 4, moved.fromStop to moved.toStop) // stop 3 is now index 3 (same count replaced)
    }
}
