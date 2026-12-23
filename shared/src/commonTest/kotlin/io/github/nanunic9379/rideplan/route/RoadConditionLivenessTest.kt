package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * "Is this road report still valid?" has one answer, [RoadCondition.isLive]: the sheet
 * ([RoadConditionsAlong.forRoute]), the navigation alerts ([RoadConditionStore.live] then
 * [RoadConditionsAlong.match]), the exports and the import preview must agree on it for every
 * kind of report, including one that is past its expiry but not yet pruned.
 */
class RoadConditionLivenessTest {
    private val day = RoadCondition.MS_PER_DAY
    private val t0 = 1_700_000_000_000L
    private val now = t0 + 10 * day
    private val line = (0..50).map { LatLon(46.0 + it * 0.01, 10.0) }

    private fun report(id: String, status: ConditionStatus, expiresAt: Long, lat: Double) =
        RoadCondition(id, ConditionCategory.POTHOLE, ConditionSeverity.MEDIUM, lat, 10.0, null, t0, expiresAt, status = status, authorId = "me")

    /** One report of every kind, each on the route; only a and b are valid at [now]. */
    private val all = listOf(
        report("a-active", ConditionStatus.ACTIVE, now + day, 46.05),
        report("b-confirmed", ConditionStatus.CONFIRMED, now + 1, 46.10),
        report("c-active-but-past-expiry", ConditionStatus.ACTIVE, now - 1, 46.15),
        report("d-active-expiring-now", ConditionStatus.ACTIVE, now, 46.20),
        report("e-resolved", ConditionStatus.RESOLVED, now + day, 46.25),
        report("f-expired-status", ConditionStatus.EXPIRED, now + day, 46.30),
    )
    private val valid = setOf("a-active", "b-confirmed")

    private fun store(items: List<RoadCondition>): RoadConditionStore {
        var file: String? = null
        val s = RoadConditionStore(read = { file }, write = { file = it }, now = { now })
        s.addAll(items)
        return s
    }

    @Test
    fun theSheetListsOnlyValidReports() {
        val rows = RoadConditionsAlong.forRoute(line, all, now)
        val ids = rows.filterIsInstance<RoadConditionItem.Report>().map { it.onRide.condition.id }.toSet()
        assertEquals(valid, ids)
    }

    @Test
    fun navigationAndTheSheetAgree() {
        val nav = RoadConditionsAlong.match(line, store(all).live(), now).map { it.condition.id }.toSet()
        val sheet = RoadConditionsAlong.forRoute(line, all, now).filterIsInstance<RoadConditionItem.Report>().map { it.onRide.condition.id }.toSet()
        assertEquals(sheet, nav)
        assertEquals(valid, nav)
    }

    @Test
    fun theSharedFilterIsThePredicate() {
        assertEquals(all.filter { it.isLive(now) }, RoadCondition.liveAt(all, now))
        assertEquals(valid, RoadCondition.liveAt(all, now).map { it.id }.toSet())
    }

    @Test
    fun theExportSelectsTheSameValidReports() {
        val exported = RoadConditionExchange.select(all, ExportOptions(), now).map { it.id }.toSet()
        assertEquals(valid, exported)
        assertEquals(all.map { it.id }.toSet(), RoadConditionExchange.select(all, ExportOptions(includeFinished = true), now).map { it.id }.toSet())
    }

    @Test
    fun theImportFileDropsWhatIsNoLongerValid() {
        val file = RoadConditionExchange.export(all, ExportOptions(includeFinished = true), now).text
        val p = ready(RoadConditionExchange.preview(file, emptyList(), now))
        assertEquals(2, p.toAdd.size)
        assertEquals(4, p.expired)
    }

    @Test
    fun aReportPastItsExpiryButNotPrunedMakesRoomLikeAFinishedOne() {
        // Cap of 3: three local reports, two of them past expiry (one by status, one only by the clock).
        val local = listOf(all[0], all[2], all[4])
        val p = ready(RoadConditionExchange.preview(RoadConditionExchange.export(listOf(all[1].copy(id = "x", lat = 47.0)), ExportOptions(), now).text, local, now, maxStored = 3))
        assertEquals(1, p.toAdd.size)
        assertEquals(0, p.overCap)
    }

    @Test
    fun theCapEvictsAReportPastItsExpiryBeforeAValidOne() {
        val s = store(listOf(all[0], all[2]))
        val placed = s.addWithinCap(List(RoadConditionStore.MAX_STORED - 1) { report("n$it", ConditionStatus.ACTIVE, now + day, 47.0) })
        assertEquals(listOf("c-active-but-past-expiry"), placed.evicted.map { it.id })
        assertEquals(true, s.conditions.any { it.id == "a-active" })
    }

    private fun ready(parse: ImportParse): ImportPreview = (parse as ImportParse.Ready).preview
}
