package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConditionWatchTest {
    private val t0 = 1_700_000_000_000L

    private fun on(id: String, m: Double, category: ConditionCategory = ConditionCategory.POTHOLE, status: ConditionStatus = ConditionStatus.ACTIVE) =
        ConditionOnRide(
            RoadCondition(id, category, ConditionSeverity.HIGH, 46.0, 10.0, null, t0, t0 + RoadCondition.MS_PER_DAY, status = status),
            m = m, offM = 2.0, bearingDeg = 0.0,
        )

    @Test
    fun warnsFromAboutThreeHundredMetres() {
        val watch = ConditionWatch(listOf(on("a", 1000.0)))
        assertNull(watch.update(600.0, 10.0)) // 400 m away
        val ahead = watch.update(710.0, 10.0)!!
        assertEquals("a", ahead.condition.condition.id)
        assertEquals(290.0, ahead.distanceM, 0.01)
    }

    @Test
    fun warnsEarlierAtSpeed() {
        assertEquals(300.0, ConditionWatch.warnDistanceM(null))
        assertEquals(300.0, ConditionWatch.warnDistanceM(10.0))
        assertEquals(30.0 * ConditionWatch.LEAD_SECONDS, ConditionWatch.warnDistanceM(30.0))
        assertEquals(ConditionWatch.MAX_WARN_M, ConditionWatch.warnDistanceM(100.0))
        val watch = ConditionWatch(listOf(on("a", 1000.0)))
        assertNull(watch.update(600.0, 10.0)) // 400 m at 36 km/h: too early
        assertTrue(watch.update(600.0, 30.0) != null) // 400 m at 108 km/h: warn
    }

    @Test
    fun announcesEachConditionOnce() {
        val watch = ConditionWatch(listOf(on("b", 3000.0), on("a", 1000.0)))
        val first = watch.update(800.0, 15.0)!!
        assertEquals("a", first.condition.condition.id)
        assertTrue(first.announce)
        assertFalse(watch.update(900.0, 15.0)!!.announce)
        // Just passed: still shown at 0 m (the GPS lags), then gone.
        assertEquals(0.0, watch.update(1010.0, 15.0)!!.distanceM)
        assertNull(watch.update(1100.0, 15.0))
        val second = watch.update(2700.0, 15.0)!!
        assertEquals("b", second.condition.condition.id)
        assertTrue(second.announce)
    }

    @Test
    fun doesNotAnnounceWhenStartingOnTopOfIt() {
        val watch = ConditionWatch(listOf(on("a", 0.0)))
        assertFalse(watch.update(5.0)!!.announce)
    }

    @Test
    fun aQuickReportStillToCompleteDoesNotWarn() {
        val pending = on("p", 1000.0, ConditionCategory.UNSPECIFIED, ConditionStatus.PENDING)
        val picked = on("q", 1000.0, ConditionCategory.POTHOLE, ConditionStatus.PENDING)
        val watch = ConditionWatch(listOf(pending, picked))
        assertNull(watch.update(900.0, 10.0))
    }

    @Test
    fun nothingAheadWhenThereAreNoConditions() {
        assertNull(ConditionWatch(emptyList()).update(100.0, 10.0))
    }
}
