package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoadConditionsAlongTest {
    private val t0 = 1_700_000_000_000L
    private val day = RoadCondition.MS_PER_DAY

    /** Straight north along lon 10, a point every 0.01 degrees (about 1.1 km). */
    private fun north(from: Double, to: Double): List<LatLon> {
        val n = kotlin.math.round(abs(to - from) / 0.01).toInt()
        return (0..n).map { LatLon(from + it * (to - from) / n, 10.0) }
    }

    private fun cond(id: String, lat: Double, lon: Double = 10.0, heading: Double? = null, category: ConditionCategory = ConditionCategory.POTHOLE) =
        RoadCondition(id, category, ConditionSeverity.MEDIUM, lat, lon, heading, t0, t0 + category.defaultExpiryDays * day, authorId = "me")

    private val ride = north(46.0, 46.5)

    @Test
    fun conditionOnTheRouteGetsMetresAlong() {
        val r = RoadConditionsAlong.match(ride, listOf(cond("a", 46.25)), t0)
        assertEquals(1, r.size)
        assertTrue(abs(r[0].m - 27_800) < 300, "m=${r[0].m}")
        assertTrue(r[0].offM < 1.0)
        assertTrue(abs(r[0].bearingDeg) < 1.0 || abs(r[0].bearingDeg - 360) < 1.0)
    }

    @Test
    fun farFromTheLineIsLeftOut() {
        // 0.001 deg of longitude at 46 is about 77 m.
        assertTrue(RoadConditionsAlong.match(ride, listOf(cond("far", 46.25, lon = 10.001)), t0).isEmpty())
        assertEquals(1, RoadConditionsAlong.match(ride, listOf(cond("near", 46.25, lon = 10.0002)), t0).size)
    }

    @Test
    fun outsideTheBoxIsLeftOut() {
        assertTrue(RoadConditionsAlong.match(ride, listOf(cond("a", 50.0)), t0).isEmpty())
    }

    @Test
    fun sameDirectionKeptOppositeDropped() {
        val ok = cond("same", 46.1, heading = 10.0)
        val wrong = cond("opposite", 46.2, heading = 180.0)
        val both = cond("both", 46.3, heading = null)
        val side = cond("side", 46.4, heading = 90.0)
        assertEquals(listOf("same", "both"), RoadConditionsAlong.match(ride, listOf(ok, wrong, both, side), t0).map { it.condition.id })
    }

    @Test
    fun directionWrapsAroundNorth() {
        assertTrue(RoadConditionsAlong.headingFits(350.0, 5.0))
        assertTrue(RoadConditionsAlong.headingFits(5.0, 355.0))
        assertTrue(!RoadConditionsAlong.headingFits(120.0, 5.0))
        assertTrue(RoadConditionsAlong.headingFits(null, 200.0))
    }

    @Test
    fun reversedRouteFlipsWhichDirectionFits() {
        val back = ride.reversed()
        val c = cond("a", 46.25, heading = 180.0)
        assertTrue(RoadConditionsAlong.match(ride, listOf(c), t0).isEmpty())
        assertEquals(1, RoadConditionsAlong.match(back, listOf(c), t0).size)
    }

    @Test
    fun expiredResolvedAreIgnored() {
        val oil = cond("oil", 46.1, category = ConditionCategory.OIL_WET)
        val fixed = cond("fixed", 46.2).resolve(t0)!!
        val ok = cond("ok", 46.3)
        val now = t0 + 4 * day
        assertEquals(listOf("ok"), RoadConditionsAlong.match(ride, listOf(oil, fixed, ok), now).map { it.condition.id })
    }

    @Test
    fun pendingAndDisputedStillMatch() {
        val p = RoadCondition.pending("p", 46.1, 10.0, 0.0, t0, "me")
        val d = cond("d", 46.2).review("bob", false, t0 + 1)
        assertEquals(listOf("p", "d"), RoadConditionsAlong.match(ride, listOf(d, p), t0 + 2).map { it.condition.id })
    }

    @Test
    fun outAndBackRouteMatchesOncePerFittingPass() {
        // Up the road and back down the same road: 55 km apart, so two passes.
        val loop = north(46.0, 46.5) + north(46.5, 46.0).drop(1)
        val both = cond("both", 46.25)
        val upOnly = cond("up", 46.25, heading = 0.0)
        val r = RoadConditionsAlong.match(loop, listOf(both, upOnly), t0)
        assertEquals(2, r.count { it.condition.id == "both" })
        assertEquals(1, r.count { it.condition.id == "up" })
        assertTrue(r.first { it.condition.id == "up" }.m < 30_000)
    }

    @Test
    fun resultsAreOrderedAlongTheRoute() {
        val r = RoadConditionsAlong.match(ride, listOf(cond("late", 46.4), cond("early", 46.1)), t0)
        assertEquals(listOf("early", "late"), r.map { it.condition.id })
    }

    @Test
    fun emptyInputsGiveNothing() {
        assertTrue(RoadConditionsAlong.match(emptyList(), listOf(cond("a", 46.1)), t0).isEmpty())
        assertTrue(RoadConditionsAlong.match(ride, emptyList(), t0).isEmpty())
    }

    @Test
    fun mergeOrdersReportsSurfacesAndBansTogether() {
        val reports = RoadConditionsAlong.match(ride, listOf(cond("a", 46.1), cond("b", 46.3)), t0)
        val surfaces = RoadSurfaces.of(listOf(RoughStretch(5_000.0, 9_000.0, Rough.GRAVEL), RoughStretch(30_000.0, 31_000.0, Rough.DIRT)))
        val bans = TrackBans(listOf(BanStretch(15_000.0, 16_000.0, BanKind.NO_ACCESS, "Via X")), 50_000.0, 55_000.0)
        val items = RoadConditionsAlong.merge(reports, surfaces, bans)
        assertEquals(
            listOf("Unpaved", "Report", "Banned", "Unpaved", "Report"),
            items.map { it::class.simpleName },
        )
        assertEquals(items.map { it.fromM }.sorted(), items.map { it.fromM })
    }

    @Test
    fun reportComesBeforeStretchStartingAtTheSameMetre() {
        val rep = ConditionOnRide(cond("a", 46.1), 5_000.0, 0.0, 0.0)
        val items = RoadConditionsAlong.merge(listOf(rep), RoadSurfaces.of(listOf(RoughStretch(5_000.0, 6_000.0, Rough.DIRT))))
        assertTrue(items[0] is RoadConditionItem.Report)
    }

    @Test
    fun mergeDropsWhatStartsBeyondTheRoute() {
        val s = RoadSurfaces.of(listOf(RoughStretch(100.0, 200.0, Rough.GRAVEL), RoughStretch(9_000.0, 9_500.0, Rough.GRAVEL)))
        assertEquals(1, RoadConditionsAlong.merge(emptyList(), s, null, routeLengthM = 1_000.0).size)
    }

    @Test
    fun mergeOfNothingIsEmpty() {
        assertTrue(RoadConditionsAlong.merge(emptyList()).isEmpty())
    }

    @Test
    fun forRouteMatchesAndMerges() {
        val s = RoadSurfaces.of(listOf(RoughStretch(1_000.0, 2_000.0, Rough.GRAVEL)))
        val items = RoadConditionsAlong.forRoute(ride, listOf(cond("a", 46.25), cond("old", 46.1, category = ConditionCategory.OIL_WET)), t0 + 5 * day, s)
        assertEquals(listOf("Unpaved", "Report"), items.map { it::class.simpleName })
    }
}
