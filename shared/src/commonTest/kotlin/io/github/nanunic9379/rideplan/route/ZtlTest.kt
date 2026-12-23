package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZtlTest {
    /** Tuesday (2) in May at the given hour and minute. */
    private fun tue(h: Int, m: Int = 0) = ZtlTime(5, 2, h * 60 + m)
    private fun sat(h: Int) = ZtlTime(5, 6, h * 60)
    private fun sun(h: Int) = ZtlTime(5, 7, h * 60)

    private fun check(vararg tags: Pair<String, String>, at: ZtlTime, vehicle: ZtlVehicle = ZtlVehicle.MOTORCYCLE) =
        ZtlRule.check(mapOf(*tags), vehicle, at)

    @Test
    fun unconditionalRestrictionIsAlwaysActive() {
        assertEquals(ZtlVerdict.ACTIVE, check("access" to "no", at = tue(3)))
        assertEquals(ZtlVerdict.ACTIVE, check("access" to "destination", at = sun(12)))
        assertEquals(ZtlVerdict.ACTIVE, check("motor_vehicle" to "private", at = tue(12)))
    }

    @Test
    fun scheduledRestrictionFollowsTheHours() {
        val tags = arrayOf("access" to "yes", "access:conditional" to "no @ (Mo-Fr 07:30-19:30; Sa 07:30-13:00)")
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(8)))
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(19, 29)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = tue(19, 30)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = tue(7, 29)))
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = sat(10)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = sat(14)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = sun(10)))
    }

    @Test
    fun scheduleWithoutAnyBaseValueIsOutsideHoursNotAllowed() {
        // No access=yes: outside the hours the data only says "not restricted by this schedule".
        val tags = arrayOf("motor_vehicle:conditional" to "no @ (Mo-Fr 08:00-18:00)")
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(9)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = tue(20)))
    }

    @Test
    fun hoursCrossingMidnightAndSeveralSpans() {
        val night = arrayOf("access:conditional" to "no @ (22:00-06:00)")
        assertEquals(ZtlVerdict.ACTIVE, check(*night, at = tue(23)))
        assertEquals(ZtlVerdict.ACTIVE, check(*night, at = tue(5)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*night, at = tue(12)))
        val two = arrayOf("access:conditional" to "no @ (Mo-Fr 07:00-10:00,16:00-19:00)")
        assertEquals(ZtlVerdict.ACTIVE, check(*two, at = tue(17)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*two, at = tue(12)))
        // A weekday after hours starts a new rule: Saturday is not 07:00-10:00 of Mo-Fr.
        val mixed = arrayOf("access:conditional" to "no @ (Mo-Fr 07:00-10:00, Sa 08:00-12:00)")
        assertEquals(ZtlVerdict.ACTIVE, check(*mixed, at = sat(9)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*mixed, at = sat(7)))
    }

    @Test
    fun monthsNarrowTheSchedule() {
        val tags = arrayOf("access:conditional" to "no @ (Oct-Mar Mo-Fr 08:00-18:00)")
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = tue(9)))
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = ZtlTime(11, 2, 9 * 60)))
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = ZtlTime(2, 2, 9 * 60)))
    }

    @Test
    fun allDayAndMidnightTimes() {
        assertEquals(ZtlVerdict.ACTIVE, check("access:conditional" to "no @ (24/7)", at = tue(3)))
        assertEquals(ZtlVerdict.ACTIVE, check("access:conditional" to "no @ (Mo-Su 00:00-24:00)", at = sun(23)))
    }

    @Test
    fun vehicleSpecificTagsWin() {
        // Cars and everything else banned, motorcycles allowed.
        assertEquals(ZtlVerdict.ALLOWED, check("access" to "no", "motorcycle" to "yes", at = tue(9)))
        assertEquals(ZtlVerdict.ACTIVE, check("access" to "yes", "motorcycle" to "no", at = tue(9)))
        // Motorcycles allowed only in the evening, banned for others by access.
        val tags = arrayOf("access" to "no", "motorcycle:conditional" to "yes @ (Mo-Fr 20:00-23:00)")
        assertEquals(ZtlVerdict.ALLOWED, check(*tags, at = tue(21)))
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(10)))
        // The moped tag counts only for the moped class.
        val moped = arrayOf("access" to "no", "moped" to "yes")
        assertEquals(ZtlVerdict.ACTIVE, check(*moped, at = tue(9)))
        assertEquals(ZtlVerdict.ALLOWED, check(*moped, at = tue(9), vehicle = ZtlVehicle.MOPED))
        // motor_vehicle covers motorcycles when there is no motorcycle tag.
        assertEquals(ZtlVerdict.ACTIVE, check("motor_vehicle" to "no", "vehicle" to "yes", at = tue(9)))
    }

    @Test
    fun unknownWhenNothingCanBeRead() {
        assertEquals(ZtlVerdict.UNKNOWN, check(at = tue(9)))
        assertEquals(ZtlVerdict.UNKNOWN, check("description" to "ZTL", at = tue(9)))
        // Sunrise, vehicle weights: not guessed.
        assertEquals(ZtlVerdict.UNKNOWN, check("access:conditional" to "no @ (sunrise-sunset)", at = tue(20)))
        assertEquals(ZtlVerdict.UNKNOWN, check("access" to "yes", "access:conditional" to "no @ (Mo-Fr 08:00-18:00 AND wet)", at = tue(20)))
        assertEquals(ZtlVerdict.UNKNOWN, check("access:conditional" to "no @ (May 1-May 20)", at = tue(20)))
        assertEquals(ZtlVerdict.UNKNOWN, check("access:conditional" to "no", at = tue(20)))
    }

    @Test
    fun scheduleParserRejectsWhatItDoesNotUnderstand() {
        assertNull(ZtlSchedule.parse("Mo-Fr 07:00-25:00"))
        assertNull(ZtlSchedule.parse("Mo-Fr 08:00-18:00; off"))
        assertNull(ZtlSchedule.parse(""))
        assertNotNull(ZtlSchedule.parse("Mo-Fr 07:00-19:00; Sa 07:00-13:00"))
        assertNotNull(ZtlSchedule.parse("Jun-Aug"))
    }

    @Test
    fun timeFromDateAndClock() {
        // 2026-05-12 is a Tuesday; picker millis are midnight UTC.
        val day = 20_585L * 86_400_000L
        assertEquals(ZtlTime(5, 2, 9 * 60 + 30), ZtlTime.of(day, 9 * 60 + 30))
        // Five days later is a Sunday.
        assertEquals(7, ZtlTime.of(day + 5 * 86_400_000L, 0).dayOfWeek)
    }

    @Test
    fun nowUsesTheLocalCalendarDay() {
        // 2026-05-12 23:30 UTC is already Wednesday 13 May 01:30 in UTC+2.
        val utc = 20_585L * 86_400_000L + (23 * 60 + 30) * 60_000L
        val t = ZtlTime.now(utc, 90)
        assertEquals(3, t.dayOfWeek)
        assertEquals(5, t.month)
        assertEquals(90, t.minute)
        // 02:00 UTC on a Tuesday is Monday 21:00 at UTC-5.
        val u = ZtlTime.now(20_585L * 86_400_000L + 2 * 3_600_000L, 21 * 60)
        assertEquals(1, u.dayOfWeek)
    }

    // --- file ---

    @Test
    fun fileWithZtlIsParsed() {
        val json = """{"format":1,"osmDate":"2026-05-01","closures":[],"cameras":[],"ztl":[
          {"id":"w1","highway":"residential","line":[[10.0,45.0],[10.0,45.001]],"tags":{"access":"no","motorcycle:conditional":"yes @ (Su)"},"names":{"name":"ZTL Centro"}},
          {"id":"r2","ring":[[10.0,45.0],[10.1,45.0],[10.1,45.1],[10.0,45.0]],"tags":{"access:conditional":"no @ (Mo-Fr 07:00-19:00)"}},
          {"id":"bad","line":[[10.0,45.0]]}]}"""
        val ztl = RoadNotes.parse(json).ztl!!
        assertEquals(listOf("w1", "r2"), ztl.map { it.id })
        assertTrue(ztl[1].isArea)
        assertEquals("ZTL Centro", ztl[0].name("it"))
        assertEquals("access=no; motorcycle:conditional=yes @ (Su)", ztl[0].raw)
    }

    @Test
    fun fileWithoutZtlSaysNothing() {
        // Built before #287: null, not "no ZTL".
        assertNull(RoadNotes.parse("""{"format":1,"osmDate":"x","closures":[],"cameras":[]}""").ztl)
        assertEquals(emptyList(), RoadNotes.parse("""{"format":1,"osmDate":"x","closures":[],"cameras":[],"ztl":[]}""").ztl)
    }

    // --- along the ride ---

    private fun north(from: Double, to: Double, lon: Double = 10.0): List<LatLon> {
        val n = kotlin.math.round(abs(to - from) / 0.01).toInt()
        return (0..n).map { LatLon(from + it * (to - from) / n, lon) }
    }

    private fun square(lat: Double, lon: Double, half: Double) =
        listOf(LatLon(lat - half, lon - half), LatLon(lat - half, lon + half), LatLon(lat + half, lon + half), LatLon(lat + half, lon - half), LatLon(lat - half, lon - half))

    @Test
    fun rideThroughAZoneIsFoundWithItsEntry() {
        val zone = Ztl("r1", ring = square(46.25, 10.0, 0.03), names = mapOf("name" to "ZTL Centro"), tags = mapOf("access" to "no"))
        val found = ZtlAlong.onRide(north(46.0, 46.5), listOf(zone)).single()
        assertEquals(46.22, found.entry.lat, 0.003)
        assertTrue(found.toKm - found.fromKm in 6.0..7.2)
        assertTrue(found.avoidable)
        // A ring of 20 km is small enough: the zone itself is excluded.
        assertEquals("ZTL Centro", found.avoided("it").name)
    }

    @Test
    fun aZoneBesideTheRideOrOnlyBrushedIsNotFound() {
        val beside = Ztl("r1", ring = square(46.25, 10.1, 0.03))
        assertTrue(ZtlAlong.onRide(north(46.0, 46.5), listOf(beside)).isEmpty())
        // The ride clips a tiny zone (about 20 m across): under 30 m inside.
        val brush = Ztl("r2", ring = square(46.25, 10.0, 0.0001))
        assertTrue(ZtlAlong.onRide(north(46.0, 46.5), listOf(brush)).isEmpty())
    }

    @Test
    fun smallZoneIsExcludedWholeAndBigOneWithASquareAtTheEntry() {
        val small = Ztl("r1", ring = square(46.25, 10.0, 0.01))
        val foundSmall = ZtlAlong.onRide(north(46.0, 46.5), listOf(small)).single()
        assertEquals(small.ring, foundSmall.avoided(null).area)
        val big = Ztl("r2", ring = square(46.25, 10.0, 0.5))
        val found = ZtlAlong.onRide(north(46.0, 46.5), listOf(big)).single()
        val area = found.avoided(null).area
        assertEquals(5, area.size)
        assertTrue(area.all { abs(it.lat - found.entry.lat) < 0.01 })
    }

    @Test
    fun startingInsideCannotBeAvoided() {
        val zone = Ztl("r1", ring = square(46.0, 10.0, 0.03))
        val found = ZtlAlong.onRide(north(46.0, 46.5), listOf(zone)).single()
        assertEquals(0.0, found.fromKm, 0.01)
        assertTrue(!found.avoidable)
    }

    @Test
    fun restrictedRoadAlongTheRideIsFound() {
        val road = Ztl("w1", line = north(46.2, 46.25), highway = "residential", tags = mapOf("access:conditional" to "yes @ (Su)"), names = mapOf("name" to "Via Centro"))
        val found = ZtlAlong.onRide(north(46.0, 46.5), listOf(road)).single()
        assertEquals("Via Centro", found.zone.name(null))
        assertEquals(46.225, found.middle.lat, 0.01)
        // Crossing it is not riding on it.
        val across = Ztl("w2", line = listOf(LatLon(46.3, 9.99), LatLon(46.3, 10.01)))
        assertTrue(ZtlAlong.onRide(north(46.0, 46.5), listOf(across)).isEmpty())
    }

    @Test
    fun roadInsideAFoundZoneIsPartOfIt() {
        val zone = Ztl("r1", ring = square(46.25, 10.0, 0.03))
        val road = Ztl("w1", line = north(46.24, 46.26), tags = mapOf("access" to "no"))
        assertEquals(listOf("r1"), ZtlAlong.onRide(north(46.0, 46.5), listOf(road, zone)).map { it.zone.id })
    }

    @Test
    fun kmFollowTheEngineLength() {
        val zone = Ztl("r1", ring = square(46.25, 10.0, 0.03))
        val plain = ZtlAlong.onRide(north(46.0, 46.5), listOf(zone)).single()
        val scaled = ZtlAlong.onRide(north(46.0, 46.5), listOf(zone), totalKm = 100.0).single()
        assertTrue(scaled.fromKm / plain.fromKm > 1.5)
    }

    // --- navigation ---

    private fun onRide(id: String, from: Double, to: Double, vararg tags: Pair<String, String>) =
        ZtlOnRide(Ztl(id, tags = mapOf(*tags)), from, to, LatLon(0.0, 0.0), emptyList())

    @Test
    fun watchWarnsOnceWithin500mAndKeepsShowingWhileInside() {
        val watch = ZtlWatch(listOf(onRide("a", 2.0, 2.4, "access" to "no")))
        assertNull(watch.update(1_000.0, tue(9)))
        val near = watch.update(1_700.0, tue(9))!!
        assertTrue(near.announce)
        assertEquals(300.0, near.distanceM, 0.1)
        assertEquals(ZtlVerdict.ACTIVE, near.verdict)
        assertTrue(!watch.update(1_800.0, tue(9))!!.announce)
        val inside = watch.update(2_100.0, tue(9))!!
        assertTrue(inside.inside)
        assertTrue(!inside.announce)
        assertNull(watch.update(2_500.0, tue(9)))
    }

    @Test
    fun watchStaysQuietWhenTheMappedScheduleIsClosedOrMotorcyclesAllowed() {
        val scheduled = onRide("a", 2.0, 2.4, "access:conditional" to "no @ (Mo-Fr 08:00-18:00)")
        val open = onRide("b", 3.0, 3.2, "access" to "no", "motorcycle" to "yes")
        val unknown = onRide("c", 4.0, 4.2)
        val watch = ZtlWatch(listOf(scheduled, open, unknown))
        assertNull(watch.update(1_800.0, tue(22)))
        assertNull(watch.update(2_800.0, tue(9)))
        // Unknown rules still warn: "may be restricted".
        assertEquals(ZtlVerdict.UNKNOWN, watch.update(3_800.0, tue(9))!!.verdict)
        // The scheduled one warns in its hours.
        assertEquals(ZtlVerdict.ACTIVE, ZtlWatch(listOf(scheduled)).update(1_800.0, tue(9))!!.verdict)
    }

    @Test
    fun neighbouringPiecesOfOneZoneAreAnnouncedOnce() {
        val a = onRide("a", 2.0, 2.1, "access" to "no")
        val b = onRide("b", 2.2, 2.3, "access" to "no")
        val watch = ZtlWatch(listOf(a, b))
        assertTrue(watch.update(1_700.0, tue(9))!!.announce)
        assertTrue(!watch.update(2_150.0, tue(9))!!.announce)
    }

    // --- public holidays (PH) and "off" ---

    private fun day(y: Int, m: Int, d: Int) = ZtlTime.epochDay(y, m, d)

    @Test
    fun easterAndNationalHolidays() {
        assertEquals(day(2024, 3, 31), ItalianHolidays.easter(2024))
        assertEquals(day(2025, 4, 20), ItalianHolidays.easter(2025))
        assertEquals(day(2026, 4, 5), ItalianHolidays.easter(2026))
        assertEquals(day(2027, 3, 28), ItalianHolidays.easter(2027))
        assertTrue(ItalianHolidays.isHoliday(day(2026, 4, 6)))
        assertTrue(ItalianHolidays.isHoliday(day(2026, 6, 2)))
        assertTrue(ItalianHolidays.isHoliday(day(2026, 12, 8)))
        assertTrue(!ItalianHolidays.isHoliday(day(2026, 5, 12)))
        assertTrue(!ItalianHolidays.isHoliday(day(2026, 4, 7)))
        assertEquals(20_585L, day(2026, 5, 12))
        assertEquals(Triple(2026, 5, 12), ZtlTime.civil(20_585L))
    }

    @Test
    fun timeKnowsHolidays() {
        val ferragosto = ZtlTime.of(day(2026, 8, 15) * 86_400_000L, 600)
        assertTrue(ferragosto.holiday)
        assertTrue(!ferragosto.previousHoliday)
        val after = ZtlTime.of(day(2026, 8, 16) * 86_400_000L, 60)
        assertTrue(!after.holiday)
        assertTrue(after.previousHoliday)
    }

    @Test
    fun holidayOffLiftsTheRestriction() {
        val s = ZtlSchedule.parse("Mo-Sa 08:00-20:00; PH off")!!
        assertTrue(s.matches(tue(10)))
        assertTrue(!s.matches(tue(10).copy(holiday = true)))
        assertTrue(!s.matches(sun(10)))
        val tags = arrayOf("motor_vehicle:conditional" to "no @ (Mo-Sa 07:30-19:30; PH off)")
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(9)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = tue(9).copy(holiday = true)))
    }

    @Test
    fun holidayRulesReplaceTheWeekdayOnes() {
        val sundays = ZtlSchedule.parse("Su,PH 10:00-18:00")!!
        assertTrue(sundays.matches(sun(11)))
        assertTrue(sundays.matches(tue(11).copy(holiday = true)))
        assertTrue(!sundays.matches(tue(11)))
        val s = ZtlSchedule.parse("Mo-Sa 08:00-20:00; PH 10:00-12:00")!!
        assertTrue(s.matches(tue(9)))
        assertTrue(!s.matches(tue(9).copy(holiday = true)))
        assertTrue(s.matches(tue(11).copy(holiday = true)))
    }

    @Test
    fun offForDaysAndMonths() {
        val s = ZtlSchedule.parse("Mo-Sa 08:00-20:00; Sa off; Aug off")!!
        assertTrue(s.matches(tue(10)))
        assertTrue(!s.matches(sat(10)))
        assertTrue(!s.matches(ZtlTime(8, 2, 600)))
    }

    @Test
    fun nightSpanEndsOnAHolidayEve() {
        val s = ZtlSchedule.parse("Mo-Sa 22:00-06:00; PH off")!!
        assertTrue(s.matches(tue(2)))
        // Monday was a holiday: no night restriction from Monday into Tuesday.
        assertTrue(!s.matches(tue(2).copy(previousHoliday = true)))
    }

    @Test
    fun holidayFormsNotUnderstood() {
        assertNull(ZtlSchedule.parse("Mo-Fr off 08:00-10:00"))
        assertNull(ZtlSchedule.parse("off"))
        assertNull(ZtlSchedule.parse("PHX 08:00-10:00"))
        assertNull(ZtlSchedule.parse("SHX off"))
        // Only the day before and the day after a holiday are known.
        assertNull(ZtlSchedule.parse("PH +2 days off"))
    }

    // --- rule forms that used to read as unknown (#287): SH, PH +1 day, hours with off ---

    /** Tuesday in July: school holidays may fall here. */
    private fun julyTue(h: Int) = ZtlTime(7, 2, h * 60, schoolHolidayMaybe = true)

    @Test
    fun schoolHolidaysAreReadAndDependOnTheDate() {
        val s = ZtlSchedule.parse("Mo-Fr 08:00-18:00; SH off")!!
        // Outside the weeks where school holidays can fall, the SH rule changes nothing.
        assertEquals(ZtlSchedule.Match.YES, s.state(tue(9)))
        assertEquals(ZtlSchedule.Match.NO, s.state(tue(20)))
        // In July the answer depends on the school calendar of the region: maybe.
        assertEquals(ZtlSchedule.Match.MAYBE, s.state(julyTue(9)))
        assertTrue(!s.matches(julyTue(9)))
        // Outside the hours it is "no" whatever the calendar says.
        assertEquals(ZtlSchedule.Match.NO, s.state(julyTue(20)))
        val tags = arrayOf("access:conditional" to "no @ (Mo-Fr 08:00-18:00; SH off)")
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(9)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = tue(20)))
        assertEquals(ZtlVerdict.UNKNOWN, check(*tags, at = julyTue(9)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = julyTue(20)))
    }

    @Test
    fun schoolHolidayOnlyRestriction() {
        // "Restricted only in school time": SH rules replace the ordinary ones on those days.
        val s = ZtlSchedule.parse("Mo-Fr 07:30-14:00; SH off")!!
        assertEquals(ZtlSchedule.Match.MAYBE, s.state(julyTue(9)))
        val onlyHolidays = ZtlSchedule.parse("SH 10:00-12:00")!!
        assertEquals(ZtlSchedule.Match.NO, onlyHolidays.state(tue(11)))
        assertEquals(ZtlSchedule.Match.MAYBE, onlyHolidays.state(julyTue(11)))
    }

    @Test
    fun schoolHolidayWindowsAreConservative() {
        assertTrue(ItalianHolidays.mayBeSchoolHoliday(day(2026, 7, 14)))
        assertTrue(ItalianHolidays.mayBeSchoolHoliday(day(2026, 12, 28)))
        assertTrue(ItalianHolidays.mayBeSchoolHoliday(day(2026, 1, 3)))
        assertTrue(ItalianHolidays.mayBeSchoolHoliday(day(2026, 4, 2)))
        assertTrue(!ItalianHolidays.mayBeSchoolHoliday(day(2026, 5, 12)))
        assertTrue(!ItalianHolidays.mayBeSchoolHoliday(day(2026, 10, 20)))
        assertTrue(ZtlTime.of(day(2026, 7, 14) * 86_400_000L, 600).schoolHolidayMaybe)
        assertTrue(!ZtlTime.of(day(2026, 5, 12) * 86_400_000L, 600).schoolHolidayMaybe)
    }

    @Test
    fun dayAfterAHolidayIsRead() {
        val s = ZtlSchedule.parse("Mo-Fr 08:00-18:00; PH +1 day off")!!
        assertTrue(s.matches(tue(10)))
        assertTrue(!s.matches(tue(10).copy(previousHoliday = true)))
        assertTrue(!s.matches(sun(10)))
        // A restriction on the day after a holiday.
        val only = ZtlSchedule.parse("PH +1 day 08:00-20:00")!!
        assertTrue(only.matches(tue(10).copy(previousHoliday = true)))
        assertTrue(!only.matches(tue(10)))
        // The day before.
        val before = ZtlSchedule.parse("PH -1 day 08:00-20:00")!!
        assertTrue(before.matches(tue(10).copy(nextHoliday = true)))
        assertTrue(!before.matches(tue(10)))
        val tags = arrayOf("access:conditional" to "no @ (Mo-Fr 08:00-18:00; PH +1 day off)")
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(10)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = tue(10).copy(previousHoliday = true)))
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(10).copy(holiday = true)))
    }

    @Test
    fun dayAfterAHolidayKnowsTheCalendar() {
        val s = ZtlSchedule.parse("Mo-Sa 08:00-20:00; PH +1 day off")!!
        // Monday 6 April 2026 is Easter Monday: Tuesday 7 April is the day after a holiday.
        val tuesday = ZtlTime.of(day(2026, 4, 7) * 86_400_000L, 600)
        assertTrue(tuesday.previousHoliday)
        assertTrue(!s.matches(tuesday))
        val nextWeek = ZtlTime.of(day(2026, 4, 14) * 86_400_000L, 600)
        assertTrue(s.matches(nextWeek))
        // The day before Christmas Day: 24 December 2026.
        val eve = ZtlTime.of(day(2026, 12, 24) * 86_400_000L, 600)
        assertTrue(eve.nextHoliday)
        assertTrue(!ZtlTime.of(day(2026, 12, 23) * 86_400_000L, 600).nextHoliday)
    }

    @Test
    fun nightSpanSeesTheHolidayOfThePreviousDay() {
        val s = ZtlSchedule.parse("Mo-Sa 22:00-06:00; PH +1 day off")!!
        // At 02:00 on Tuesday the span started on Monday evening; Monday was itself the day after a holiday.
        assertTrue(!s.matches(tue(2).copy(holidayTwoBefore = true)))
        assertTrue(s.matches(tue(2)))
    }

    @Test
    fun hoursWithOffCutThemOutOfTheDay() {
        val s = ZtlSchedule.parse("Mo-Fr 08:00-20:00; Mo-Fr 12:00-14:00 off")!!
        assertTrue(s.matches(tue(9)))
        assertTrue(!s.matches(tue(12)))
        assertTrue(!s.matches(tue(13, 59)))
        assertTrue(s.matches(tue(14)))
        assertTrue(s.matches(tue(19, 59)))
        assertTrue(!s.matches(tue(20)))
        assertTrue(!s.matches(sat(9)))
        val tags = arrayOf("access" to "yes", "access:conditional" to "no @ (Mo-Fr 08:00-20:00; Mo-Fr 12:00-14:00 off)")
        assertEquals(ZtlVerdict.ACTIVE, check(*tags, at = tue(10)))
        assertEquals(ZtlVerdict.OUTSIDE_HOURS, check(*tags, at = tue(13)))
    }

    @Test
    fun hoursWithOffForHolidaysAndNights() {
        val s = ZtlSchedule.parse("Mo-Su 00:00-24:00; PH 10:00-12:00 off")!!
        assertTrue(s.matches(tue(9).copy(holiday = true)))
        assertTrue(!s.matches(tue(11).copy(holiday = true)))
        assertTrue(s.matches(tue(11)))
        // A cut out of a span past midnight keeps the early hours of the next day.
        val night = ZtlSchedule.parse("Mo-Fr 22:00-06:00; Mo-Fr 23:00-24:00 off")!!
        assertTrue(night.matches(tue(22, 30)))
        assertTrue(!night.matches(tue(23, 30)))
        assertTrue(night.matches(tue(3)))
        // Without a day the cut applies every day.
        val daily = ZtlSchedule.parse("Mo-Su 08:00-20:00; 12:00-14:00 off")!!
        assertTrue(!daily.matches(sun(13)))
        assertTrue(daily.matches(sun(15)))
    }

    // --- whole map ---

    private val square = Ztl("way/1", ring = listOf(LatLon(45.0, 9.0), LatLon(45.0, 9.01), LatLon(45.01, 9.01), LatLon(45.01, 9.0), LatLon(45.0, 9.0)))
    private val inner = Ztl("way/2", ring = listOf(LatLon(45.004, 9.004), LatLon(45.004, 9.006), LatLon(45.006, 9.006), LatLon(45.006, 9.004), LatLon(45.004, 9.004)))
    private val road = Ztl("way/3", line = listOf(LatLon(45.02, 9.0), LatLon(45.02, 9.01)), highway = "residential")

    @Test
    fun tapPicksTheSmallestZoneOrANearbyRoad() {
        val zones = listOf(square, inner, road)
        assertEquals("way/2", ZtlMap.at(zones, LatLon(45.005, 9.005), 20.0)?.id)
        assertEquals("way/1", ZtlMap.at(zones, LatLon(45.001, 9.001), 20.0)?.id)
        // About 11 m north of the road.
        assertEquals("way/3", ZtlMap.at(zones, LatLon(45.0201, 9.005), 20.0)?.id)
        assertNull(ZtlMap.at(zones, LatLon(45.0201, 9.005), 5.0))
        assertNull(ZtlMap.at(zones, LatLon(45.03, 9.005), 20.0))
    }

    @Test
    fun mapLinesForEveryZone() {
        val json = ZtlMap.geoJson(listOf(square, road, Ztl("node/9")))
        assertEquals(2, Regex("LineString").findAll(json).count())
        assertTrue(json.startsWith("""{"type":"FeatureCollection""""))
        assertTrue(abs(ZtlMap.metresPerPoint(0.0, 0.0) - 78_271.5) < 1.0)
        assertTrue(abs(ZtlMap.metresPerPoint(1.0, 60.0) - 78_271.5 / 4) < 1.0)
    }

    // --- off the route: every zone of the file around the rider ---

    /** A zone of about 440 m a side, centred 1 km north of [rider]. */
    private val rider = LatLon(43.77, 11.25)
    private fun zoneNorth(id: String, vararg tags: Pair<String, String>) =
        Ztl(id, ring = square(rider.lat + 1_000.0 / 111_320, rider.lon, 0.002), tags = mapOf(*tags))

    @Test
    fun destinationMovesAlongTheBearing() {
        val p = ZtlNearbyWatch.destination(rider, 90.0, 1_000.0)
        assertEquals(rider.lat, p.lat, 1e-9)
        assertEquals(1.0, io.github.nanunic9379.rideplan.ride.distanceKm(rider, p), 0.01)
        assertEquals(rider.lat + 1_000.0 / 111_320, ZtlNearbyWatch.destination(rider, 0.0, 1_000.0).lat, 1e-9)
    }

    @Test
    fun nearbyWarnsOnlyForAZoneStraightAhead() {
        val zone = zoneNorth("r1", "access" to "no")
        // The zone's edge is about 780 m north: out of 500 m, inside 1000 m.
        assertNull(ZtlNearbyWatch(listOf(zone)).update(rider, 0.0, tue(9)))
        val near = ZtlNearbyWatch(listOf(zone), warnM = 1_000.0).update(rider, 0.0, tue(9))!!
        assertEquals("r1", near.zone.id)
        assertTrue(near.distanceM in 760.0..800.0, "${near.distanceM}")
        assertTrue(near.announce)
        assertTrue(!near.inside)
        // Riding away from it, or standing still: nothing.
        assertNull(ZtlNearbyWatch(listOf(zone), warnM = 1_000.0).update(rider, 180.0, tue(9)))
        assertNull(ZtlNearbyWatch(listOf(zone), warnM = 1_000.0).update(rider, null, tue(9)))
        // Zero turns the warning off.
        assertNull(ZtlNearbyWatch(listOf(zone), warnM = 0.0).update(LatLon(zone.ring[0].lat + 0.001, rider.lon), 0.0, tue(9)))
    }

    @Test
    fun nearbyAnnouncesOnceAndShowsInside() {
        val shared = HashSet<String>()
        val watch = ZtlNearbyWatch(listOf(zoneNorth("r1")), warnM = 1_000.0, announced = shared)
        assertTrue(watch.update(rider, 0.0, tue(9))!!.announce)
        assertTrue(!watch.update(rider, 0.0, tue(9))!!.announce)
        assertEquals(setOf("r1"), shared)
        val centre = LatLon(rider.lat + 1_000.0 / 111_320, rider.lon)
        val inside = watch.update(centre, null, tue(9))!!
        assertTrue(inside.inside)
        assertEquals(0.0, inside.distanceM)
        assertEquals(ZtlVerdict.UNKNOWN, inside.verdict)
        // Already named on the route: the detour does not say it again.
        assertTrue(!ZtlNearbyWatch(listOf(zoneNorth("r1")), warnM = 1_000.0, announced = hashSetOf("r1")).update(rider, 0.0, tue(9))!!.announce)
    }

    @Test
    fun nearbyIgnoresZonesOpenNowAndPicksTheRestrictedRoad() {
        val scheduled = zoneNorth("r1", "access:conditional" to "no @ (Mo-Fr 08:00-18:00)")
        assertNull(ZtlNearbyWatch(listOf(scheduled), warnM = 1_000.0).update(rider, 0.0, tue(22)))
        assertNotNull(ZtlNearbyWatch(listOf(scheduled), warnM = 1_000.0).update(rider, 0.0, tue(9)))
        val open = zoneNorth("r2", "access" to "no", "motorcycle" to "yes")
        assertNull(ZtlNearbyWatch(listOf(open), warnM = 1_000.0).update(rider, 0.0, tue(9)))
        // A restricted road the rider is on counts as inside.
        val road = Ztl("w1", line = listOf(LatLon(rider.lat, rider.lon - 0.01), LatLon(rider.lat, rider.lon + 0.01)), tags = mapOf("access" to "no"))
        val on = ZtlNearbyWatch(listOf(road)).update(LatLon(rider.lat + 5.0 / 111_320, rider.lon), 90.0, tue(9))!!
        assertTrue(on.inside)
        assertEquals("w1", on.zone.id)
    }
}
