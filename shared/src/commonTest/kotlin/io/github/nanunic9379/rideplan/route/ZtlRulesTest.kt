package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.ztlVehicle
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The checked city rules, low-emission zones and avoidance of restricted zones (#287). */
class ZtlRulesTest {
    private val tuesday = ZtlTime(5, 2, 10 * 60)
    private fun ring(lat: Double, lon: Double, d: Double = 0.005) = listOf(
        LatLon(lat - d, lon - d), LatLon(lat - d, lon + d), LatLon(lat + d, lon + d), LatLon(lat + d, lon - d), LatLon(lat - d, lon - d),
    )

    private fun zone(id: String = "z", motorcycle: ZtlExemption? = null, moped: ZtlExemption? = null, tags: Array<Pair<String, String>> = emptyArray()) =
        Ztl(id, ring = ring(43.77, 11.25), tags = mapOf(*tags), motorcycleRule = motorcycle, mopedRule = moped)

    @Test
    fun exemptZoneIsAllowedForThatVehicleOnly() {
        val z = zone(motorcycle = ZtlExemption.ALLOWED, moped = ZtlExemption.NOT_ALLOWED, tags = arrayOf("access" to "no"))
        assertEquals(ZtlVerdict.ALLOWED, z.check(ZtlVehicle.MOTORCYCLE, tuesday))
        assertTrue(z.isExempt(ZtlVehicle.MOTORCYCLE))
        // The moped rule is its own: a motorcycle exemption never lets a moped in.
        assertEquals(ZtlVerdict.ACTIVE, z.check(ZtlVehicle.MOPED, tuesday))
        assertFalse(z.isExempt(ZtlVehicle.MOPED))
    }

    @Test
    fun notExemptPartialAndMissingRulesStillWarn() {
        assertEquals(ZtlVerdict.ACTIVE, zone(motorcycle = ZtlExemption.NOT_ALLOWED, tags = arrayOf("access" to "no")).check(ZtlVehicle.MOTORCYCLE, tuesday))
        assertEquals(ZtlVerdict.ACTIVE, zone(motorcycle = ZtlExemption.PARTIAL, tags = arrayOf("access" to "no")).check(ZtlVehicle.MOTORCYCLE, tuesday))
        assertEquals(ZtlVerdict.UNKNOWN, zone().check(ZtlVehicle.MOTORCYCLE, tuesday))
        assertNull(zone().exemption(ZtlVehicle.MOTORCYCLE))
    }

    @Test
    fun exemptZoneIsSilentOnTheRoute() {
        val onRide = ZtlOnRide(zone(motorcycle = ZtlExemption.ALLOWED), 1.0, 2.0, LatLon(43.77, 11.25), emptyList())
        assertEquals(emptyList(), ZtlAvoid.toAvoid(listOf(onRide), ZtlVehicle.MOTORCYCLE, tuesday, "it"))
        assertEquals(1, ZtlAvoid.toAvoid(listOf(onRide), ZtlVehicle.MOPED, tuesday, "it").size)
        // The watch on the ride stays silent too.
        assertNull(ZtlWatch(listOf(onRide), ZtlVehicle.MOTORCYCLE).update(900.0, tuesday))
        assertNotNull(ZtlWatch(listOf(onRide), ZtlVehicle.MOPED).update(900.0, tuesday))
    }

    @Test
    fun exemptionParsesTheThreeValuesOnly() {
        assertEquals(ZtlExemption.ALLOWED, ZtlExemption.parse("allowed"))
        assertEquals(ZtlExemption.NOT_ALLOWED, ZtlExemption.parse(" not_allowed "))
        assertEquals(ZtlExemption.PARTIAL, ZtlExemption.parse("PARTIAL"))
        assertNull(ZtlExemption.parse("maybe"))
        assertNull(ZtlExemption.parse(null))
    }

    @Test
    fun bikeChoosesTheVehicleClass() {
        assertEquals(ZtlVehicle.MOTORCYCLE, null.ztlVehicle)
        assertEquals(ZtlVehicle.MOTORCYCLE, Bike("a", "A", engine = Engine.OVER_150).ztlVehicle)
        assertEquals(ZtlVehicle.MOTORCYCLE, Bike("a", "A", engine = Engine.UP_TO_150).ztlVehicle)
        assertEquals(ZtlVehicle.MOPED, Bike("a", "A", engine = Engine.UP_TO_150, moped = true).ztlVehicle)
        // A big bike never reads the moped rules, whatever the flag says.
        assertEquals(ZtlVehicle.MOTORCYCLE, Bike("a", "A", engine = Engine.OVER_150, moped = true).ztlVehicle)
    }

    private fun file(extra: String, lez: String = "") = """
        {"format":1,"osmDate":"2026-12-01","closures":[],"cameras":[],
         "ztl":[{"id":"w1","ring":[[11.24,43.76],[11.26,43.76],[11.26,43.78],[11.24,43.78],[11.24,43.76]],"tags":{"access":"no"},"names":{"name":"ZTL Centro"}$extra}]$lez}
    """.trimIndent()

    @Test
    fun fileWithTheCheckedRuleKeys() {
        val z = RoadNotes.parse(file(""","motorcycleRule":"allowed","mopedRule":"partial","ruleNote":"Not in Tridente","ruleSource":"https://example.org/ztl","ruleChecked":"2026-12-10"""")).ztl!!.single()
        assertEquals(ZtlExemption.ALLOWED, z.motorcycleRule)
        assertEquals(ZtlExemption.PARTIAL, z.mopedRule)
        assertEquals("Not in Tridente", z.ruleNote)
        assertEquals("https://example.org/ztl", z.ruleSource)
        assertEquals("2026-12-10", z.ruleChecked)
    }

    @Test
    fun oldFileWithoutTheKeysStillReads() {
        val z = RoadNotes.parse(file("")).ztl!!.single()
        assertNull(z.motorcycleRule)
        assertNull(z.mopedRule)
        assertNull(z.ruleNote)
        assertNull(z.ruleSource)
        assertNull(z.ruleChecked)
        assertNull(RoadNotes.parse(file("")).lez)
        // An unknown value or a blank text is no rule, never a failure of the whole file.
        val odd = RoadNotes.parse(file(""","motorcycleRule":"sometimes","ruleNote":"  ","ruleSource":5""")).ztl!!.single()
        assertNull(odd.motorcycleRule)
        assertNull(odd.ruleNote)
        assertNull(odd.ruleSource)
    }

    @Test
    fun lowEmissionZonesAreReadAsTheirOwnList() {
        val lez = RoadNotes.parse(
            file("", ""","lez":[{"id":"r9","ring":[[11.2,43.7],[11.3,43.7],[11.3,43.8],[11.2,43.8],[11.2,43.7]],"tags":{"boundary":"low_emission_zone","name":"ZBE Firenze"},"names":{"name":"ZBE Firenze","name:de":"Umweltzone"}},{"id":"bad","ring":[]}]"""),
        ).lez!!
        assertEquals(1, lez.size)
        assertTrue(lez.single().isArea)
        assertEquals("ZBE Firenze", lez.single().name("it"))
        assertEquals("Umweltzone", lez.single().name("de"))
        assertTrue(lez.single().raw.contains("boundary=low_emission_zone"))
    }

    // --- avoiding restricted zones in a new route ---

    private val north = LatLon(43.70, 11.25)
    private val south = LatLon(43.84, 11.25)

    /** A straight ride north through the zone, and a ride around it. */
    private val through = listOf(north, south)
    private val around = listOf(north, LatLon(43.77, 11.30), south)

    @Test
    fun routeIsComputedAgainWithTheZoneExcluded() {
        val z = zone(tags = arrayOf("access" to "no"))
        var asked: List<AvoidedRoad>? = null
        val out = ZtlAvoid.around(through, { it }, listOf(z), emptyList(), ZtlVehicle.MOTORCYCLE, tuesday, "it") { avoid ->
            asked = avoid
            around
        }
        assertEquals(around, out.result)
        assertFalse(out.crossing)
        assertEquals(1, out.tries)
        assertEquals(listOf("z"), asked!!.map { it.id })
        assertEquals(listOf("z"), out.avoid.map { it.id })
    }

    @Test
    fun noSecondRouteWhenNothingMatters() {
        val exempt = zone(motorcycle = ZtlExemption.ALLOWED, tags = arrayOf("access" to "no"))
        val outside = zone("o", tags = arrayOf("access" to "yes", "access:conditional" to "no @ (Mo-Fr 20:00-22:00)"))
        for (zones in listOf(listOf(exempt), listOf(outside), emptyList())) {
            val out = ZtlAvoid.around(through, { it }, zones, emptyList(), ZtlVehicle.MOTORCYCLE, tuesday, "it") { error("not asked") }
            assertEquals(through, out.result)
            assertEquals(0, out.tries)
            assertFalse(out.crossing)
        }
    }

    @Test
    fun originalRouteIsKeptWhenThereIsNoWayAround() {
        val z = zone(tags = arrayOf("access" to "no"))
        val none = ZtlAvoid.around(through, { it }, listOf(z), emptyList(), ZtlVehicle.MOTORCYCLE, tuesday, "it") { null }
        assertEquals(through, none.result)
        assertTrue(none.crossing)
        assertEquals(emptyList(), none.avoid)
        // The engine answers, but the new road still goes through the zone: the first one is kept.
        val stuck = ZtlAvoid.around(through, { it }, listOf(z), emptyList(), ZtlVehicle.MOTORCYCLE, tuesday, "it") { through.reversed() }
        assertEquals(through, stuck.result)
        assertTrue(stuck.crossing)
    }

    @Test
    fun routeTriesAtMostThreeTimes() {
        val a = zone("a", tags = arrayOf("access" to "no"))
        val b = Ztl("b", ring = ring(43.74, 11.25), tags = mapOf("access" to "no"))
        val c = Ztl("c", ring = ring(43.81, 11.25), tags = mapOf("access" to "no"))
        var calls = 0
        val out = ZtlAvoid.around(through, { it }, listOf(a, b, c), emptyList(), ZtlVehicle.MOTORCYCLE, tuesday, "it") { avoid ->
            calls++
            if (avoid.size < 3) through else around
        }
        assertTrue(calls <= ZtlAvoid.MAX_TRIES)
        assertEquals(calls, out.tries)
    }

    @Test
    fun mopedReadsItsOwnRuleWhenAvoiding() {
        val z = zone(motorcycle = ZtlExemption.ALLOWED, moped = ZtlExemption.NOT_ALLOWED, tags = arrayOf("access" to "no"))
        val bike = ZtlAvoid.around(through, { it }, listOf(z), emptyList(), ZtlVehicle.MOTORCYCLE, tuesday, "it") { error("not asked") }
        assertEquals(0, bike.tries)
        val moped = ZtlAvoid.around(through, { it }, listOf(z), emptyList(), ZtlVehicle.MOPED, tuesday, "it") { around }
        assertEquals(1, moped.tries)
    }
}
