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
        // Public holidays, sunrise, vehicle weights: not guessed.
        assertEquals(ZtlVerdict.UNKNOWN, check("access:conditional" to "no @ (Mo-Fr 08:00-18:00; PH off)", at = tue(20)))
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
}
