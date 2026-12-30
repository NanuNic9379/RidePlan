package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ServiceLimit
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.SavedStop
import io.github.nanunic9379.rideplan.profile.epochDay
import io.github.nanunic9379.rideplan.profile.markRefuelled
import io.github.nanunic9379.rideplan.profile.rangeStartKm
import io.github.nanunic9379.rideplan.ride.PrivateZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetTest {
    private val dayMs = 86_400_000L

    /** Saturday 14 December 2024, noon UTC. */
    private val today = epochDay(2024, 12, 14).toInt()
    private val now = today * dayMs + 12 * 3_600_000L

    private fun ride(
        id: String,
        km: Double,
        ridden: List<Long> = emptyList(),
        name: String? = null,
        date: Int? = null,
        stops: List<SavedStop> = emptyList(),
        start: String? = null,
        end: String? = null,
    ) = SavedRide(id = id, name = name, savedAt = 1L, km = km, source = "test", stops = stops, ridden = ridden, date = date, startPlace = start, endPlace = end)

    private fun data(vararg rides: SavedRide, bikes: List<Bike> = emptyList(), settings: AppSettings = AppSettings()) =
        ProfileData.fresh(1L).copy(rides = rides.toList(), bikes = bikes, settings = settings)

    @Test
    fun theNextDayBeginsAtThePhonesMidnight() {
        val day = 20_000L * 86_400_000L
        assertEquals(86_400_000L, WidgetSummaries.untilNextDay(day) { 0 })
        // 23:00 in Rome at 22:00 UTC, 14:00 in Los Angeles at 21:00 UTC.
        assertEquals(3_600_000L, WidgetSummaries.untilNextDay(day + 22 * 3_600_000L) { 60 })
        assertEquals(10 * 3_600_000L, WidgetSummaries.untilNextDay(day + 21 * 3_600_000L) { -7 * 60 })
    }

    @Test
    fun aRideOnAPickedDayStaysOnThatDayInAmerica() {
        val picked = 20_000L * 86_400_000L
        val data = data(ride("r", 100.0, ridden = listOf(picked)))
        assertEquals(20_000, WidgetSummaries.from(data, picked + 86_400_000L, { -7 * 60 }, miles = false).lastRide?.day)
        // The evening before, in UTC already the picked day: the picked day is the later one.
        val evening = data(ride("r", 100.0, ridden = listOf(picked)), ride("s", 50.0, ridden = listOf(picked + 2 * 3_600_000L)))
        assertEquals(100.0, WidgetSummaries.from(evening, picked + 86_400_000L, { -7 * 60 }, miles = false).lastRide?.km)
    }

    private fun summary(data: ProfileData) = WidgetSummaries.from(data, now, { 0 }, miles = false)

    private fun at(day: Int) = day * dayMs + 9 * 3_600_000L

    @Test
    fun `config round trip keeps preset slots tap and options`() {
        val config = WidgetConfig.of(WidgetPreset.LAST_RIDE).copy(hideSensitive = true, theme = WidgetTheme.DARK.id)
        assertEquals(config, WidgetConfig.decode(config.encode()))
    }

    @Test
    fun `unknown slot ids show as empty and never fail`() {
        val text = """{"preset":"from_the_future","slots":["km_week","gauge_9000"],"tap":"teleport","theme":"neon","extra":1}"""
        val config = WidgetConfig.decode(text)!!
        assertEquals(WidgetPreset.CUSTOM, config.presetValue)
        assertEquals(WidgetTap.OPEN_APP, config.tapValue)
        assertEquals(listOf(WidgetSlot.KM_WEEK, null), config.slotsFor(WidgetSize.S4X2))
        val value = WidgetValues.valueOf(null, summary(data()), today)
        assertEquals(WidgetValue.Empty(WidgetEmpty.UNKNOWN_SLOT), value)
    }

    @Test
    fun `garbage is not a config`() {
        assertNull(WidgetConfig.decode(null))
        assertNull(WidgetConfig.decode(""))
        assertNull(WidgetConfig.decode("not json"))
    }

    @Test
    fun `extra slots stay saved when the widget shrinks and come back when it grows`() {
        val config = WidgetConfig(preset = WidgetPreset.CUSTOM.id)
            .withSlot(0, WidgetSlot.KM_WEEK).withSlot(1, WidgetSlot.KM_MONTH).withSlot(2, WidgetSlot.KM_YEAR)
            .withSlot(3, WidgetSlot.TOTAL_RIDES).withSlot(4, WidgetSlot.BIKE_ODOMETER).withSlot(5, WidgetSlot.NEXT_SERVICE)
        assertEquals(1, config.slotsFor(WidgetSize.S2X1).size)
        assertEquals(3, config.slotsFor(WidgetSize.S2X2).size)
        assertEquals(3, config.slotsFor(WidgetSize.S4X1).size)
        assertEquals(6, config.slotsFor(WidgetSize.S4X2).size)
        // Shrinking is only a view: the saved list is untouched.
        assertEquals(6, WidgetConfig.decode(config.encode())!!.slots.size)
        // The extra rows of a taller widget show the slots past the sixth.
        assertEquals(6, config.slotsFor(WidgetSize.S4X3).size)
        assertEquals(7, config.withSlot(6, WidgetSlot.KM_WEEK).slotsFor(WidgetSize.S4X3).size)
        assertEquals(6, config.withSlot(6, WidgetSlot.KM_WEEK).slotsFor(WidgetSize.S4X2).size)
    }

    @Test
    fun `slots can be moved and removed`() {
        val config = WidgetConfig(preset = WidgetPreset.CUSTOM.id).withSlot(0, WidgetSlot.KM_WEEK).withSlot(1, WidgetSlot.KM_MONTH).withSlot(2, WidgetSlot.KM_YEAR)
        assertEquals(listOf("km_month", "km_year", "km_week"), config.movedSlot(0, 2).slots)
        assertEquals(listOf("km_week", "km_year"), config.withoutSlot(1).slots)
        assertEquals(config, config.movedSlot(0, 9))
    }

    @Test
    fun `every preset has its own slots and custom starts with a realistic mix`() {
        val slots = WidgetPreset.entries.map { it.slots }
        assertEquals(slots.size, slots.toSet().size)
        assertEquals(listOf(WidgetSlot.KM_WEEK, WidgetSlot.KM_MONTH, WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE).map { it.id }, WidgetConfig.of(WidgetPreset.CUSTOM).slots)
        assertEquals(WidgetTap.NEXT_RIDE, WidgetConfig.of(WidgetPreset.NEXT_RIDE).tapValue)
    }

    @Test
    fun `sizes follow the launcher cells`() {
        assertEquals(WidgetSize.S2X1, WidgetSize.ofDp(110, 40))
        assertEquals(WidgetSize.S2X2, WidgetSize.ofDp(110, 110))
        assertEquals(WidgetSize.S4X1, WidgetSize.ofDp(250, 40))
        assertEquals(WidgetSize.S4X2, WidgetSize.ofDp(250, 110))
        assertEquals(WidgetSize.S4X3, WidgetSize.ofDp(250, 190))
        assertEquals(WidgetSize.S4X4, WidgetSize.ofDp(250, 260))
        assertEquals(WidgetSize.S4X4, WidgetSize.ofDp(400, 400))
    }

    @Test
    fun `week month and year start on the right days`() {
        assertEquals(epochDay(2024, 12, 9).toInt(), WidgetValues.weekStart(today))
        assertEquals(epochDay(2024, 12, 1).toInt(), WidgetValues.monthStart(today))
        assertEquals(epochDay(2024, 1, 1).toInt(), WidgetValues.yearStart(today))
        // A Monday is the start of its own week.
        assertEquals(epochDay(2024, 12, 9).toInt(), WidgetValues.weekStart(epochDay(2024, 12, 9).toInt()))
    }

    @Test
    fun `totals count only the right period`() {
        val d = data(ride("a", 50.0, listOf(at(today), at(today - 10), at(today - 40)), name = "x"))
        val s = summary(d)
        assertEquals(WidgetValue.Distance(50.0), WidgetValues.valueOf(WidgetSlot.KM_WEEK, s, today))
        assertEquals(WidgetValue.Distance(100.0), WidgetValues.valueOf(WidgetSlot.KM_MONTH, s, today))
        assertEquals(WidgetValue.Distance(150.0), WidgetValues.valueOf(WidgetSlot.KM_YEAR, s, today))
        assertEquals(WidgetValue.Count(3), WidgetValues.valueOf(WidgetSlot.TOTAL_RIDES, s, today))
    }

    @Test
    fun `a week without rides is zero km but a profile without rides is the empty state`() {
        val old = summary(data(ride("a", 30.0, listOf(at(today - 100)))))
        assertEquals(WidgetValue.Distance(0.0), WidgetValues.valueOf(WidgetSlot.KM_WEEK, old, today))
        val none = summary(data())
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_RIDES), WidgetValues.valueOf(WidgetSlot.KM_WEEK, none, today))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_RIDES), WidgetValues.valueOf(WidgetSlot.LAST_RIDE_DISTANCE, none, today))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_RIDES), WidgetValues.valueOf(WidgetSlot.TOTAL_RIDES, none, today))
    }

    @Test
    fun `the week is worked out when the widget is drawn not when it was saved`() {
        val s = summary(data(ride("a", 40.0, listOf(at(today)))))
        val nextWeek = today + 7
        assertEquals(WidgetValue.Distance(0.0), WidgetValues.valueOf(WidgetSlot.KM_WEEK, s, nextWeek))
    }

    @Test
    fun `last ride is the newest outing`() {
        val s = summary(data(ride("a", 10.0, listOf(at(today - 3))), ride("b", 86.2, listOf(at(today - 1)))))
        assertEquals(WidgetValue.Distance(86.2), WidgetValues.valueOf(WidgetSlot.LAST_RIDE_DISTANCE, s, today))
        assertEquals(WidgetValue.Day(today - 1), WidgetValues.valueOf(WidgetSlot.LAST_RIDE_DATE, s, today))
        // No recorded time: honest empty state, not "0 min".
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_RIDES), WidgetValues.valueOf(WidgetSlot.LAST_RIDE_DURATION, s, today))
    }

    @Test
    fun `the days follow the phone time zone`() {
        val late = today * dayMs + 23 * 3_600_000L
        val d = data(ride("a", 10.0, listOf(late)))
        assertEquals(today, WidgetSummaries.from(d, now, { 0 }, false).lastRide!!.day)
        assertEquals(today + 1, WidgetSummaries.from(d, now, { 120 }, false).lastRide!!.day)
    }

    @Test
    fun `the bike is an estimate and a missing garage is an empty state`() {
        val bike = Bike(id = "b", name = "Secret name", odometerKm = 12_480, maintenance = listOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 6_000)))
        val s = summary(data(bikes = listOf(bike)))
        assertEquals(WidgetValue.Distance(12_480.0, estimate = true), WidgetValues.valueOf(WidgetSlot.BIKE_ODOMETER, s, today))
        assertEquals(WidgetValue.Service(MaintenanceTask.ENGINE_OIL, ServiceLimit.Km(-480)), WidgetValues.valueOf(WidgetSlot.NEXT_SERVICE, s, today))
        // The bike name is the rider's own label for the garage: the one new text of #695.
        assertEquals("Secret name", s.bike!!.name)
        val none = summary(data())
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_BIKE), WidgetValues.valueOf(WidgetSlot.BIKE_ODOMETER, none, today))
        val noPlan = summary(data(bikes = listOf(Bike(id = "b", name = "B", odometerKm = 100, maintenanceReminders = false))))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_SERVICE), WidgetValues.valueOf(WidgetSlot.NEXT_SERVICE, noPlan, today))
        // An odometer never entered is not "0 km".
        val zero = summary(data(bikes = listOf(Bike(id = "b", name = "B"))))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_BIKE), WidgetValues.valueOf(WidgetSlot.BIKE_ODOMETER, zero, today))
    }

    private val fuelBike = Bike(id = "b", name = "V7", tankLitres = 16.0, kmPerLitre = 18.5, odometerKm = 12_480)

    @Test
    fun `safe range is tank times consumption times 85 percent`() {
        val s = summary(data(bikes = listOf(fuelBike)))
        assertEquals(WidgetValue.Distance(252.0, estimate = true), WidgetValues.valueOf(WidgetSlot.SAFE_RANGE, s, today))
        assertEquals(WidgetValue.Litres(16.0, estimate = false), WidgetValues.valueOf(WidgetSlot.TANK_SIZE, s, today))
        val missing = summary(data(bikes = listOf(Bike(id = "b", name = "B", odometerKm = 5))))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA), WidgetValues.valueOf(WidgetSlot.SAFE_RANGE, missing, today))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA), WidgetValues.valueOf(WidgetSlot.SAFE_RANGE, summary(data()), today))
    }

    @Test
    fun `fuel and cost of the next ride come from the typed price or the built in average`() {
        val typed = summary(data(ride("n", 142.0, date = today + 2), bikes = listOf(fuelBike), settings = AppSettings(fuelPricePerLitre = 1.8)))
        val litres = 142.0 / 18.5
        assertEquals(litres, (WidgetValues.valueOf(WidgetSlot.FUEL_NEXT_RIDE, typed, today) as WidgetValue.Litres).litres, 1e-9)
        assertEquals(litres * 1.8, (WidgetValues.valueOf(WidgetSlot.COST_NEXT_RIDE, typed, today) as WidgetValue.Cost).eur, 1e-9)
        // No typed price and a ride in Italy (two stops): the built-in average of the country is used.
        val stops = listOf(SavedStop(null, 45.46, 9.19), SavedStop(null, 45.81, 9.08))
        val auto = summary(data(ride("n", 142.0, date = today + 2, stops = stops), bikes = listOf(fuelBike)))
        assertTrue(WidgetValues.valueOf(WidgetSlot.COST_NEXT_RIDE, auto, today) is WidgetValue.Cost)
        // No ride: honest empty states, never a zero.
        val none = summary(data(bikes = listOf(fuelBike)))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_NEXT_RIDE), WidgetValues.valueOf(WidgetSlot.FUEL_NEXT_RIDE, none, today))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_NEXT_RIDE), WidgetValues.valueOf(WidgetSlot.REFUEL_STOP, none, today))
        // No consumption: litres and cost are missing, with the Garage as the way out.
        val noBike = summary(data(ride("n", 142.0, date = today + 2), bikes = listOf(Bike(id = "b", name = "B", odometerKm = 5))))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA), WidgetValues.valueOf(WidgetSlot.FUEL_NEXT_RIDE, noBike, today))
        // Litres known, price not: litres show and cost says "no price".
        val noPrice = summary(data(ride("n", 142.0, date = today + 2), bikes = listOf(fuelBike)))
        assertTrue(WidgetValues.valueOf(WidgetSlot.FUEL_NEXT_RIDE, noPrice, today) is WidgetValue.Litres)
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_PRICE), WidgetValues.valueOf(WidgetSlot.COST_NEXT_RIDE, noPrice, today))
    }

    @Test
    fun `a refuel stop is needed when the ride is longer than the safe range`() {
        val short = summary(data(ride("n", 142.0, date = today + 2), bikes = listOf(fuelBike)))
        assertEquals(WidgetValue.RefuelStop(false), WidgetValues.valueOf(WidgetSlot.REFUEL_STOP, short, today))
        val long = summary(data(ride("n", 400.0, date = today + 2), bikes = listOf(fuelBike)))
        assertEquals(WidgetValue.RefuelStop(true), WidgetValues.valueOf(WidgetSlot.REFUEL_STOP, long, today))
    }

    @Test
    fun `km since refuel counts from the saved refuel odometer`() {
        val tapped = data(bikes = listOf(fuelBike.copy(odometerKm = 12_368))).markRefuelled("b", now)
        val after = tapped.copy(bikes = tapped.bikes.map { it.copy(odometerKm = 12_480) })
        assertEquals(WidgetValue.Distance(112.0, estimate = true), WidgetValues.valueOf(WidgetSlot.KM_SINCE_REFUEL, summary(after), today))
        assertEquals(now, after.bikes.single().lastRefuelAt)
        // Never tapped: an empty state. An unset odometer is not saved as 0.
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_REFUEL), WidgetValues.valueOf(WidgetSlot.KM_SINCE_REFUEL, summary(data(bikes = listOf(fuelBike))), today))
        val noOdometer = data(bikes = listOf(fuelBike.copy(odometerKm = 0))).markRefuelled(null, now)
        assertNull(noOdometer.bikes.single().lastRefuelKm)
        assertEquals(now, noOdometer.bikes.single().lastRefuelAt)
    }

    @Test
    fun `the fuel summary has no place a country or a coordinate`() {
        val stops = listOf(SavedStop("Piazza Duomo", 45.464, 9.19), SavedStop("Como", 45.81, 9.08))
        val text = summary(data(ride("secret-id", 40.0, date = today + 1, stops = stops, start = "Milano", end = "Como"), bikes = listOf(fuelBike))).encode()
        listOf("Milano", "Como", "Duomo", "45.4", "9.19", "IT").forEach { assertFalse(text.contains(it), it) }
    }

    @Test
    fun `the next ride is the nearest planned day from today`() {
        val s = summary(data(ride("far", 200.0, date = today + 9, name = "Far"), ride("near", 142.0, date = today + 2, name = "Passo loop"), ride("past", 5.0, date = today - 1)))
        assertEquals("near", s.nextRide!!.rideId)
        assertEquals(WidgetValue.Text("Passo loop"), WidgetValues.valueOf(WidgetSlot.NEXT_RIDE_NAME, s, today))
        assertEquals(WidgetValue.Distance(142.0), WidgetValues.valueOf(WidgetSlot.NEXT_RIDE_DISTANCE, s, today))
        assertEquals(WidgetValue.Day(today + 2), WidgetValues.valueOf(WidgetSlot.NEXT_RIDE_DAY, s, today))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NOTHING_PLANNED), WidgetValues.valueOf(WidgetSlot.NEXT_RIDE_NAME, summary(data()), today))
    }

    @Test
    fun `a ride name that could give a place away is left out`() {
        val byTown = summary(data(ride("a", 10.0, date = today, name = "Ride to Como lake", end = "Como")))
        assertEquals(WidgetValue.PlannedRide, WidgetValues.valueOf(WidgetSlot.NEXT_RIDE_NAME, byTown, today))
        val fromEnds = summary(data(ride("a", 10.0, date = today, name = "Milano - Como")))
        assertEquals(WidgetValue.PlannedRide, WidgetValues.valueOf(WidgetSlot.NEXT_RIDE_NAME, fromEnds, today))
        val home = SavedStop(null, 45.0, 9.0)
        val zone = PrivateZone("z", "Home", 45.0, 9.0)
        val inZone = summary(data(ride("a", 10.0, date = today, name = "Sunday loop", stops = listOf(home, SavedStop(null, 46.0, 10.0))), settings = AppSettings()).copy(privateZones = listOf(zone)))
        assertEquals(WidgetValue.PlannedRide, WidgetValues.valueOf(WidgetSlot.NEXT_RIDE_NAME, inZone, today))
        assertFalse(inZone.encode().contains("Sunday loop"))
    }

    @Test
    fun `the saved summary has no coordinates places or ride names of the past`() {
        val stops = listOf(SavedStop("Piazza Duomo", 45.464, 9.19), SavedStop("Como", 45.81, 9.08))
        val d = data(ride("secret-id", 40.0, listOf(at(today)), name = "Morning in Milano", stops = stops, start = "Milano", end = "Como"))
        val text = summary(d).encode()
        listOf("Milano", "Como", "Duomo", "45.4", "9.19", "Morning").forEach { assertFalse(text.contains(it), it) }
    }

    @Test
    fun `the hide setting reaches the summary`() {
        assertFalse(summary(data()).hideAll)
        assertTrue(summary(data(settings = AppSettings(widgetHideSensitive = true))).hideAll)
    }

    @Test
    fun `old days are dropped to keep the summary small`() {
        val s = summary(data(ride("a", 10.0, listOf(at(today - 400), at(today)))))
        assertEquals(1, s.days.size)
        assertEquals(2, s.rideCount)
    }

    // --- Fuel left (#878) ---

    private fun tankBike(km: Int = 10_000, fromRides: Boolean = true) =
        Bike(id = "b", name = "Guzzi", tankLitres = 16.0, kmPerLitre = 20.0, odometerKm = km, odometerFromRides = fromRides)

    private fun filledData(ridden: Int = 0): ProfileData {
        val filled = data(bikes = listOf(tankBike())).markRefuelled(null, now)
        return filled.copy(bikes = filled.bikes.map { it.copy(odometerKm = it.odometerKm + ridden) })
    }

    @Test
    fun `fuel left shows the litres and the km worked out from the fill-up`() {
        val s = summary(filledData(ridden = 100))
        val left = WidgetValues.valueOf(WidgetSlot.FUEL_LEFT, s, today) as WidgetValue.FuelLeft
        assertEquals(11.0, left.litres, 1e-9)
        assertFalse(left.reserve)
        assertEquals(WidgetValue.Distance(187.0, estimate = true), WidgetValues.valueOf(WidgetSlot.KM_LEFT, s, today))
    }

    @Test
    fun `the widget and the Ride Display give the same km left for the same bike`() {
        for (ridden in listOf(0, 100, 270, 280, 900)) {
            val d = filledData(ridden)
            val bike = d.bikes.first()
            val widgetKm = (WidgetValues.valueOf(WidgetSlot.KM_LEFT, summary(d), today) as WidgetValue.Distance).km
            val navigation = io.github.nanunic9379.rideplan.route.RangeLeft(bike.rangeKm!!.toDouble(), bike.rangeStartKm).leftKm
            assertEquals(navigation, widgetKm, 1e-9, "after $ridden km")
        }
    }

    @Test
    fun `fuel left is a dash when anything is missing and never a guess`() {
        val empty = WidgetValue.Empty(WidgetEmpty.NO_ESTIMATE)
        assertEquals(empty, WidgetValues.valueOf(WidgetSlot.FUEL_LEFT, summary(data(bikes = listOf(tankBike()))), today))
        assertEquals(empty, WidgetValues.valueOf(WidgetSlot.KM_LEFT, summary(data(bikes = listOf(tankBike(km = 0))).markRefuelled(null, now)), today))
        assertEquals(empty, WidgetValues.valueOf(WidgetSlot.FUEL_LEFT, summary(data(bikes = listOf(tankBike(fromRides = false))).markRefuelled(null, now)), today))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_FUEL_DATA), WidgetValues.valueOf(WidgetSlot.FUEL_LEFT, summary(data(bikes = listOf(tankBike().copy(kmPerLitre = null))).markRefuelled(null, now)), today))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_BIKE), WidgetValues.valueOf(WidgetSlot.FUEL_LEFT, summary(data()), today))
    }

    @Test
    fun `the reserve state needs its own switch and the summary says when the fill-up can be undone`() {
        val low = filledData(ridden = 290)
        assertTrue((WidgetValues.valueOf(WidgetSlot.FUEL_LEFT, summary(low), today) as WidgetValue.FuelLeft).reserve)
        val off = low.copy(bikes = low.bikes.map { it.copy(reserveOnWidget = false) })
        assertFalse((WidgetValues.valueOf(WidgetSlot.FUEL_LEFT, summary(off), today) as WidgetValue.FuelLeft).reserve)
        val bike = summary(filledData()).bike!!
        assertEquals(now, bike.refuelAt)
        assertEquals(now + 120_000L, bike.undoUntil)
        assertNull(summary(data(bikes = listOf(tankBike()))).bike!!.refuelAt)
    }

    @Test
    fun `fuel left leads the Fuel preset and the fuel buttons are on by default`() {
        assertEquals(listOf(WidgetSlot.FUEL_LEFT, WidgetSlot.KM_LEFT, WidgetSlot.LAST_REFUEL), WidgetPreset.FUEL.slots.take(3))
        assertTrue(WidgetConfig.of(WidgetPreset.FUEL).fuelButtons)
        assertFalse(WidgetConfig.of(WidgetPreset.CUSTOM).fuelButtons)
        assertEquals(WidgetSlotGroup.FUEL, WidgetSlot.FUEL_LEFT.group)
        assertEquals(WidgetSlot.KM_LEFT, WidgetSlot.of("km_left"))
    }

    private fun v1(preset: WidgetPreset, slots: List<WidgetSlot>, buttons: Boolean = false) =
        WidgetConfig(version = 1, preset = preset.id, slots = slots.map { it.id }, fuelButtons = buttons)

    private val oldFuel10 = listOf(
        WidgetSlot.SAFE_RANGE, WidgetSlot.FUEL_NEXT_RIDE, WidgetSlot.COST_NEXT_RIDE, WidgetSlot.REFUEL_STOP, WidgetSlot.KM_SINCE_REFUEL,
        WidgetSlot.TANK_SIZE, WidgetSlot.NEXT_RIDE_DISTANCE, WidgetSlot.NEXT_RIDE_DAY, WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE,
    )
    private val fuel878 = WidgetPreset.FUEL.slots.filter { it != WidgetSlot.LAST_REFUEL } + WidgetSlot.NEXT_SERVICE

    @Test
    fun `a saved fuel widget with an old default tile set moves to the current default and gets the buttons`() {
        for (old in listOf(oldFuel10, oldFuel10.take(4), fuel878)) {
            val loaded = WidgetConfig.decode(v1(WidgetPreset.FUEL, old).encode())!!
            assertEquals(WidgetPreset.FUEL.slots.map { it.id }, loaded.slots)
            assertTrue(loaded.fuelButtons)
            assertEquals(WidgetConfig.CURRENT_VERSION, loaded.version)
        }
    }

    @Test
    fun `a fuel widget with customized tiles keeps them but gets the buttons`() {
        val custom = listOf(WidgetSlot.SAFE_RANGE, WidgetSlot.TANK_SIZE, WidgetSlot.KM_WEEK)
        val loaded = WidgetConfig.decode(v1(WidgetPreset.FUEL, custom).encode())!!
        assertEquals(custom.map { it.id }, loaded.slots)
        assertTrue(loaded.fuelButtons)
    }

    @Test
    fun `other presets are not touched by the migration`() {
        val config = v1(WidgetPreset.BIKE, oldFuel10)
        val loaded = WidgetConfig.decode(config.encode())!!
        assertEquals(config.slots, loaded.slots)
        assertFalse(loaded.fuelButtons)
        assertEquals(WidgetConfig.CURRENT_VERSION, loaded.version)
    }

    @Test
    fun `turning the fuel buttons off after the migration sticks`() {
        val off = WidgetConfig.decode(v1(WidgetPreset.FUEL, oldFuel10).encode())!!.copy(fuelButtons = false)
        val again = WidgetConfig.decode(off.encode())!!
        assertFalse(again.fuelButtons)
        assertEquals(off, again)
    }

    @Test
    fun `the last refuel slot shows the fill-up moment or a dash`() {
        val filled = summary(filledData())
        assertEquals(WidgetValue.Refueled(now), WidgetValues.valueOf(WidgetSlot.LAST_REFUEL, filled, today))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_ESTIMATE), WidgetValues.valueOf(WidgetSlot.LAST_REFUEL, summary(data(bikes = listOf(tankBike()))), today))
        assertEquals(WidgetSlotGroup.FUEL, WidgetSlot.LAST_REFUEL.group)
    }
}
