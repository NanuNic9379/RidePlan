package io.github.nanunic9379.rideplan.log

import kotlin.math.abs
import kotlin.math.roundToInt

/** Where a figure of the curve sheet comes from (#296 C1). */
enum class Origin {
    /** Read from a sensor as it is: the GPS speed, a time. */
    MEASURED,
    /** Worked out from measured values with a formula: deceleration, sideways acceleration. */
    CALCULATED,
    /** Inferred by the lean filter from the motion sensors: lean, the curve's edges, lean changes. */
    ESTIMATED,
}

/** Something in the recording of a curve that makes its figures less precise (#296 C1). */
enum class CurveNote {
    /** A long wait between two GPS positions around the curve: its speeds are filled in across it. */
    GPS_GAP,
    /** A curve of a few seconds: its speeds come from a few GPS positions only. */
    SHORT,
    /** The GPS of the whole outing was Fair or Limited. */
    GPS,
    /** The motion sensors of the whole outing were Fair or Limited. */
    SENSORS,
}

/** How well a curve was recorded: the worst of its [notes]. About the recording, never the riding. */
data class CurveQuality(val level: QualityLevel, val notes: List<CurveNote>)

/** One side of the left / right comparison (#296 C3). */
data class SideStats(val count: Int, val maxLean: Int?, val meanLean: Int?) {
    /** Enough curves on this side for a comparison to mean something. */
    val enough: Boolean get() = count >= CurveSheet.MIN_SIDE_CURVES
}

/**
 * The pure part of the curve sheet (#296 C1-C3): chart markers, the deceleration trace, the
 * recording quality of one curve and the left / right comparison. No Compose, so it is tested
 * in commonTest and the ride report (#344) can use it too.
 */
object CurveSheet {
    /** Fewer curves than this on a side: "not enough curves to compare". */
    const val MIN_SIDE_CURVES = 5

    /**
     * A deceleration under this, m/s², is not shown as a slowing down: the trace from whole km/h
     * at 5 Hz over 2 s moves by about 0.14 m/s² per km/h, and on the steady stretches of the
     * simulated ride it stays well below (see LeanAnalysisTest).
     */
    const val MIN_BRAKE = 0.5

    /** The deceleration trace is the speed change over ±1 s (5 samples each side at 5 Hz). */
    const val DECEL_HALF = LeanAnalysis.CHART_HZ

    /** A wait of this many seconds between GPS positions around a curve makes it Fair (1 s is normal). */
    const val GAP_FAIR_S = 2.5

    /** A curve shorter than this, seconds, has its speeds from 3 GPS positions or fewer: Fair. */
    const val SHORT_S = 3.0

    /**
     * The chart markers of [c], whose chart has [size] samples. Curves saved before the markers
     * existed get them when the length of the chart shows it started 2 s before the entry; then
     * the slowest point is the lowest km/h of [kmh] inside the curve. Null when they cannot be
     * placed: the chart shows no markers rather than wrong ones.
     */
    fun marks(c: CurveStat, kmh: List<Int>, size: Int = kmh.size): ChartMarks? {
        c.marks?.let { m -> return m.takeIf { it.entry < size && it.apex < size && it.exit < size } }
        val lead = LeanAnalysis.CHART_HZ * LeanAnalysis.CHART_MARGIN_S
        val inside = (c.durS * LeanAnalysis.CHART_HZ).roundToInt()
        val expected = lead + inside + lead + 1
        if (abs(size - expected) > 1 || kmh.size < size) return null
        val exit = minOf(size - 1, lead + inside)
        var apex = lead
        for (k in lead..exit) if (kmh[k] < kmh[apex]) apex = k
        val brake = c.brakeAt?.let { lead + (it * LeanAnalysis.CHART_HZ).roundToInt() }?.takeIf { it in 0 until size }
        return ChartMarks(lead, apex, exit, brake)
    }

    /**
     * Deceleration from the GPS speed of the chart, m/s², positive when slowing down: the change of
     * [kmh] over ±1 s. Null where the window runs past the chart, so the line stops there instead of
     * dropping to 0.
     */
    fun deceleration(kmh: List<Int?>): List<Double?> = kmh.indices.map { i ->
        val a = kmh.getOrNull(i - DECEL_HALF)
        val b = kmh.getOrNull(i + DECEL_HALF)
        if (i - DECEL_HALF < 0 || a == null || b == null) null
        else ((a - b) / 3.6 / (2.0 * DECEL_HALF / LeanAnalysis.CHART_HZ) * 10).roundToInt() / 10.0
    }

    /** The stretches of [values] with no missing value: each is drawn as one line, the gaps are left empty. */
    fun runs(values: List<Any?>): List<IntRange> {
        val out = ArrayList<IntRange>()
        var from = -1
        for (i in values.indices) {
            if (values[i] != null) { if (from < 0) from = i }
            else if (from >= 0) { out += from until i; from = -1 }
        }
        if (from >= 0) out += from until values.size
        return out
    }

    /** Seconds from the entry of chart sample [i], given the entry's index. */
    fun secondsFromEntry(i: Int, entry: Int): Double = (i - entry).toDouble() / LeanAnalysis.CHART_HZ

    /**
     * How well [c] was recorded, from its own GPS wait and length and from the [quality] of the
     * whole outing ([totalS] seconds, lean [status]). Null when nothing about it was saved (outings
     * recorded before #296 A4).
     */
    fun quality(c: CurveStat, quality: RecordingQuality?, totalS: Int, status: LeanStatus?): CurveQuality? {
        val gap = c.gpsGapS
        if (gap == null && quality == null) return null
        var level = QualityLevel.GOOD
        val notes = ArrayList<CurveNote>()
        fun add(l: QualityLevel, note: CurveNote) {
            if (l.ordinal > level.ordinal) level = l
            notes += note
        }
        if (gap != null) {
            if (gap > RecordingQuality.GAP_S) add(QualityLevel.LIMITED, CurveNote.GPS_GAP)
            else if (gap >= GAP_FAIR_S) add(QualityLevel.FAIR, CurveNote.GPS_GAP)
        }
        if (c.durS < SHORT_S) add(QualityLevel.FAIR, CurveNote.SHORT)
        quality?.gpsLevel(totalS)?.takeIf { it != QualityLevel.GOOD }?.let { add(it, CurveNote.GPS) }
        quality?.sensorLevel(status)?.takeIf { it != QualityLevel.GOOD }?.let { add(it, CurveNote.SENSORS) }
        return CurveQuality(level, notes)
    }

    /** One side of the comparison: how many curves, the most and the average lean. */
    fun side(curves: List<CurveStat>): SideStats = SideStats(
        count = curves.size,
        maxLean = curves.maxOfOrNull { it.absLean },
        meanLean = if (curves.isEmpty()) null else (curves.sumOf { it.absLean }.toDouble() / curves.size).roundToInt(),
    )

    /** An acceleration of [mps2] m/s² in g (9.81 m/s² = 1 g), to two decimals. */
    fun inG(mps2: Double): Double = (mps2 / LeanAnalysis.G * 100).roundToInt() / 100.0
}
