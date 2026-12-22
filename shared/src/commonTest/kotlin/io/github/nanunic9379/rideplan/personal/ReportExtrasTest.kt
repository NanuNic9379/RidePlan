package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The files "Always" saves next to the PDF (#761): which ones, how they are named, what the GPX holds. */
class ReportExtrasTest {
    private val pdf = "RidePlan 2026-12-22 Lake loop.pdf"

    // Straight north from 45.000, a point every 0.001 degrees (about 111 m): 7 km in all.
    private val points = (0..63).map { TrackPoint(45.0 + it * 0.001, 9.0, it * 10) }

    private val home = PrivateZone("home", "Home", 45.0, 9.0, 500)

    private fun trackPoints(gpx: String) = Regex("""<trkpt lat="([-0-9.]+)" lon="([-0-9.]+)"""").findAll(gpx)
        .map { LatLon(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }.toList()

    @Test
    fun nothingExtraByDefault() {
        val none = ReportExtras.build(pdf, "Lake loop", points, emptyList(), gpx = false, zip = false)
        assertTrue(none.isEmpty)
        assertNull(none.gpx)
    }

    @Test
    fun gpxAndZipUseTheNameOfThePdf() {
        val both = ReportExtras.build(pdf, "Lake loop", points, emptyList(), gpx = true, zip = true)
        assertEquals(listOf("RidePlan 2026-12-22 Lake loop.gpx", "RidePlan 2026-12-22 Lake loop.zip"), both.names)
        assertEquals("RidePlan 2026-12-22 Lake loop", ReportExtras.baseName(pdf))
        // One flat folder: no path separators in any name.
        assertTrue(both.names.none { '/' in it || '\\' in it })
    }

    @Test
    fun gpxOnlyAndZipOnly() {
        val gpxOnly = ReportExtras.build(pdf, "Lake loop", points, emptyList(), gpx = true, zip = false)
        assertEquals(listOf("RidePlan 2026-12-22 Lake loop.gpx"), gpxOnly.names)
        // The ZIP holds the GPX, so its text is made even when the loose GPX file is off.
        val zipOnly = ReportExtras.build(pdf, "Lake loop", points, emptyList(), gpx = false, zip = true)
        assertEquals(listOf("RidePlan 2026-12-22 Lake loop.zip"), zipOnly.names)
        assertTrue(zipOnly.gpx!!.contains("<trkpt"))
    }

    @Test
    fun privateZoneIsCutOutOfTheGpx() {
        val out = ReportExtras.build(pdf, "Lake loop", points, listOf(home), gpx = true, zip = false)
        val saved = trackPoints(out.gpx!!)
        assertTrue(saved.isNotEmpty() && saved.size < points.size, "points inside the zone are dropped")
        assertTrue(saved.none { home.contains(it) }, "no saved point is inside the private zone")
        assertTrue(saved.first().lat > 45.004, "the track starts at the edge of the zone")
    }

    @Test
    fun withoutZonesTheFullTrackStays() {
        val out = ReportExtras.build(pdf, "Lake loop", points, emptyList(), gpx = true, zip = false)
        val saved = trackPoints(out.gpx!!)
        // The first and last km are not trimmed: that is only for the manual export.
        assertEquals(points.size, saved.size)
        assertEquals(45.0, saved.first().lat, 1e-9)
        assertEquals(45.063, saved.last().lat, 1e-9)
    }

    @Test
    fun aRideEntirelyInsideAZoneSavesNoGpxAndNoZip() {
        val everywhere = PrivateZone("all", "All", 45.03, 9.0, 5000)
        val out = ReportExtras.build(pdf, "Lake loop", points, listOf(everywhere), gpx = true, zip = true)
        assertTrue(out.isEmpty)
        assertFalse(out.names.any { it.endsWith(".zip") })
    }

    @Test
    fun foldersAndroidRefuses() {
        assertTrue(ReportFolderRules.refused("primary:"), "top of the internal storage")
        assertTrue(ReportFolderRules.refused("1A2B-3C4D:"), "top of an SD card")
        assertTrue(ReportFolderRules.refused("primary:Download"))
        assertTrue(ReportFolderRules.refused("primary:download/"))
        assertTrue(ReportFolderRules.refused("primary:Android/data"))
        assertTrue(ReportFolderRules.refused("primary:Android/obb/app"))
        assertFalse(ReportFolderRules.refused("primary:Documents/RidePlan"))
        assertFalse(ReportFolderRules.refused("primary:Download/RidePlan"))
        assertFalse(ReportFolderRules.refused("primary:Android/media"))
    }

    @Test
    fun writeSizeCheckTrustsAsynchronousProviders() {
        assertTrue(ReportWriteCheck.accepted(1000L, 1000L), "matching size")
        assertTrue(ReportWriteCheck.accepted(null, 1000L), "unknown size is unverified, not failed")
        assertTrue(ReportWriteCheck.accepted(0L, 1000L), "a cloud folder may report 0 until the upload ends")
        assertFalse(ReportWriteCheck.accepted(400L, 1000L), "a size above 0 that differs is a failure")
    }
}
