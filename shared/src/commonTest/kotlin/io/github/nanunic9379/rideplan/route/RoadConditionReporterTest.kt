package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoadConditionReporterTest {
    private val t0 = 1_700_000_000_000L
    private var clock = t0
    private var file: String? = null
    private var counter = 0

    private fun reporter(author: String? = "me") = RoadConditionReporter(
        RoadConditionStore(read = { file }, write = { file = it }, now = { clock }),
        authorId = { author }, now = { clock }, newId = { "id${counter++}" },
    )

    private val here = LatLon(46.0, 10.0)

    @Test
    fun oneTapSavesAPendingReportWithPositionAndHeading() {
        val r = reporter()
        val c = r.report(here, 370.0)
        assertEquals(ConditionStatus.PENDING, c.status)
        assertEquals(ConditionCategory.UNSPECIFIED, c.category)
        assertEquals(46.0, c.lat)
        assertEquals(10.0, c.lon)
        assertEquals(10.0, c.headingDeg)
        assertEquals("me", c.authorId)
        assertEquals(listOf(c), r.pending())
        // It is on the phone: a new reporter on the same file sees it.
        assertEquals(listOf(c), reporter().conditions)
    }

    @Test
    fun aSecondTapRightAfterIsTheSameReport() {
        val r = reporter()
        val a = r.report(here, 90.0)
        clock += 1_000
        assertEquals(a.id, r.report(here, 90.0).id)
        clock += RoadConditionReporter.DOUBLE_TAP_MS
        assertNotEquals(a.id, r.report(here, 90.0).id)
        assertEquals(2, r.pending().size)
    }

    @Test
    fun undoTakesBackAPendingReportOnly() {
        val r = reporter()
        val a = r.report(here, null)
        assertTrue(r.undo(a.id))
        assertTrue(r.conditions.isEmpty())
        assertFalse(r.undo(a.id))
        clock += 10_000
        val b = r.report(here, null)
        r.complete(b.id, ConditionCategory.POTHOLE, ConditionSeverity.HIGH, null)
        assertFalse(r.undo(b.id))
        assertEquals(1, r.conditions.size)
    }

    @Test
    fun theQuickCategoryKeepsItPendingUntilCompleted() {
        val r = reporter()
        val a = r.report(here, 0.0)
        assertTrue(r.pick(a.id, ConditionCategory.OIL_WET))
        val picked = r.conditions.single()
        assertEquals(ConditionCategory.OIL_WET, picked.category)
        assertEquals(ConditionStatus.PENDING, picked.status)
        assertEquals(1, r.pending().size)
        assertFalse(r.pick(a.id, ConditionCategory.OIL_WET))
    }

    @Test
    fun completingMakesItActiveWithTheDetailsAndItsOwnExpiry() {
        val r = reporter()
        val a = r.report(here, 0.0)
        clock += 60_000
        assertTrue(r.complete(a.id, ConditionCategory.OIL_WET, ConditionSeverity.HIGH, "  slippery  "))
        val done = r.conditions.single()
        assertEquals(ConditionStatus.ACTIVE, done.status)
        assertEquals(ConditionSeverity.HIGH, done.severity)
        assertEquals("slippery", done.note)
        assertEquals(t0 + 3 * RoadCondition.MS_PER_DAY, done.expiresAt)
        assertTrue(r.pending().isEmpty())
        // The category must be chosen.
        val b = r.report(here, 0.0)
        assertFalse(r.complete(b.id, ConditionCategory.UNSPECIFIED, ConditionSeverity.LOW, null))
    }

    @Test
    fun discardRemovesAPendingReport() {
        val r = reporter()
        val a = r.report(here, null)
        assertTrue(r.discard(a.id))
        assertNull(r.conditions.firstOrNull())
    }

    @Test
    fun aPendingReportExpiresAfterItsWeek() {
        val r = reporter()
        r.report(here, null)
        clock += 8 * RoadCondition.MS_PER_DAY
        assertTrue(r.pending().isEmpty())
    }

    @Test
    fun backupExportsAndImportsOnlyWhatIsMissing() {
        val a = reporter()
        val mine = a.report(here, 0.0)
        a.complete(mine.id, ConditionCategory.POTHOLE, ConditionSeverity.LOW, null)
        val exported = a.backup.export()
        assertEquals(1, exported.size)
        val other = RoadConditionReporter(
            RoadConditionStore(read = { null }, write = {}, now = { clock }),
            { "x" }, { clock }, { "z" },
        )
        other.backup.import(exported + exported)
        assertEquals(1, other.conditions.size)
        val edited = exported[0].copy(severity = ConditionSeverity.HIGH)
        other.backup.import(listOf(edited))
        assertEquals(ConditionSeverity.LOW, other.conditions.single().severity)
        other.backup.clear()
        assertTrue(other.conditions.isEmpty())
    }
}
