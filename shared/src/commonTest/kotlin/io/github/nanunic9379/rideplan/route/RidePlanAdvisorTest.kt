package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RidePlanAdvisorTest {
    private fun st(id: Int, km: Double, price: Double, off: Double = 0.1) = PricedStation(
        StationOnRide(FuelStation(LatLon(45.0, 9.0 + km / 100)), km, off),
        StationPrice(id, LatLon(45.0, 9.0 + km / 100), price, "2026-12-21", "Q8"),
        0,
    )

    // A station every 10 km; the price differs with the id.
    private val all = (1..150).map { st(it, it * 10.0, 1.9 - (it % 7) * 0.01) }
    private fun one(total: Double) = listOf(DaySpan(1, 0.0, total))

    @Test
    fun rideUnderRangeNeedsNothing() {
        val plan = RidePlanAdvisor.plan(all, one(250.0), 280.0)
        assertTrue(plan.stops.isEmpty())
        assertFalse(plan.needed)
    }

    @Test
    fun oneStopBeforeTheReservePointAndTheCheapestOfTheWindow() {
        val plan = RidePlanAdvisor.plan(all, one(400.0), 280.0)
        assertEquals(1, plan.stops.size)
        val s = plan.stops.single()
        assertEquals("A", s.letter)
        assertTrue(s.km in 230.0..280.0, "km ${s.km}")
        assertEquals(s.choices.minOf { it.price.perLitre }, s.station.price.perLitre)
        assertTrue(s.choices.all { it.km in 230.0..280.0 })
        assertEquals(280.0, s.reserveKm)
        assertEquals(280.0 - s.km, s.beforeReserveKm)
        assertEquals(FuelStopWhy.CHEAPEST_IN_WINDOW, s.why)
        assertTrue(plan.needed)
    }

    @Test
    fun neverStopsAfterTheReservePoint() {
        val plan = RidePlanAdvisor.plan(all, one(1200.0), 280.0)
        assertTrue(plan.stops.size >= 4)
        plan.stops.forEach { assertTrue(it.km <= it.reserveKm, "${it.km} > ${it.reserveKm}") }
        // Every leg stays under the range.
        val marks = listOf(0.0) + plan.stops.map { it.km } + 1200.0
        assertTrue(marks.zipWithNext { a, b -> b - a }.all { it <= 280.0 })
    }

    @Test
    fun everyDayStartsWithAFullTank() {
        val days = listOf(DaySpan(1, 0.0, 400.0), DaySpan(2, 400.0, 800.0), DaySpan(3, 800.0, 1200.0))
        val plan = RidePlanAdvisor.plan(all, days, 280.0)
        assertEquals(listOf(1, 2, 3), plan.stops.map { it.day })
        assertEquals(listOf("A", "B", "C"), plan.stops.map { it.letter })
        plan.stops.forEachIndexed { i, s ->
            assertEquals(days[i].startKm + 280.0, s.reserveKm)
            assertTrue(s.km > days[i].startKm && s.km <= s.reserveKm)
        }
        assertEquals(1, plan.stopsOfDay(2).size)
    }

    @Test
    fun stationsWithoutAPriceCountWhereNoneHasOne() {
        // Prices only on the first day, as on a ride from Italy to Sweden (#1008).
        val priced = all.filter { it.km <= 400.0 }
        val days = listOf(DaySpan(1, 0.0, 400.0), DaySpan(2, 400.0, 1200.0))
        val before = RidePlanAdvisor.plan(priced, days, 280.0)
        assertTrue(before.stopsOfDay(2).isEmpty() && before.gaps.isNotEmpty())
        val known = RidePlanAdvisor.stations(priced, all.map { it.station })
        assertEquals(all.size, known.size)
        val plan = RidePlanAdvisor.plan(known, days, 280.0)
        assertTrue(plan.gaps.isEmpty())
        assertTrue(plan.stopsOfDay(1).all { it.station.hasPrice })
        // The last one before each reserve point.
        assertEquals(listOf(680.0, 960.0), plan.stopsOfDay(2).map { it.km })
        assertFalse(plan.stopsOfDay(2).any { it.station.hasPrice })
    }

    @Test
    fun noPlanFromThePricesAloneWhileTheRoadIsRead() {
        val priced = all.filter { it.km <= 400.0 }
        assertTrue(RidePlanAdvisor.stations(priced, null).isEmpty())
        // Read, and with no station: the priced ones stay.
        assertEquals(priced.size, RidePlanAdvisor.stations(priced, emptyList()).size)
    }

    @Test
    fun aStationPassedTwiceCountsOnBothPasses() {
        // Out and back over 400 km: one priced station at km 150, passed again at km 250.
        val there = st(1, 150.0, 1.8)
        val back = there.station.copy(km = 250.0)
        val known = RidePlanAdvisor.stations(listOf(there), listOf(there.station, back))
        assertEquals(listOf(150.0, 250.0), known.map { it.km })
        assertTrue(known.all { it.hasPrice })
        val plan = RidePlanAdvisor.plan(known, one(400.0), 280.0)
        assertEquals(250.0, plan.stops.single().km)
        assertTrue(plan.gaps.isEmpty())
    }

    @Test
    fun aStopOnTheWayBackIsNotCountedOnTheWayOut() {
        val line = (0..100).map { LatLon(45.0, 9.0 + it * 0.01) } + (99 downTo 0).map { LatLon(45.0, 9.0 + it * 0.01) }
        val p = LatLon(45.0, 9.8)
        val total = RouteKm.of(line)
        fun pass(km: Double) = StationOnRide(FuelStation(p), km, 0.0)
        val known = RidePlanAdvisor.unpriced(listOf(pass(total * 0.4), pass(total * 0.6)))
        fun ride(vararg inner: LatLon) = Ride("r", line, listOf(Stop(null, line.first())) + inner.map { Stop(null, it) } + Stop(null, line.last()), Ride.Source.GPX)
        assertEquals(total * 0.6, RidePlanAdvisor.riderFuelStops(ride(line[100], p), known, total).single().km)
        assertEquals(total * 0.4, RidePlanAdvisor.riderFuelStops(ride(p, line[100]), known, total).single().km)
    }

    private object RouteKm {
        fun of(line: List<LatLon>) = line.zipWithNext { a, b -> io.github.nanunic9379.rideplan.ride.distanceKm(a, b) }.sum()
    }

    @Test
    fun aPriceTooOldStillSaysThereIsAStation() {
        val old = all.map { it.copy(ageDays = 400) }
        val known = RidePlanAdvisor.stations(old, all.map { it.station })
        assertEquals(all.size, known.size)
        assertFalse(known.any { it.hasPrice })
        assertEquals(280.0, RidePlanAdvisor.plan(known, one(400.0), 280.0).stops.single().km)
    }

    @Test
    fun windowWithoutStationsMovesTheStopEarlier() {
        val few = listOf(st(1, 214.0, 1.8), st(2, 330.0, 1.7))
        val s = RidePlanAdvisor.plan(few, one(400.0), 280.0).stops.single()
        assertEquals(1, s.station.price.id)
        assertEquals(FuelStopWhy.MOVED_EARLIER, s.why)
        assertEquals(230.0, s.windowFromKm)
    }

    @Test
    fun noStationAtAllIsAGap() {
        val plan = RidePlanAdvisor.plan(listOf(st(1, 340.0, 1.8)), one(400.0), 280.0)
        assertTrue(plan.stops.isEmpty())
        assertEquals(FuelGap(1, 230.0, 280.0), plan.gaps.single())
        assertTrue(plan.needed)
    }

    @Test
    fun closedStationIsSkipped() {
        val cheap = st(99, 260.0, 1.2)
        val stations = all + cheap
        assertEquals(99, RidePlanAdvisor.plan(stations, one(400.0), 280.0).stops.single().station.price.id)
        val closed = RidePlanAdvisor.plan(stations, one(400.0), 280.0, isOpen = { it.price.id != 99 })
        assertTrue(closed.stops.single().station.price.id != 99)
    }

    @Test
    fun aFuelStopOfTheRiderIsKeptAndRefuels() {
        val own = all[24] // km 250
        val plan = RidePlanAdvisor.plan(all, one(700.0), 280.0, riderStops = listOf(own))
        val first = plan.stops.first()
        assertTrue(first.kept)
        assertEquals(250.0, first.km)
        // The tank is full again at 250: the next reserve point is at 530, so the plan still needs one more.
        assertEquals(530.0, plan.stops[1].reserveKm)
        assertEquals(1, plan.suggested.size)
        // With the rider's stop alone covering the ride nothing is left to suggest.
        assertFalse(RidePlanAdvisor.plan(all, one(500.0), 280.0, riderStops = listOf(own)).needed)
    }

    @Test
    fun theSwitchOffOrNoRangeGivesNoPlan() {
        assertFalse(RidePlanAdvisor.plan(all, one(900.0), 280.0, enabled = false).needed)
        assertFalse(RidePlanAdvisor.plan(all, one(900.0), null).needed)
        assertFalse(RidePlanAdvisor.plan(all, one(900.0), 0.0).needed)
    }

    @Test
    fun useReplacesTheStopAndRemoveDropsIt() {
        val base = RidePlanAdvisor.plan(all, one(400.0), 280.0).stops.single()
        val other = base.choices.first { it.price.id != base.station.price.id }
        val used = RidePlanAdvisor.plan(all, one(400.0), 280.0, chosen = mapOf(base.slot to other.price.id)).stops.single()
        assertEquals(other.price.id, used.station.price.id)
        // An id that is not in the window is ignored.
        assertEquals(base.station.price.id, RidePlanAdvisor.plan(all, one(400.0), 280.0, chosen = mapOf(base.slot to 12345)).stops.single().station.price.id)
        // Removing a stop plans again without that station: the next best of the window takes its place.
        val removed = RidePlanAdvisor.plan(all, one(400.0), 280.0, dismissed = setOf(base.station.price.id))
        assertEquals(1, removed.stops.size)
        assertTrue(removed.stops.single().station.price.id != base.station.price.id)
        // With every station of the window removed the plan moves the stop earlier or reports the gap.
        val none = RidePlanAdvisor.plan(all, one(400.0), 280.0, dismissed = all.map { it.price.id }.toSet())
        assertTrue(none.stops.isEmpty() && none.gaps.isNotEmpty())
    }

    @Test
    fun daysOfARideWithoutDaysIsOneSpan() {
        val ride = Ride(null, emptyList(), listOf(Stop(null, LatLon(45.0, 9.0)), Stop(null, LatLon(45.0, 10.0))), Ride.Source.PLANNED)
        val d = RidePlanAdvisor.days(ride, 500.0)
        assertEquals(listOf(DaySpan(1, 0.0, 500.0)), d)
        assertTrue(RidePlanAdvisor.days(ride, 0.0).isEmpty())
    }

    @Test
    fun nextPlannedStopOnlyInsideTheReserveWindow() {
        val a = all[24].station // km 250
        assertEquals(a, RidePlanAdvisor.nextPlanned(listOf(a), 100.0, 280.0))
        // Far from the reserve point: with fuel to spare nothing is offered.
        assertNull(RidePlanAdvisor.nextPlanned(listOf(a), 0.0, 400.0))
        // Behind the rider: gone.
        assertNull(RidePlanAdvisor.nextPlanned(listOf(a), 251.0, 280.0))
    }

    @Test
    fun lowRangeWarningPrefersThePlannedStop() {
        val stations = listOf(250.0, 255.0, 300.0).map { StationOnRide(FuelStation(LatLon(45.0, 9.0 + it / 100)), it, 0.1) }
        val planned = stations[0]
        val w = FuelRange.warning(stations, 1000.0, 245.0, 12.0)!!
        assertEquals(255.0, w.station.km) // the last one in reach
        val p = RidePlanAdvisor.preferPlanned(w, planned, stations, 1000.0, 245.0, 12.0)!!
        assertEquals(planned, p.station)
        assertEquals(5.0, p.toStationKm)
        assertEquals(5.0, p.gapKm)
        // A planned stop beyond the range, or no plan: the warning is untouched.
        assertEquals(w, RidePlanAdvisor.preferPlanned(w, stations[2], stations, 1000.0, 245.0, 12.0))
        assertEquals(w, RidePlanAdvisor.preferPlanned(w, null, stations, 1000.0, 245.0, 12.0))
        assertNull(RidePlanAdvisor.preferPlanned(null, planned, stations, 1000.0, 245.0, 12.0))
    }

    @Test
    fun addingFuelStopsPutsThemInOrderBetweenTheStops() {
        val ride = Ride(
            null, emptyList(),
            listOf(Stop("A", LatLon(45.0, 9.0)), Stop("B", LatLon(45.0, 11.5)), Stop("C", LatLon(45.0, 14.0))),
            Ride.Source.PLANNED,
        )
        val s1 = StationOnRide(FuelStation(LatLon(45.0, 10.0), name = "One"), 100.0, 0.1)
        val s2 = StationOnRide(FuelStation(LatLon(45.0, 13.0), name = "Two"), 400.0, 0.1)
        val fresh = ride.withFuelStopsAdded(listOf(s2, s1))
        assertEquals(listOf("A", "One", "B", "Two", "C"), fresh.stops.map { it.name })
        // The same stations again change nothing.
        assertEquals(fresh, fresh.withFuelStopsAdded(listOf(s1, s2)))
    }
}

class RidePlanApplyTest {
    private fun ride(overnight: Boolean = false) = Ride(
        null, emptyList(),
        listOf(Stop("A", LatLon(45.0, 9.0)), Stop("B", LatLon(45.0, 11.5), overnight = overnight), Stop("C", LatLon(45.0, 14.0))),
        Ride.Source.PLANNED,
    )
    private val station = StationOnRide(FuelStation(LatLon(45.0, 10.0), name = "One"), 100.0, 0.1)

    @Test
    fun oneActionAddsTheDayEndsAndTheFuelStops() {
        val before = ride()
        val withDays = before.copy(stops = before.stops.mapIndexed { i, s -> if (i == 1) s.copy(overnight = true) else s })
        val fresh = RidePlanApply.apply(before, withDays, listOf(station))
        assertEquals(listOf("A", "One", "B", "C"), fresh.stops.map { it.name })
        assertTrue(fresh.stops[2].overnight)
    }

    @Test
    fun aSwitchedOffPartAddsNothing() {
        val before = ride()
        val withDays = before.copy(stops = before.stops.mapIndexed { i, s -> if (i == 1) s.copy(overnight = true) else s })
        // Fuel off: no stations. Days off: the ride as it is.
        assertEquals(listOf("A", "B", "C"), RidePlanApply.apply(before, withDays, emptyList()).stops.map { it.name })
        assertEquals(listOf("A", "One", "B", "C"), RidePlanApply.apply(before, before, listOf(station)).stops.map { it.name })
        assertEquals(before, RidePlanApply.apply(before, before, emptyList()))
    }
}

class RiderStopsRefuelTest {
    private fun st(id: Int, km: Double) = PricedStation(
        StationOnRide(FuelStation(LatLon(45.0, 9.0 + km / 100)), km, 0.1),
        StationPrice(id, LatLon(45.0, 9.0 + km / 100), 1.8, "2026-12-21", "Q8"), 0,
    )
    private val all = (1..150).map { st(it, it * 10.0) }
    private val day = listOf(DaySpan(1, 0.0, 600.0))

    @Test
    fun theLastOwnStopBeforeTheReservePointWins() {
        // Reserve at 230: stops at 180 and 240 -> the one before it refuels; the one after is not preferred.
        val plan = RidePlanAdvisor.plan(all, day, 230.0, riderStops = listOf(all[17], all[23]), reserveZoneKm = 30.0)
        assertEquals(180.0, plan.stops.first().km)
        assertTrue(plan.stops.first().kept)
    }

    @Test
    fun anOwnStopInTheReserveZoneStillRefuelsButNotPastIt() {
        val inZone = RidePlanAdvisor.plan(all, day, 230.0, riderStops = listOf(all[24]), reserveZoneKm = 30.0)
        assertEquals(listOf(250.0), inZone.stops.filter { it.kept }.map { it.km })
        assertTrue(inZone.stops.first().kept)
        // 270 km is past the empty tank (230 + 30 = 260): not a refuel, the plan suggests its own stop.
        val past = RidePlanAdvisor.plan(all, day, 230.0, riderStops = listOf(all[26]), reserveZoneKm = 30.0)
        assertTrue(past.stops.first().km < 240.0 && !past.stops.first().kept)
    }
}
