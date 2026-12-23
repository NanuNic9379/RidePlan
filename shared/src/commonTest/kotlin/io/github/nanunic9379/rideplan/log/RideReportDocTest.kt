package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.profile.Sketch
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The content of the ride report PDF (#344): language, charts, legend and palette. */
class RideReportDocTest {
    private val fixes = (0..300).map { s ->
        Fix(LatLon(45.0 + s * 20.0 / 111_195.0, 9.0), 10_000L + s * 1000L, speedMps = 20.0, accuracyM = 5.0)
    }
    private val plain = TrackRecorder.build(fixes, "", 0, 0)!!

    /** 2 s before, 4 s inside and 2 s after at 5 Hz: 41 samples, slowing from 80 to 55 km/h. */
    private fun curve(brakeAt: Double? = -1.0, brake: Double = 3.2): CurveStat {
        val kmh = (0..40).map { i -> if (i <= 25) 80 - i else 55 + (i - 25) }
        val lean = (0..40).map { i -> if (i in 10..30) 38 - kotlin.math.abs(i - 20) else 2 }
        return CurveStat(
            t = 60, durS = 4.0, lat = 45.001, lon = 9.0, right = true, maxLean = 38, meanLean = 25,
            physicsLean = 36, entryKmh = 70, apexKmh = 55, exitKmh = 60, brake = brake, brakeAt = brakeAt,
            trailBraking = true, reopenS = 1.2, corrections = 1,
            leanSeries = TrackCodec.encodeInts(lean), kmhSeries = TrackCodec.encodeInts(kmh),
            marks = ChartMarks(entry = 10, apex = 25, exit = 30, brake = 5),
        )
    }

    private fun track(vararg curves: CurveStat) =
        plain.copy(storedLean = LeanSummary(LeanStatus.OK, storedCurves = curves.toList(), storedBucketsS = listOf(100, 50, 10, 5, 0)))

    /**
     * Words standing for a non-English string set: every word is a «tag», every template keeps its
     * arguments inside the tag. Whatever is left once the tags are taken out was put there by the
     * code, not by the string resources.
     */
    private val tagged = ReportWords(
        title = "«title»", summary = "«summary»", distance = "«distance»", moving = "«moving»", total = "«total»",
        average = "«average»", top = "«top»", curves = "«curves»", left = "«left»", right = "«right»",
        sideValue = { a, b, c -> "«side $a $b $c»" }, sideNone = "–", distribution = "«distribution»",
        disclaimer = "«disclaimer»", origins = "«origins»", track = "«track»", start = "«start»", end = "«end»",
        planned = "«planned»", noLean = "«noLean»", curvesTitle = "«curvesTitle»", noCurves = "«noCurves»",
        curve = { "«curve $it»" }, after = { "«after $it»" }, estimated = "«estimated»", measured = "«measured»",
        calculated = "«calculated»", maxLean = "«maxLean»", meanLean = "«meanLean»", corrections = "«corrections»",
        duration = "«duration»", entry = "«entry»", slowest = "«slowest»", exit = "«exit»", brake = "«brake»",
        brakeValue = { v, w -> "«brakeValue $v $w»" }, brakeBefore = { "«before $it»" }, brakeInside = { "«inside $it»" },
        brakeNone = { "«brakeNone $it»" }, trail = "«trail»", yes = "«yes»", no = "«no»", seconds = { "«s $it»" },
        hours = { h, m -> "«h $h $m»" }, minutes = { "«min $it»" }, chartLean = "«chartLean»", chartSpeed = "«chartSpeed»",
        chartDecel = "«chartDecel»", decel = { "«decel $it»" }, legendTitle = "«legendTitle»", legendLean = "«legendLean»",
        legendSpeed = { "«legendSpeed $it»" }, legendDecel = "«legendDecel»", legendTime = "«legendTime»",
        legendEstimates = "«legendEstimates»", legendMissing = "«legendMissing»", page = { n, of -> "«page $n $of»" },
        footer = "«footer»", curveCoordinatesTitle = "«coordinatesTitle»", curveCoordinatesNone = "«coordinatesNone»",
    )

    private fun doc(units: Units = Units.KM, vararg curves: CurveStat = arrayOf(curve())) =
        RideReport.build(track(*curves), "«ride»", "«date»", emptyList(), units, comma = true, w = tagged, zones = emptyList())

    @Test
    fun noWordOfTheReportIsHardCoded() {
        for (units in Units.entries) {
            val texts = doc(units, curve(), curve(brakeAt = null), curve(brake = 0.1)).texts()
            assertTrue(texts.size > 40)
            for (t in texts) {
                val left = t.replace(Regex("«[^»]*»"), "")
                    .replace(Regex("""km/h|mph|m/s²|\b(km|mi)\b"""), "")
                assertTrue(left.none { it.isLetter() }, "hard-coded words in \"$t\": \"$left\"")
            }
        }
    }

    @Test
    fun numbersFollowTheLanguage() {
        val facts = doc().curves.single().groups.flatMap { it.facts }.map { it.value }
        // Comma as decimal separator: 3,2 m/s² 1,0 s before; 4,0 s long.
        assertTrue("«brakeValue 3,2 «before 1,0»»" in facts, "$facts")
        assertTrue("«s 4,0»" in facts, "$facts")
    }

    @Test
    fun eachCurveHasADecelerationChartFromTheGpsSpeed() {
        val d = doc()
        val c = d.curves.single()
        assertEquals("«chartDecel»", d.chartDecel)
        assertEquals(c.lean.size, c.decel.size)
        assertEquals(c.speed.size, c.decel.size)
        assertEquals(CurveSheet.deceleration((0..40).map { i -> if (i <= 25) 80 - i else 55 + (i - 25) }), c.decel)
        // The ends of the trace are missing, not 0: the ±1 s window runs past the chart.
        assertNull(c.decel.first())
        assertNull(c.decel.last())
        // Slowing down 1 km/h every 0.2 s is about 1.4 m/s², positive.
        assertEquals(1.4, c.decel[15]!!, 0.05)
        assertEquals(2, RideReport.decelAxis(c.decel))
        assertEquals(5, c.marks?.brake)
    }

    @Test
    fun noClearSlowingDownHasNoMarkerAndAMissingMomentIsNotZero() {
        val d = doc(Units.KM, curve(brake = 0.1), curve(brakeAt = null))
        assertNull(d.curves[0].marks?.brake)
        assertNotNull(d.curves[0].marks)
        val brake = d.curves[1].groups.flatMap { it.facts }.first { it.label == "«brake»" }.value
        assertEquals("«decel 3,2»", brake)
    }

    @Test
    fun theLegendExplainsEveryChartInTheAppLanguage() {
        val d = doc(Units.MILES)
        assertEquals("«legendTitle»", d.legendTitle)
        assertEquals(listOf(ChartLine.LEAN, ChartLine.SPEED, ChartLine.DECEL), d.legend.mapNotNull { it.line })
        assertTrue(d.legend.any { it.text == "«legendSpeed mph»" })
        assertTrue(d.legend.any { it.text == "«legendMissing»" })
        assertEquals("«chartSpeed» (mph)", d.chartSpeed)
        // The chart note of the app is replaced by the legend, not printed twice.
        assertEquals(listOf("«disclaimer»", "«origins»"), d.notes)
    }

    @Test
    fun chartLinesReadOnPaperAndInGrey() {
        for (line in ChartLine.entries) {
            assertTrue(ChartPalette.contrast(ChartPalette.argb(line)) >= 4.5, "$line contrast")
        }
        // Each line its own dash pattern, so print in grey still tells them apart.
        assertEquals(ChartLine.entries.size, ChartLine.entries.map { ChartPalette.dash(it) }.toSet().size)
        assertEquals(21.0, ChartPalette.contrast(0xFF000000), 0.01)
    }

    @Test
    fun twoCurvesShareAPageAndCoordinatesHaveNoPageOfTheirOwn() {
        val d = doc(Units.KM, curve(), curve(), curve(), curve(), curve())
        // Summary, road, three pages of two curves (the last holds one); optional guide.
        assertEquals(5, RideReport.pageCount(d))
        assertEquals(6, RideReport.pageCount(d, legendPage = true))
        assertEquals(3, RideReport.pageCount(doc(Units.KM, curve(), curve())))
    }

    @Test
    fun aLongRideStaysShort() {
        val d = doc(Units.KM, *Array(150) { curve() })
        assertTrue(RideReport.pageCount(d, legendPage = true) <= 80)
    }

    @Test
    fun overlappingMarkerLabelsAreSkippedStrongestLeanFirst() {
        val at = listOf(Sketch.Pt(10f, 10f), Sketch.Pt(12f, 10f), Sketch.Pt(100f, 10f), Sketch.Pt(11f, 11f))
        // Curve 2 leans more than 1 and 4: it wins its cluster; 3 is far away.
        assertEquals(listOf(1, 2), RideReport.visibleMarkers(at, listOf(1, 3, 0, 1), 5f))
        // Same lean: the lower number wins.
        assertEquals(listOf(0, 2), RideReport.visibleMarkers(at, listOf(1, 1, 0, 1), 5f))
        assertEquals(listOf(0, 1, 2, 3), RideReport.visibleMarkers(at, listOf(0, 0, 0, 0), 0.1f))
    }

    @Test
    fun archiveRecordRoundTripsAndTakesTheSummaryFigures() {
        val d = doc()
        val saved = io.github.nanunic9379.rideplan.personal.SavedRideReport.of(d, "a, \"b\"\nc.pdf", 5L, 99L, "label")
        assertEquals(d.summary[0].value, saved.distance)
        assertEquals(d.summary[3].value, saved.average)
        assertEquals(d.summary[4].value, saved.maximum)
        assertEquals(d.curves.size, saved.curves)
        assertEquals(saved, io.github.nanunic9379.rideplan.personal.SavedRideReport.decode(saved.encode()))
        assertNull(io.github.nanunic9379.rideplan.personal.SavedRideReport.decode("not json"))
    }

    private val home = io.github.nanunic9379.rideplan.ride.PrivateZone("h", "home", 45.0, 9.0, 500)

    /** Every second kept (the recorder simplifies a straight road to two points), so curves have points of their own. */
    private fun dense(vararg curves: CurveStat) =
        track(*curves).copy(points = TrackCodec.encodePoints(fixes.mapIndexed { s, f -> TrackPoint(f.point.lat, f.point.lon, s, 72) }))

    private fun zoned(vararg curves: CurveStat) =
        RideReport.build(dense(*curves), "«ride»", "«date»", listOf(LatLon(45.0, 9.0), LatLon(45.05, 9.0)), Units.KM, comma = true, w = tagged, zones = listOf(home))

    @Test
    fun reportHoldsNothingInsideAPrivateZone() {
        val d = zoned()
        assertTrue(d.real.isNotEmpty() && d.real.size < fixes.size)
        assertTrue(d.real.none { home.contains(it) })
        assertTrue(d.planned.none { home.contains(it) } && d.planned.size == 1)
        assertTrue(d.startHidden)
        assertTrue(!d.endHidden)
    }

    @Test
    fun aCurveInAZoneIsLeftOutWithItsMarkerAndCoordinates() {
        // The recorded track is two points here, both outside the zone: only the curve's own place is inside.
        val zone = io.github.nanunic9379.rideplan.ride.PrivateZone("m", "mid", 45.02, 9.0, 500)
        val inside = curve().copy(t = 10, lat = 45.02)
        val outside = curve().copy(lat = 45.05)
        val d = RideReport.build(track(inside, outside), "«ride»", "«date»", emptyList(), Units.KM, comma = true, w = tagged, zones = listOf(zone))
        assertEquals(1, d.curves.size)
        assertEquals(1, d.markers.size)
        assertTrue(d.markers.none { zone.contains(it.second) })
        assertTrue(d.curves.single().coordinates.none { zone.contains(it) })
    }

    @Test
    fun reportWithoutZonesKeepsEverything() {
        val d = RideReport.build(dense(curve()), "«ride»", "«date»", emptyList(), Units.KM, comma = true, w = tagged, zones = emptyList())
        assertEquals(fixes.size, d.real.size)
        assertTrue(!d.startHidden && !d.endHidden)
    }

    @Test
    fun leanFollowsTheKeptPoints() {
        val d = zoned(curve())
        d.leanAt?.let { assertEquals(d.real.size, it.size) }
    }
}
