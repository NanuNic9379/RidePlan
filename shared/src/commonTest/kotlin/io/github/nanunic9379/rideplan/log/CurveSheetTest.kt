package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The pure part of the curve sheet (#296 C1-C3). */
class CurveSheetTest {
    private fun curve(
        durS: Double = 4.0,
        kmh: List<Int> = List(31) { 50 },
        brakeAt: Double? = null,
        marks: ChartMarks? = null,
        gpsGapS: Double? = null,
        lean: Int = 30,
    ) = CurveStat(
        t = 10, durS = durS, lat = 45.0, lon = 9.0, right = lean > 0, maxLean = lean, meanLean = lean / 2,
        physicsLean = lean, entryKmh = kmh.first(), apexKmh = kmh.min(), exitKmh = kmh.last(), brake = 1.0,
        brakeAt = brakeAt, trailBraking = false, reopenS = null, corrections = 0,
        leanSeries = TrackCodec.encodeInts(List(kmh.size) { lean }), kmhSeries = TrackCodec.encodeInts(kmh),
        marks = marks, gpsGapS = gpsGapS,
    )

    @Test
    fun savedMarksAreUsedWhenTheyFitTheChart() {
        val m = ChartMarks(entry = 3, apex = 8, exit = 12, brake = 1)
        assertEquals(m, CurveSheet.marks(curve(marks = m), List(20) { 50 }))
        // A chart shorter than the markers: none rather than wrong ones.
        assertNull(CurveSheet.marks(curve(marks = m), List(10) { 50 }))
    }

    @Test
    fun olderCurvesGetMarksWhenTheChartHasItsFullMargins() {
        // 2 s before + 4 s + 2 s after at 5 Hz = 41 samples; slowest at sample 18.
        val kmh = List(41) { i -> if (i == 18) 38 else 50 - minOf(i, 10) / 2 }
        val m = CurveSheet.marks(curve(durS = 4.0, kmh = kmh, brakeAt = -1.0), kmh)
        assertEquals(ChartMarks(entry = 10, apex = 18, exit = 30, brake = 5), m)
        // Not the length a full chart would have (cut at the end of the recording): no markers.
        assertNull(CurveSheet.marks(curve(durS = 4.0, kmh = kmh.take(35)), kmh.take(35)))
        // A strongest slowing down before the chart starts has no marker.
        assertNull(CurveSheet.marks(curve(durS = 4.0, kmh = kmh, brakeAt = -3.0), kmh)!!.brake)
    }

    @Test
    fun decelerationBreaksWhereItCannotBeComputed() {
        // Steady at 72 km/h, then down to 36 km/h over 2 s (5 m/s²), then steady.
        val kmh: List<Int?> = List(15) { 72 } + List(10) { 72 - (it + 1) * 36 / 10 } + List(10) { 36 }
        val d = CurveSheet.deceleration(kmh)
        assertEquals(kmh.size, d.size)
        assertTrue(d.take(CurveSheet.DECEL_HALF).all { it == null }, "start: $d")
        assertTrue(d.takeLast(CurveSheet.DECEL_HALF).all { it == null }, "end: $d")
        assertEquals(0.0, d[CurveSheet.DECEL_HALF])
        assertEquals(5.0, d.filterNotNull().max())
        // A missing speed leaves gaps, never a 0.
        val holed = kmh.toMutableList().also { it[20] = null }
        val dh = CurveSheet.deceleration(holed)
        assertNull(dh[15])
        assertNull(dh[25])
        assertEquals(listOf(5..14, 16..24, 26..29), CurveSheet.runs(dh))
    }

    @Test
    fun runsAreTheStretchesWithoutGaps() {
        assertEquals(emptyList(), CurveSheet.runs(listOf(null, null)))
        assertEquals(listOf(0..2), CurveSheet.runs(listOf(1, 2, 3)))
        assertEquals(listOf(1..1, 3..4), CurveSheet.runs(listOf(null, 1, null, 2, 3)))
        assertEquals(-2.0, CurveSheet.secondsFromEntry(0, 10))
        assertEquals(1.4, CurveSheet.secondsFromEntry(17, 10))
    }

    @Test
    fun qualitySpeaksOfTheRecordingOfTheCurve() {
        assertNull(CurveSheet.quality(curve(), null, 600, null), "nothing saved about it")
        assertEquals(CurveQuality(QualityLevel.GOOD, emptyList()), CurveSheet.quality(curve(gpsGapS = 1.0), null, 600, null))
        assertEquals(CurveQuality(QualityLevel.FAIR, listOf(CurveNote.GPS_GAP)), CurveSheet.quality(curve(gpsGapS = 2.5), null, 600, null))
        assertEquals(CurveQuality(QualityLevel.LIMITED, listOf(CurveNote.GPS_GAP)), CurveSheet.quality(curve(gpsGapS = 6.0), null, 600, null))
        assertEquals(CurveQuality(QualityLevel.FAIR, listOf(CurveNote.SHORT)), CurveSheet.quality(curve(durS = 2.4, gpsGapS = 1.0), null, 600, null))
        // The outing's own levels count too.
        val coarse = RecordingQuality(accM = 20)
        assertEquals(CurveQuality(QualityLevel.LIMITED, listOf(CurveNote.GPS)), CurveSheet.quality(curve(gpsGapS = 1.0), coarse, 600, null))
        val loose = RecordingQuality(accM = 4, sensorPct = 90, sensorHz = 20)
        assertEquals(CurveQuality(QualityLevel.FAIR, listOf(CurveNote.SENSORS)), CurveSheet.quality(curve(), loose, 600, LeanStatus.OK))
    }

    @Test
    fun aSideNeedsFiveCurvesToBeCompared() {
        val four = List(4) { curve(lean = -(20 + it)) }
        val left = CurveSheet.side(four)
        assertEquals(SideStats(4, 23, 22), left)
        assertFalse(left.enough)
        assertTrue(CurveSheet.side(four + curve(lean = -40)).enough)
        assertEquals(SideStats(0, null, null), CurveSheet.side(emptyList()))
        assertEquals(0.82, CurveSheet.inG(8.0))
    }

    @Test
    fun gpsGapIsTheLongestWaitAroundTheCurve() {
        fun fix(s: Double) = Fix(LatLon(45.0, 9.0), (s * 1000).toLong())
        val fixes = listOf(0.0, 1.0, 2.0, 6.0, 7.0, 8.0, 20.0).map(::fix)
        assertEquals(4.0, LeanAnalysis.gpsGap(fixes, 1_500, 7_500))
        assertEquals(1.0, LeanAnalysis.gpsGap(fixes, 6_200, 7_800))
        // The wait that runs across the end of the window counts.
        assertEquals(12.0, LeanAnalysis.gpsGap(fixes, 7_500, 9_000))
    }

    @Test
    fun curvesSavedBeforeTheSheetStillRead() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"t":12,"durS":5.2,"lat":45.0,"lon":9.0,"right":true,"maxLean":31,"meanLean":20,"physicsLean":30,""" +
            """"entryKmh":70,"apexKmh":50,"exitKmh":65,"brake":3.0,"brakeAt":-1.0,"trailBraking":false,"reopenS":1.5,""" +
            """"corrections":0,"leanSeries":"","kmhSeries":""}"""
        val c = json.decodeFromString(CurveStat.serializer(), old)
        assertNull(c.lateral)
        assertNull(c.marks)
        assertNull(c.gpsGapS)
        assertNull(CurveSheet.quality(c, null, 600, null))
        val summary = json.decodeFromString(LeanSummary.serializer(), """{"status":"OK","curves":[$old],"bucketsS":[1,2,0,0,0]}""")
        assertEquals(c, summary.curves.single())
        // A new curve survives the round trip.
        val now = c.copy(lateral = 6.4, marks = ChartMarks(10, 14, 36, 4), gpsGapS = 1.0)
        assertEquals(now, json.decodeFromString(CurveStat.serializer(), json.encodeToString(CurveStat.serializer(), now)))
    }
}
