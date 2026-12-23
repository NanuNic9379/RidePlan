package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.ConditionCategory
import io.github.nanunic9379.rideplan.route.RoadConditionReporter
import io.github.nanunic9379.rideplan.route.RoadConditionStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportCaptureTest {
    private var clock = 1_700_000_000_000L
    private var file: String? = null
    private var counter = 0
    private val reporter = RoadConditionReporter(
        RoadConditionStore(read = { file }, write = { file = it }, now = { clock }),
        authorId = { "me" }, now = { clock }, newId = { "id${counter++}" },
    )
    private val here = LatLon(46.0, 10.0)

    @Test
    fun aPickerThatClosesByItselfSavesNothing() {
        val capture = ReportCapture(reporter)
        capture.tap(here, 0.0)
        val id = capture.picking!!
        capture.pickerTimedOut(id)
        assertTrue(capture.idle)
        assertTrue(reporter.pending().isEmpty())
    }

    @Test
    fun aPickedCategoryKeepsTheReportAndOffersUndo() {
        val capture = ReportCapture(reporter)
        capture.tap(here, 0.0)
        val id = capture.picking!!
        capture.pick(ConditionCategory.POTHOLE)
        assertNull(capture.picking)
        assertEquals(id, capture.toast)
        assertEquals(ConditionCategory.POTHOLE, reporter.pending().single().category)
        // The old picker timer firing late changes nothing.
        capture.pickerTimedOut(id)
        assertEquals(1, reporter.pending().size)
    }
}
