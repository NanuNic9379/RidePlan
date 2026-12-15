package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Motion samples in the phone's own axes (#296): mean rotation rate (rad/s, gyroscope) and
 * specific force (m/s², accelerometer) over a short window, on the same monotonic clock as the
 * GPS fixes, in flat arrays. While navigating they go to the temporary recording file
 * ([RideRecording]) and are read back from it at the end; they are kept in memory during the ride
 * (at most [MAX_SAMPLES], 6 hours) only where there is no such file.
 */
/** Where the platform puts the motion samples, 20 per second, on the main thread. */
fun interface MotionSink {
    fun add(timeMs: Long, gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float)
}

class MotionSamples(private val capacity: Int = MAX_SAMPLES, initial: Int = 1024) : MotionSink {
    private var time = LongArray(initial.coerceAtLeast(16))
    private var values = FloatArray(initial.coerceAtLeast(16) * 6)
    var size = 0
        private set
    /** True once a sample was dropped because the buffer was full: the lean covers only the start. */
    var truncated = false
        private set

    override fun add(timeMs: Long, gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float) {
        if (size >= capacity) { truncated = true; return }
        if (size > 0 && timeMs <= time[size - 1]) return
        if (size == time.size) {
            time = time.copyOf(size * 2)
            values = values.copyOf(size * 12)
        }
        time[size] = timeMs
        val o = size * 6
        values[o] = gx; values[o + 1] = gy; values[o + 2] = gz
        values[o + 3] = ax; values[o + 4] = ay; values[o + 5] = az
        size++
    }

    fun timeMs(i: Int): Long = time[i]
    fun gyro(i: Int, axis: Int): Double = values[i * 6 + axis].toDouble()
    fun accel(i: Int, axis: Int): Double = values[i * 6 + 3 + axis].toDouble()

    fun clear() { size = 0; truncated = false }

    /** A copy of the samples from [from] up to [to] (exclusive). */
    fun slice(from: Int, to: Int): MotionSamples {
        val out = MotionSamples(capacity, (to - from).coerceAtLeast(16))
        for (i in from until to) out.add(time[i], values[i * 6], values[i * 6 + 1], values[i * 6 + 2], values[i * 6 + 3], values[i * 6 + 4], values[i * 6 + 5])
        return out
    }

    /** The recording these samples come from stopped early (a full or failing disk). */
    fun markTruncated() { truncated = true }

    companion object {
        /** Six hours at 20 Hz: only for the in-memory fallback, without a recording file. */
        const val MAX_SAMPLES = 20 * 3600 * 6
        const val RATE_HZ = 20
        /**
         * The sensor period asked of the phone, microseconds: five readings per sample. The system
         * default of "game" speed is about 50 Hz on most phones, which a 50 ms window turns into
         * 17 samples a second (#399); this keeps the samples at [RATE_HZ] on any phone that can.
         * The analysis does not depend on it: it counts time, not samples.
         */
        const val SENSOR_PERIOD_US = 1_000_000 / (RATE_HZ * 5)
    }
}

/** Why there are no lean figures, or that there are. */
@Serializable
enum class LeanStatus {
    OK, NOT_MOUNTED, TOO_SHORT,
    /** The phone has no gyroscope or accelerometer. */
    NO_SENSORS,
    /** The setting was on but the sensors sent nothing, e.g. paused by the system with the screen off. */
    NO_DATA,
}

/**
 * Curves and lean of one outing (#296), computed on the phone after the ride. Lean angles are
 * degrees, positive to the right. They are estimates: see [LeanAnalysis].
 *
 * What is stored stays as the analysis wrote it; what is read ([curves], [bucketsS],
 * [leanPoints]) has been through [LeanPlausibility], so outings saved before #455 show no lean
 * that speed and turn rate do not allow, and no curve on the wrong side. Read from an
 * [OutingTrack], the summary knows the outing's saved [track], and what speed and turn rate allow
 * is taken from its GPS course rather than from the stored [CurveStat.physicsLean].
 */
@Serializable
data class LeanSummary(
    val status: LeanStatus,
    /** The curves as stored; read [curves]. */
    @SerialName("curves") val storedCurves: List<CurveStat> = emptyList(),
    /** Seconds riding in each band of [LeanScale] as stored; read [bucketsS]. */
    @SerialName("bucketsS") val storedBucketsS: List<Int> = emptyList(),
    /**
     * The lean at each track point, for the coloured line. A point with no lean value is written as
     * 0 here (so older app versions still read the field) and listed in [leanGaps].
     */
    val leanAt: String = "",
    /** Indices of the track points with no lean value (outside the sensor data): absent, not 0°. */
    val leanGaps: String = "",
    /**
     * Seconds from the start of the track where the lean data ends, when the sensor recording was
     * cut short (it keeps at most [MotionSamples.MAX_SAMPLES]); null when it covers the whole outing.
     */
    val leanUntilS: Int? = null,
    /**
     * Set when the phone was steady only for part of the ride: the figures cover just those
     * stretches, [steadyKm] of the [rideKm] ridden. Null when they cover the whole ride.
     */
    val steadyKm: Double? = null,
    val rideKm: Double? = null,
    /** The outing's saved track, not stored here: set by [OutingTrack.lean] ([onTrack]). */
    @Transient private val track: List<TrackPoint>? = null,
) {
    /**
     * The curves that can be shown, each within what its speed and turn rate allow, those from the
     * GPS course of [track] when there is one (#455).
     */
    val curves: List<CurveStat> by lazy { storedCurves.mapNotNull { LeanPlausibility.check(it, track) } }

    /** The same summary, checked against the GPS course of the outing's saved [points] (#455). */
    internal fun onTrack(points: List<TrackPoint>): LeanSummary = copy(track = points)

    /**
     * Seconds riding in each band of [LeanScale]: 0–10°, 10–20°, 20–30°, 30–40° and over 40°; none
     * above the band of the largest lean of [curves] (#455).
     */
    val bucketsS: List<Int> by lazy { LeanPlausibility.buckets(storedBucketsS, maxShown) }

    /** The largest lean the outing can show anywhere: its largest curve, or the least lean of a curve. */
    private val maxShown: Int get() = maxOf(curves.maxOfOrNull { it.absLean } ?: 0, LeanAnalysis.MIN_CURVE_MAX.toInt())

    val isPartial: Boolean get() = steadyKm != null && rideKm != null
    val left: List<CurveStat> get() = curves.filter { !it.right }
    val right: List<CurveStat> get() = curves.filter { it.right }

    /**
     * The lean at each track point, null where there is none; null when nothing was stored. With
     * the track's [points] (what is shown: the map, the report, the replay), capped as
     * [LeanPlausibility.points] says (#455); without them, as stored.
     */
    fun leanPoints(points: List<TrackPoint>? = null): List<Int?>? {
        if (leanAt.isEmpty()) return null
        val values = TrackCodec.decodeSeries(leanAt)
        val gaps = if (leanGaps.isEmpty()) emptySet() else TrackCodec.decodeSeries(leanGaps).toSet()
        val stored = values.mapIndexed { i, v -> if (i in gaps) null else v }
        if (points == null) return stored
        val on = if (track == null) onTrack(points) else this
        return LeanPlausibility.points(stored, points, storedCurves, on.maxShown)
    }
}

/** One curve of the outing. Times in seconds from the start of the track. */
@Serializable
data class CurveStat(
    val t: Int,
    val durS: Double,
    /** Where the lean was greatest. */
    val lat: Double,
    val lon: Double,
    val right: Boolean,
    val maxLean: Int,
    val meanLean: Int,
    /**
     * The lean that speed and turn rate alone call for through the tightest part of the curve:
     * atan(v·ω/g), with v the GPS speed and ω the turn rate (the same as atan(v²/(g·r)) with
     * r = v/ω). Positive to the right. ω is the gyroscope turn rate around the true vertical,
     * smoothed over about two seconds and checked against the GPS course, and the value is the 90th
     * percentile over the curve, not its largest sample ([LeanAnalysis.physicsLean], #455). Outings
     * saved before that stored the largest sample of the raw rate, which engine vibration inflates:
     * read through [LeanSummary.curves], it is worked out again from the GPS course of the saved
     * track ([LeanPlausibility.trackLean]).
     */
    val physicsLean: Int,
    val entryKmh: Int,
    val apexKmh: Int,
    val exitKmh: Int,
    /** Strongest deceleration from 4 s before the curve to its slowest point, m/s². */
    val brake: Double,
    /** When it happened, seconds from the curve entry (negative = before). */
    val brakeAt: Double?,
    /**
     * Slowing down while leaned over, from the GPS speed (not the brake lever: engine braking and
     * climbs count too): at least [LeanAnalysis.TRAIL_SAMPLES] samples at 10 Hz in the curve with
     * lean over [LeanAnalysis.TRAIL_LEAN]° and a deceleration over [LeanAnalysis.TRAIL_DECEL] m/s².
     */
    val trailBraking: Boolean,
    /** Seconds from the slowest point to speed picking up again; null if it never did. */
    val reopenS: Double?,
    /**
     * Lean changes: how many times, inside the curve, the lean was coming off and then went in
     * again. See [LeanAnalysis.countCorrections] for the exact rule. A count, not a judgement.
     */
    val corrections: Int,
    /**
     * Lean and km/h at 5 Hz, from 2 s before to 2 s after the curve, for its chart. The samples
     * fall on the entry time plus or minus whole steps of 200 ms; near the ends of the recording
     * the margins are shorter.
     */
    val leanSeries: String,
    val kmhSeries: String,
    /**
     * The largest sideways (lateral) acceleration in the curve, m/s² (#296 C1): v·ω with v the GPS
     * speed and ω the gyroscope turn rate around the true vertical, at the same moment as
     * [physicsLean] (it is g·tan of it). Null on outings saved before it existed.
     */
    val lateral: Double? = null,
    /** Where the markers of the chart go (#296 C2); null on outings saved before it existed. */
    val marks: ChartMarks? = null,
    /**
     * The longest wait between two GPS positions from 4 s before the curve to its end, seconds:
     * the speeds of the curve are interpolated across it. Null on outings saved before it existed.
     */
    val gpsGapS: Double? = null,
    /**
     * The speed limit of the road at the curve, km/h, from the navigation route (#508). Null when
     * the curve was ridden without a route, off it, or where the road has no readable limit.
     */
    val limitKmh: Int? = null,
) {
    /** Whether the curve knows where it is: not when a background ride dropped the road (#504). */
    val hasPlace: Boolean get() = lat != 0.0 || lon != 0.0

    /** In town: the limit of the road is 50 km/h or less ([UrbanCorners]). */
    val urban: Boolean get() = UrbanCorners.isUrban(limitKmh)

    val absLean: Int get() = abs(maxLean)
}

/**
 * Indices into [CurveStat.leanSeries] and [CurveStat.kmhSeries] (#296 C2): the chart samples
 * closest to the moments used for [CurveStat.entryKmh] (the entry, exactly on a sample),
 * [CurveStat.apexKmh] (the slowest point), [CurveStat.exitKmh] (the exit) and [CurveStat.brake]
 * (the strongest deceleration; null when it falls outside the chart). Each is within half a
 * sample (100 ms) of its moment.
 */
@Serializable
data class ChartMarks(val entry: Int, val apex: Int, val exit: Int, val brake: Int? = null)

/**
 * The analysis plus the 10 Hz lean series, which is not stored, and how well the sensors recorded
 * ([sensor], for the outing's [RecordingQuality]).
 */
class LeanResult internal constructor(
    val summary: LeanSummary,
    internal val series: LeanSeries?,
    internal val sensor: SensorQuality? = null,
)

/** Lean (degrees) and speed (m/s) every 100 ms; [yaw] is the turn rate, rad/s, positive to the right. */
internal class LeanSeries(val timeMs: LongArray, val lean: FloatArray, val speed: FloatArray, val yaw: FloatArray) {
    fun leanAt(t: Long): Float? {
        if (timeMs.isEmpty() || t < timeMs.first() - 1000 || t > timeMs.last() + 1000) return null
        var lo = 0
        var hi = timeMs.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (timeMs[mid] < t) lo = mid + 1 else hi = mid
        }
        // Between two stretches with lean data there is none: no value, not the nearest one.
        val near = if (lo > 0 && abs(timeMs[lo - 1] - t) < abs(timeMs[lo] - t)) lo - 1 else lo
        return if (abs(timeMs[near] - t) > 1000) null else lean[near]
    }
}

/** Adds the lean at each track point (seconds from [startMs]). */
internal fun LeanResult.withLeanAt(points: List<TrackPoint>, startMs: Long): LeanSummary {
    val s = series ?: return summary
    val values = points.map { p -> s.leanAt(startMs + p.t * 1000L)?.roundToInt() }
    val gaps = values.indices.filter { values[it] == null }
    return summary.copy(
        leanAt = TrackCodec.encodeInts(values.map { it ?: 0 }),
        leanGaps = TrackCodec.encodeInts(gaps),
    )
}

/**
 * Lean angle from the phone's sensors (#296), for a phone fixed to the bike.
 *
 * 1. Mount: while riding straight at a steady speed the accelerometer points along the bike's
 *    vertical axis; its average is the bike's "up" in the phone's axes. If that direction moves
 *    during the ride, or scatters, the phone was not fixed (a pocket): no figures.
 * 2. Forward: the push felt when speeding up or braking (sign from the GPS speed) gives the
 *    bike's forward axis, to keep pitch (hills, braking) out of the lean.
 * 3. A complementary filter turns the gyroscope into the true vertical, corrected by the
 *    accelerometer: in curves too once the bike's own acceleration is taken out of it, which needs
 *    the forward axis; without it, only when there is no turning force. The gyroscope bias is
 *    learned at a standstill and while riding (#455).
 * 4. Lean is the angle between the true vertical and the bike's axis, around the forward axis.
 * 5. It is kept within a margin of what speed and turn rate allow, atan(v·ω/g), with ω smoothed
 *    over two seconds and checked against the GPS course ([physicsLean], #455), and a curve whose
 *    side disagrees with the turn is dropped ([LeanPlausibility]).
 *
 * Every step works on numbers only, so it is the same on Android and iOS.
 */
object LeanAnalysis {
    const val G = 9.81
    /** A curve: at least this lean, at riding speed. */
    const val CURVE_LEAN = 8.0
    const val EDGE_LEAN = 3.0
    const val MIN_CURVE_S = 1.5
    const val MIN_CURVE_MAX = 10.0
    const val CURVE_SPEED = 5.0
    /** A change of |lean| slower than this, °/s, is not a lean change: see [countCorrections]. */
    const val CORRECTION_RATE = 3.0
    /** Deceleration in lean: lean over [TRAIL_LEAN]° with GPS deceleration over [TRAIL_DECEL] m/s², for [TRAIL_SAMPLES] samples at 10 Hz. */
    const val TRAIL_LEAN = 10.0
    const val TRAIL_DECEL = 1.0
    const val TRAIL_SAMPLES = 5
    private const val SERIES_HZ = 10
    /** Samples per second of the chart of a curve, and the seconds it shows before and after it. */
    const val CHART_HZ = 5
    const val CHART_MARGIN_S = 2
    private const val CHART_STEP_MS = 1000L / CHART_HZ

    fun analyze(m: MotionSamples, fixes: List<Fix>): LeanResult {
        val (pct, hz) = RecordingQuality.coverage(m, fixes)
        var sensor = SensorQuality(pct, hz)
        if (m.size < 2 || m.timeMs(m.size - 1) - m.timeMs(0) < MIN_ANALYSIS_S * 1000 || fixes.size < 30) return LeanResult(LeanSummary(LeanStatus.TOO_SHORT), null, sensor)
        val gps = GpsSpeed(fixes)
        val calm = calmness(m)
        val up = mountUp(m, gps, calm) ?: return LeanResult(LeanSummary(LeanStatus.TOO_SHORT), null, sensor)
        sensor = sensor.copy(mountDeg = up.scatterDeg.roundToInt(), movedDeg = up.movedDeg.roundToInt())
        if (!up.fixed) return partial(m, fixes, gps, calm, sensor)
        val t0 = fixes.first().timeMs
        val part = stretch(m, gps, fixes, up, t0)
        sensor = sensor.copy(forward = part.forward)
        val summary = summarize(listOf(part), if (m.truncated) ((m.timeMs(m.size - 1) - t0) / 1000).toInt().coerceAtLeast(0) else null)
        return LeanResult(summary, part.series, sensor)
    }

    /** The lean of one stretch of the ride for which the phone's mount [up] holds. */
    internal class Stretch(val curves: List<CurveStat>, val series: LeanSeries, val forward: Boolean)

    internal fun stretch(m: MotionSamples, gps: GpsSpeed, fixes: List<Fix>, up: Mount, t0: Long): Stretch {
        val calm = calmness(m)
        val b = up.axis
        val forward = forwardAxis(m, gps, b, calm)
        val right = forward?.let { normalize(cross(it, b)) }
        val series = filter(m, gps, b, forward, right, calm)
        val physics = physicsLean(series, gps)
        boundToPhysics(series, physics)
        return Stretch(curves(series, physics, gps, fixes, t0), series, forward != null)
    }

    private fun summarize(parts: List<Stretch>, until: Int?, steadyKm: Double? = null, rideKm: Double? = null): LeanSummary {
        val buckets = IntArray(LeanScale.bands)
        val tenths = DoubleArray(LeanScale.bands)
        for (p in parts) for (i in p.series.lean.indices) {
            if (p.series.speed[i] < CURVE_SPEED) continue
            tenths[LeanScale.band(p.series.lean[i].toDouble())] += 1.0 / SERIES_HZ
        }
        for (k in buckets.indices) buckets[k] = tenths[k].roundToInt()
        val curves = parts.flatMap { it.curves }.sortedBy { it.t }
        return LeanSummary(LeanStatus.OK, curves, buckets.toList(), leanUntilS = until, steadyKm = steadyKm, rideKm = rideKm)
    }

    /**
     * The phone moved during the ride as a whole (#399): the lean of the stretches where it was
     * steady, each judged by the same mount check as a whole ride, or [LeanStatus.NOT_MOUNTED] when
     * there is none long enough. Never looser than the whole-ride check.
     */
    private fun partial(m: MotionSamples, fixes: List<Fix>, gps: GpsSpeed, calm: Smoothed, sensor: SensorQuality): LeanResult {
        val none = LeanResult(LeanSummary(LeanStatus.NOT_MOUNTED), null, sensor)
        val ranges = steadyStretches(m, gps, calm)
        if (ranges.isEmpty()) return none
        val t0 = fixes.first().timeMs
        val parts = ArrayList<Stretch>()
        val spans = ArrayList<LongRange>()
        for (r in ranges) {
            val sub = m.slice(r.first, r.last + 1)
            val subCalm = calmness(sub)
            val up = mountUp(sub, gps, subCalm)?.takeIf { it.fixed } ?: continue
            parts += stretch(sub, gps, fixes, up, t0)
            spans += m.timeMs(r.first)..m.timeMs(r.last)
        }
        if (parts.isEmpty()) return none
        var steady = 0.0
        var all = 0.0
        for (i in 1 until fixes.size) {
            val d = distanceKm(fixes[i - 1].point, fixes[i].point)
            all += d
            if (spans.any { fixes[i - 1].timeMs >= it.first && fixes[i].timeMs <= it.last }) steady += d
        }
        val series = LeanSeries(
            parts.flatMap { it.series.timeMs.asList() }.toLongArray(),
            parts.flatMap { it.series.lean.asList() }.toFloatArray(),
            parts.flatMap { it.series.speed.asList() }.toFloatArray(),
            parts.flatMap { it.series.yaw.asList() }.toFloatArray(),
        )
        val summary = summarize(parts, null, steadyKm = steady, rideKm = all)
        return LeanResult(summary, series, sensor.copy(forward = parts.all { it.forward }))
    }

    /**
     * Sample index ranges of the ride where the phone was steady: the ride is cut into blocks of
     * [BLOCK_MS]; a block counts only if it passes the mount check on its own, and neighbouring
     * blocks are joined only while the joined stretch still passes it. A block that fails ends the
     * stretch; up to [MAX_UNJUDGED_BLOCKS] without enough steady riding to judge may lie inside one. Short stretches are dropped.
     */
    internal fun steadyStretches(m: MotionSamples, gps: GpsSpeed, calm: Smoothed): List<IntRange> {
        val out = ArrayList<IntRange>()
        val start = m.timeMs(0)
        var curFrom = -1
        var curTo = -1
        var lastBlock = -1L
        fun close() {
            if (curFrom >= 0) {
                val long = m.timeMs(curTo) - m.timeMs(curFrom) >= MIN_PARTIAL_S * 1000
                val steady = mountUp(m, gps, calm, curFrom, curTo + 1)?.steadyS ?: 0
                if (long && steady >= MIN_PARTIAL_STEADY_S) out += curFrom..curTo
            }
            curFrom = -1
        }
        var i = 0
        while (i < m.size) {
            val block = (m.timeMs(i) - start) / BLOCK_MS
            var j = i
            while (j < m.size && (m.timeMs(j) - start) / BLOCK_MS == block) j++
            val alone = mountUp(m, gps, calm, i, j)
            if (alone == null) {
                // Too little steady riding to judge (a twisty bit): it neither breaks nor extends the
                // stretch; the next block that is judged decides, over the whole joined range.
                if (curFrom >= 0 && block - lastBlock > MAX_UNJUDGED_BLOCKS) close()
            } else if (!alone.fixed) {
                close()
            } else if (curFrom >= 0 && block - lastBlock <= MAX_UNJUDGED_BLOCKS + 1 && mountUp(m, gps, calm, curFrom, j)?.fixed == true) {
                curTo = j - 1
                lastBlock = block
            } else {
                close()
                curFrom = i; curTo = j - 1; lastBlock = block
            }
            i = j
        }
        close()
        return out
    }

    /** The bike's "up" in the phone's axes; [scatterDeg] and [movedDeg] decide whether the phone was [fixed]. */
    internal class Mount(val axis: DoubleArray, val scatterDeg: Double, val movedDeg: Double, val steadyS: Int = 0) {
        val fixed: Boolean get() = scatterDeg < MAX_SCATTER_DEG && movedDeg < MAX_MOVED_DEG
    }

    /**
     * The bike's vertical in the phone's axes, from straight steady riding.
     *
     * Everything is measured on the mean of each second of steady riding, not on single samples:
     * the number of samples a second differs between phones (17 Hz on a moto g86 against 20 or 50
     * elsewhere, with gaps) and engine vibration on a rough road scatters single readings by more
     * than a loose phone drifts. A phone that is not fixed still shows: its direction changes
     * from one second to the next, or from the start to the end of the ride (#399).
     */
    internal fun mountUp(m: MotionSamples, gps: GpsSpeed, calm: Smoothed, from: Int = 0, to: Int = m.size): Mount? {
        val seconds = ArrayList<DoubleArray>()
        val sum = DoubleArray(3)
        var n = 0
        var second = Long.MIN_VALUE
        fun close() {
            if (n >= MIN_SECOND_SAMPLES) seconds += normalize(sum.copyOf())
            sum.fill(0.0)
            n = 0
        }
        for (i in from until to) {
            val t = m.timeMs(i)
            val a = accel(m, i)
            val v = gps.speed(t)
            if (v < 8 || calm.rate(i) > 0.1 || abs(v * gps.yawRate(t)) > 0.5 || abs(gps.accel(t)) > 0.6 || abs(norm(a) - G) > 1.0) continue
            val s = t.floorDiv(1000L)
            if (s != second) { close(); second = s }
            val u = normalize(a)
            for (k in 0..2) sum[k] += u[k]
            n++
        }
        close()
        if (seconds.size < MIN_MOUNT_S) return null
        val axis = normalize(mean(seconds))
        val scatter = seconds.sumOf { angle(it, axis) } / seconds.size
        // The phone must point the same way at the start, middle and end of the ride.
        val thirds = seconds.chunked((seconds.size + 2) / 3).map { normalize(mean(it)) }
        val moved = thirds.maxOf { a -> thirds.maxOf { angle(a, it) } }
        return Mount(axis, scatter, moved, seconds.size)
    }

    /** The bike's forward axis, from speeding up and braking in a straight line; null if unclear. */
    internal fun forwardAxis(m: MotionSamples, gps: GpsSpeed, up: DoubleArray, calm: Smoothed): DoubleArray? {
        val sum = DoubleArray(3)
        // Seconds of data, by the time each sample stands for: not a number of samples.
        var seconds = 0.0
        for (i in 0 until m.size) {
            val t = m.timeMs(i)
            val acc = gps.accel(t)
            if (gps.speed(t) < 4 || abs(acc) < 0.8 || calm.rate(i) > 0.1) continue
            val a = accel(m, i)
            val along = dot(a, up)
            val w = stepS(m, i)
            for (k in 0..2) sum[k] += sign(acc) * (a[k] - along * up[k]) * w
            seconds += w
        }
        if (seconds < MIN_FORWARD_S) return null
        if (norm(sum) / seconds < 0.4) return null
        val f = normalize(sum)
        // Exactly at right angles to the vertical.
        val along = dot(f, up)
        return normalize(DoubleArray(3) { f[it] - along * up[it] })
    }

    /**
     * The complementary filter, giving lean at [SERIES_HZ].
     *
     * The gyroscope is integrated into the true vertical `u` and the accelerometer pulls `u` back
     * where gravity is. Two things keep it from drifting on a long twisty road (#455), where the
     * old filter had no correction at all for minutes and a small gyroscope error grew into tens of
     * degrees (a V7 Stone "at 55°", curves on the wrong side):
     *
     * 1. In a curve the accelerometer feels gravity plus the bike's own acceleration, so it was only
     *    used with no turning force. With the forward axis known, the bike's acceleration is taken
     *    out: g·up = f − v̇·forward − v·(ω × forward), with v from the GPS and ω from the gyroscope
     *    (the centripetal acceleration of a bike going forward at v and turning at ω). What is left
     *    is gravity in curves too. Both f and ω are means over the same second ([calmness]): engine
     *    vibration shakes single accelerometer readings by more than the check allows, which on a
     *    big twin kept the correction off most of the time even on straights.
     * 2. The gyroscope bias was learned only at a standstill. Engine vibration that the phone's
     *    gyroscope turns into a steady error (aliasing, rectification) is there only while riding,
     *    and changes with the revs, so it is learned while riding too: the correction `u` keeps
     *    needing is the bias ([BIAS_GAIN], the integral term of a Mahony filter).
     *
     * Then [boundToPhysics] keeps the result within what speed and turn rate allow.
     */
    internal fun filter(m: MotionSamples, gps: GpsSpeed, bike: DoubleArray, forward: DoubleArray?, right: DoubleArray?, calm: Smoothed): LeanSeries {
        val step = 1000L / SERIES_HZ
        val times = ArrayList<Long>()
        val leans = ArrayList<Float>()
        val speeds = ArrayList<Float>()
        val yaws = ArrayList<Float>()
        val force = calmness(m, accelerometer = true)
        var u = bike.copyOf()
        val bias = DoubleArray(3)
        var next = m.timeMs(0)
        for (i in 0 until m.size) {
            val t = m.timeMs(i)
            val a = accel(m, i)
            val raw = gyro(m, i)
            val v = gps.speed(t)
            val dt = if (i == 0) 0.0 else (t - m.timeMs(i - 1)) / 1000.0
            // At a standstill the gyroscope should read zero: what it reads is its bias.
            if (v < 0.3 && abs(norm(a) - G) < 0.3 && norm(raw) < 0.05) for (k in 0..2) bias[k] += 0.02 * (raw[k] - bias[k])
            val w = DoubleArray(3) { raw[it] - bias[it] }
            // The turn rate over the second around this sample, without the bias.
            val mean = calm.at(i).also { for (k in 0..2) it[k] -= bias[k] }
            if (dt > 1.0) {
                if (abs(norm(a) - G) < 0.5) u = normalize(a)
            } else if (dt > 0) {
                // A direction fixed in the world, seen from the turning phone.
                val c = cross(w, u)
                u = normalize(DoubleArray(3) { u[it] - dt * c[it] })
                val turning = abs(v * dot(calm.at(i), u))
                var gravity: DoubleArray? = null
                var tau = 1.0
                if (forward != null && v >= 1) {
                    val spin = cross(mean, forward)
                    val f = force.at(i)
                    val along = gps.accel(t)
                    val n = DoubleArray(3) { f[it] - along * forward[it] - v * spin[it] }
                    // Not while the bike rolls quickly into or out of a curve (the means over a
                    // second would not match this moment) nor under hard braking or speeding up
                    // (the GPS acceleration is a mean over two seconds).
                    if (abs(norm(n) - G) < 1.0 && abs(along) < 1.5 && abs(dot(mean, forward)) < MAX_ROLL_RATE) {
                        gravity = normalize(n)
                        // In a curve the result rests on the GPS speed as well: trusted a little less.
                        if (turning >= 0.4) tau = 2.0
                    }
                } else if (turning < 0.4 && calm.rate(i) < 0.3 && abs(gps.accel(t)) < 0.8 && abs(norm(a) - G) < 0.8) {
                    gravity = normalize(a)
                    if (v < 1) tau = 0.3
                }
                if (gravity != null) {
                    // The rotation that would bring u onto gravity: what the gyroscope missed.
                    val e = cross(gravity, u)
                    val k = (dt / tau).coerceAtMost(1.0)
                    u = normalize(DoubleArray(3) { u[it] + k * (gravity[it] - u[it]) })
                    for (j in 0..2) bias[j] -= BIAS_GAIN * e[j] * dt
                    val size = norm(bias)
                    if (size > MAX_BIAS) for (j in 0..2) bias[j] *= MAX_BIAS / size
                }
            }
            if (t >= next) {
                times += t
                // The turn rate from the mean over a second: vibration makes single readings jumpy,
                // and it decides the side when there is no forward axis.
                leans += lean(u, bike, right, dot(mean, u)).toFloat()
                speeds += v.toFloat()
                yaws += (-dot(mean, u)).toFloat()
                next = t + step
            }
        }
        return LeanSeries(times.toLongArray(), leans.toFloatArray(), speeds.toFloatArray(), yaws.toFloatArray())
    }

    /**
     * Keeps the lean within what speed and turn rate allow (#455), in place.
     *
     * A bike going round at speed v and turn rate ω leans by atan(v·ω/g), whatever the phone says
     * ([physics], from [physicsLean]); real bikes differ from it by a few degrees (wide tyres lean
     * further, a rider hanging off lets the bike lean less), which is [LeanPlausibility]'s margin.
     * That value does not drift: v comes from the GPS and ω, around the true vertical, is a large
     * rate measured directly, not an angle summed over minutes. So any lean outside the margin
     * around it is drift, and is brought back to the edge of the margin. The lean leads the turn
     * rate by a fraction of a second when going in and out of a curve: the band is the widest over
     * [PHYSICS_WINDOW_MS] either side. Below [MIN_PHYSICS_SPEED] the bike is stopped and nothing is
     * changed.
     */
    internal fun boundToPhysics(s: LeanSeries, physics: DoubleArray) {
        val n = s.lean.size
        for (k in 0 until n) {
            if (s.speed[k] < MIN_PHYSICS_SPEED) continue
            var lo = physics[k]
            var hi = physics[k]
            var j = k - 1
            while (j >= 0 && s.timeMs[k] - s.timeMs[j] <= PHYSICS_WINDOW_MS) { lo = minOf(lo, physics[j]); hi = maxOf(hi, physics[j]); j-- }
            j = k + 1
            while (j < n && s.timeMs[j] - s.timeMs[k] <= PHYSICS_WINDOW_MS) { lo = minOf(lo, physics[j]); hi = maxOf(hi, physics[j]); j++ }
            s.lean[k] = s.lean[k].toDouble().coerceIn(LeanPlausibility.lowest(lo), LeanPlausibility.highest(hi)).toFloat()
        }
    }

    /**
     * What speed and turn rate allow at each sample of [s], atan(v·ω/g) in degrees, positive to the
     * right (#455).
     *
     * ω is not a single reading. [LeanSeries.yaw] is already a mean over a second; its median over
     * [YAW_HALF_MS] either side is taken as well, so a burst of engine vibration does not count as
     * a turn (at 65 km/h a spike of 2 rad/s alone is 75°). Where the GPS can tell (at riding
     * speed, with a fix at least every [MAX_COURSE_GAP_MS]) it is checked against the GPS course
     * too: ω is the smaller of the two when they turn the same way and 0 when they do not, since a
     * turn the GPS does not see did not happen and drift of the gyroscope cannot put a curve on the
     * other side.
     */
    internal fun physicsLean(s: LeanSeries, gps: GpsSpeed): DoubleArray {
        val n = s.lean.size
        val out = DoubleArray(n)
        var from = 0
        var to = -1
        for (k in 0 until n) {
            val t = s.timeMs[k]
            while (to < n - 1 && s.timeMs[to + 1] <= t + YAW_HALF_MS) to++
            while (s.timeMs[from] < t - YAW_HALF_MS) from++
            // The median, not the mean: a spike in fewer than half the window does not move it.
            val window = s.yaw.copyOfRange(from, to + 1).also { it.sort() }
            val gyro = window[window.size / 2].toDouble()
            val v = s.speed[k].toDouble()
            val w = if (v < CURVE_SPEED || gps.gapMs(t) > MAX_COURSE_GAP_MS) gyro else {
                val course = gps.yawRate(t)
                when {
                    gyro * course <= 0 -> 0.0
                    abs(course) < abs(gyro) -> course
                    else -> gyro
                }
            }
            out[k] = atan(v * w / G) * DEG
        }
        return out
    }

    /**
     * How fast the phone turns, averaged over a second (rad/s): engine vibration makes single
     * gyroscope readings jumpy. With [accelerometer], the same mean of the specific force (m/s²).
     */
    internal fun calmness(m: MotionSamples, accelerometer: Boolean = false): Smoothed {
        val out = FloatArray(m.size * 3)
        val sum = DoubleArray(3)
        var from = 0
        var to = -1
        fun value(i: Int, k: Int) = if (accelerometer) m.accel(i, k) else m.gyro(i, k)
        for (i in 0 until m.size) {
            // Half a second either side, by the clock: the same at 10, 17 or 50 samples a second.
            val t = m.timeMs(i)
            while (to < m.size - 1 && m.timeMs(to + 1) <= t + CALM_HALF_MS) { to++; for (k in 0..2) sum[k] += value(to, k) }
            while (m.timeMs(from) < t - CALM_HALF_MS) { for (k in 0..2) sum[k] -= value(from, k); from++ }
            val n = to - from + 1
            for (k in 0..2) out[i * 3 + k] = (sum[k] / n).toFloat()
        }
        return Smoothed(out)
    }

    /** The time a sample stands for, seconds: since the one before, at most [MAX_STEP_S] (a gap is no data). */
    internal fun stepS(m: MotionSamples, i: Int): Double =
        if (i == 0) 1.0 / MotionSamples.RATE_HZ else ((m.timeMs(i) - m.timeMs(i - 1)) / 1000.0).coerceIn(0.0, MAX_STEP_S)

    /** The rotation rate averaged over a second, per sample. */
    internal class Smoothed(private val v: FloatArray) {
        fun at(i: Int) = DoubleArray(3) { v[i * 3 + it].toDouble() }
        fun rate(i: Int): Double = norm(at(i))
    }

    /** Degrees, positive to the right. */
    internal fun lean(u: DoubleArray, bike: DoubleArray, right: DoubleArray?, yawRate: Double): Double {
        if (right != null) return atan2(-dot(u, right), dot(u, bike)) * DEG
        // No forward axis: the size of the tilt, to the side the bike is turning. It holds pitch
        // (a slope, braking) as well, and any drift makes it larger on both sides: only the bound
        // to physics ([boundToPhysics]) keeps it honest (#455).
        val tilt = acos(dot(u, bike).coerceIn(-1.0, 1.0)) * DEG
        return if (yawRate > 0) -tilt else tilt
    }

    /** Cuts the lean series into curves and measures each one. */
    internal fun curves(s: LeanSeries, physics: DoubleArray, gps: GpsSpeed, fixes: List<Fix>, t0: Long): List<CurveStat> {
        val n = s.lean.size
        val out = ArrayList<CurveStat>()
        var i = 0
        var prevEnd = -1
        val spans = ArrayList<IntArray>()
        while (i < n) {
            if (abs(s.lean[i]) < CURVE_LEAN || s.speed[i] < CURVE_SPEED) { i++; continue }
            val side = sign(s.lean[i])
            var from = i
            while (from > 0 && from > prevEnd + 1 && sign(s.lean[from - 1]) == side && abs(s.lean[from - 1]) >= EDGE_LEAN) from--
            var to = i
            while (to + 1 < n && sign(s.lean[to + 1]) == side && abs(s.lean[to + 1]) >= EDGE_LEAN) to++
            // A short dip in the middle of a long curve is the same curve.
            val last = spans.lastOrNull()
            if (last != null && last[2] == side.toInt() && (s.timeMs[from] - s.timeMs[last[1]]) < 1000) last[1] = to
            else spans += intArrayOf(from, to, side.toInt())
            prevEnd = to
            i = to + 1
        }
        for ((from, to, side) in spans) {
            val durS = (s.timeMs[to] - s.timeMs[from]) / 1000.0
            var maxAt = from
            var sum = 0.0
            for (k in from..to) {
                if (abs(s.lean[k]) > abs(s.lean[maxAt])) maxAt = k
                sum += abs(s.lean[k])
            }
            if (durS < MIN_CURVE_S || abs(s.lean[maxAt]) < MIN_CURVE_MAX) continue
            // The same check as for curves saved before it existed (#455): a curve on the other
            // side of the turn, or that speed and turn rate do not allow, is not shown.
            LeanPlausibility.check(measure(s, physics, gps, fixes, t0, from, to, maxAt, side > 0, sum / (to - from + 1)))?.let { out += it }
        }
        return out
    }

    private fun measure(
        s: LeanSeries, physicsAt: DoubleArray, gps: GpsSpeed, fixes: List<Fix>, t0: Long,
        from: Int, to: Int, maxAt: Int, right: Boolean, mean: Double,
    ): CurveStat {
        val start = s.timeMs[from]
        val end = s.timeMs[to]
        var apex = from
        for (k in from..to) if (s.speed[k] < s.speed[apex]) apex = k
        val apexT = s.timeMs[apex]
        // Braking: from 4 s before the entry to the slowest point.
        var brake = 0.0
        var brakeT: Long? = null
        var t = start - 4000
        while (t <= apexT) {
            val d = -gps.accel(t)
            if (d > brake) { brake = d; brakeT = t }
            t += 100
        }
        var trail = 0
        for (k in from..to) if (abs(s.lean[k]) > TRAIL_LEAN && -gps.accel(s.timeMs[k]) > TRAIL_DECEL) trail++
        var reopen: Double? = null
        t = apexT
        while (t <= end + 3000) {
            if (gps.accel(t) > 0.3) { reopen = (t - apexT) / 1000.0; break }
            t += 100
        }
        val corrections = countCorrections(s.lean, from, to)
        // The physical lean through the tightest part of the curve, not at its single largest
        // sample (#455), and the sideways acceleration that goes with it.
        val physics = LeanPlausibility.tightest((from..to).map { physicsAt[it] }, right)
        val lateral = G * tan(abs(physics) / DEG)
        val where = gps.pointAt(s.timeMs[maxAt])
        val chart = ArrayList<Int>()
        val chartKmh = ArrayList<Int>()
        // Only where there is lean data: near the ends of the recording the 2 s margins are cut,
        // never filled with 0°. The samples fall on the entry time plus whole steps, so the entry
        // marker is exactly on one.
        val lead = minOf(CHART_HZ * CHART_MARGIN_S.toLong(), (start - s.timeMs.first()) / CHART_STEP_MS)
        val chartStart = start - lead * CHART_STEP_MS
        var c = chartStart
        val chartEnd = minOf(end + CHART_MARGIN_S * 1000L, s.timeMs.last())
        while (c <= chartEnd) {
            val l = s.leanAt(c) ?: break
            chart += l.roundToInt()
            chartKmh += (gps.speed(c) * 3.6).roundToInt()
            c += CHART_STEP_MS
        }
        fun index(time: Long) = ((time - chartStart).toDouble() / CHART_STEP_MS).roundToInt()
        val marks = if (chart.isEmpty()) null else ChartMarks(
            entry = lead.toInt(),
            apex = index(apexT).coerceIn(0, chart.lastIndex),
            exit = index(end).coerceIn(0, chart.lastIndex),
            brake = brakeT?.let(::index)?.takeIf { it in chart.indices },
        )
        return CurveStat(
            t = ((start - t0) / 1000).toInt(),
            durS = ((end - start) / 100) / 10.0,
            lat = where.first,
            lon = where.second,
            right = right,
            maxLean = s.lean[maxAt].roundToInt(),
            meanLean = mean.roundToInt(),
            // Turning right, positive.
            physicsLean = physics.roundToInt(),
            entryKmh = (gps.speed(start) * 3.6).roundToInt(),
            apexKmh = (gps.speed(apexT) * 3.6).roundToInt(),
            exitKmh = (gps.speed(end) * 3.6).roundToInt(),
            brake = (brake * 10).roundToInt() / 10.0,
            brakeAt = brakeT?.let { ((it - start) / 100) / 10.0 },
            trailBraking = trail >= TRAIL_SAMPLES,
            reopenS = reopen,
            corrections = corrections,
            leanSeries = TrackCodec.encodeInts(chart),
            kmhSeries = TrackCodec.encodeInts(chartKmh),
            lateral = (lateral * 10).roundToInt() / 10.0,
            marks = marks,
            gpsGapS = gpsGap(fixes, start - 4000, end),
        )
    }

    /**
     * Lean changes in a curve, on the 10 Hz series between [from] and [to] (indices, inclusive).
     *
     * Each step's change of |lean| is a rate in °/s; steps slower than [CORRECTION_RATE] °/s are
     * ignored (steady lean, sensor noise). A lean change is counted every time a rising step comes
     * after a falling one, i.e. the lean was coming off and goes in again. Going in once and coming
     * out once is just the curve: 0. The side never flips inside a curve, which keeps to one side.
     * There is no minimum size besides the rate: at 10 Hz a step of 0.3° is already 3 °/s.
     */
    internal fun countCorrections(lean: FloatArray, from: Int, to: Int): Int {
        var count = 0
        var lastRate = 0.0
        for (k in from + 1..to) {
            val rate = (abs(lean[k]) - abs(lean[k - 1])).toDouble() * SERIES_HZ
            if (abs(rate) < CORRECTION_RATE) continue
            if (lastRate < 0 && rate > 0) count++
            lastRate = rate
        }
        return count
    }

    /** The longest interval between consecutive [fixes] that overlaps [from]..[to] (ms), in seconds. */
    internal fun gpsGap(fixes: List<Fix>, from: Long, to: Long): Double? {
        var gap = 0L
        var any = false
        for (i in 1 until fixes.size) {
            val a = fixes[i - 1].timeMs
            val b = fixes[i].timeMs
            if (b < from || a > to) continue
            any = true
            gap = maxOf(gap, b - a)
        }
        return if (any) (gap / 100) / 10.0 else null
    }

    private fun accel(m: MotionSamples, i: Int) = DoubleArray(3) { m.accel(i, it) }
    private fun gyro(m: MotionSamples, i: Int) = DoubleArray(3) { m.gyro(i, it) }

    /** Partial results (#399): the block the ride is cut into, the least stretch kept, and its steady riding. */
    private const val BLOCK_MS = 30_000L
    /** Blocks in a row without enough steady riding to judge that a stretch may span. */
    private const val MAX_UNJUDGED_BLOCKS = 2
    private const val MIN_PARTIAL_S = 60L
    private const val MIN_PARTIAL_STEADY_S = 20
    private const val MAX_SCATTER_DEG = 8.0
    private const val MAX_MOVED_DEG = 8.0
    /** The least of the recording that can be analysed, seconds. */
    private const val MIN_ANALYSIS_S = 60L
    /** Steady straight riding needed to find the bike's vertical, in whole seconds of it (#399). */
    private const val MIN_MOUNT_S = 5
    /** A second of steady riding counts for the mount only with this many samples in it. */
    private const val MIN_SECOND_SAMPLES = 3
    /** Hard braking or speeding up needed to find the forward axis, seconds. */
    private const val MIN_FORWARD_S = 1.0
    private const val MAX_STEP_S = 0.2
    private const val CALM_HALF_MS = 500L
    /**
     * How fast the filter learns the gyroscope bias from the corrections it keeps needing, 1/s²
     * (#455). With the correction's own time constant of 1 s the bias settles in about 20 s of
     * riding with a correction, slow enough for vibration and GPS noise to average out.
     */
    private const val BIAS_GAIN = 0.05
    /** No phone's gyroscope is off by more than this, rad/s (6°/s): a cap on what is learned. */
    private const val MAX_BIAS = 0.1
    /** Rolling faster than this, rad/s, the means over a second do not match the moment. */
    private const val MAX_ROLL_RATE = 0.3
    /** The turn rate is the median over this long either side of a moment, ms ([physicsLean]). */
    private const val YAW_HALF_MS = 500L
    /** Fixes further apart than this, ms, do not tell the course ([physicsLean]). */
    private const val MAX_COURSE_GAP_MS = 3000L
    /** How far before and after a moment the lean may lead the turn rate, ms ([boundToPhysics]). */
    private const val PHYSICS_WINDOW_MS = 1000L
    /** Under this speed, m/s, the bike is stopped or pushed: no physics to compare with. */
    private const val MIN_PHYSICS_SPEED = 1.0
    private const val DEG = 180 / PI
}

/**
 * Speed, acceleration, heading change and position from the GPS fixes, at any time: the
 * sensors run faster than the GPS.
 */
internal class GpsSpeed(fixes: List<Fix>) {
    private val t = LongArray(fixes.size) { fixes[it].timeMs }
    private val lat = DoubleArray(fixes.size) { fixes[it].point.lat }
    private val lon = DoubleArray(fixes.size) { fixes[it].point.lon }
    private val v = DoubleArray(fixes.size) { i ->
        fixes[i].speedMps ?: if (i == 0) 0.0 else {
            val dt = (fixes[i].timeMs - fixes[i - 1].timeMs) / 1000.0
            if (dt > 0) distanceKm(fixes[i - 1].point, fixes[i].point) * 1000 / dt else 0.0
        }
    }
    /** Acceleration over two seconds, centred: single fixes are noisy. */
    private val a = DoubleArray(fixes.size) { i ->
        val lo = maxOf(0, i - 1)
        val hi = minOf(fixes.lastIndex, i + 1)
        val dt = (t[hi] - t[lo]) / 1000.0
        if (dt > 0) (v[hi] - v[lo]) / dt else 0.0
    }
    /** Heading change, rad/s, positive turning right (clockwise seen from above). */
    private val yaw = DoubleArray(fixes.size) { i ->
        val lo = maxOf(0, i - 1)
        val hi = minOf(fixes.lastIndex, i + 1)
        if (hi - lo < 2) 0.0 else {
            val h1 = heading(lo, lo + 1)
            val h2 = heading(hi - 1, hi)
            val dt = (t[hi] - t[lo]) / 2000.0
            var d = h2 - h1
            while (d > PI) d -= 2 * PI
            while (d < -PI) d += 2 * PI
            if (dt > 0 && v[i] > 3) d / dt else 0.0
        }
    }

    private fun heading(i: Int, j: Int): Double {
        val dy = lat[j] - lat[i]
        val dx = (lon[j] - lon[i]) * kotlin.math.cos(lat[i] * PI / 180)
        return atan2(dx, dy)
    }

    private fun at(time: Long, values: DoubleArray): Double {
        if (t.isEmpty()) return 0.0
        if (time <= t.first()) return values.first()
        if (time >= t.last()) return values.last()
        var lo = 0
        var hi = t.lastIndex
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (t[mid] <= time) lo = mid else hi = mid
        }
        val f = (time - t[lo]).toDouble() / (t[hi] - t[lo])
        return values[lo] + (values[hi] - values[lo]) * f
    }

    fun speed(time: Long) = at(time, v)
    fun accel(time: Long) = at(time, a)
    fun yawRate(time: Long) = at(time, yaw)
    /** The time between the two fixes around [time], ms; [Long.MAX_VALUE] outside the fixes. */
    fun gapMs(time: Long): Long {
        if (t.size < 2 || time < t.first() || time > t.last()) return Long.MAX_VALUE
        var lo = 0
        var hi = t.lastIndex
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (t[mid] <= time) lo = mid else hi = mid
        }
        return t[hi] - t[lo]
    }
    fun pointAt(time: Long) = at(time, lat) to at(time, lon)
}

private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
private fun cross(a: DoubleArray, b: DoubleArray) =
    doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
private fun norm(a: DoubleArray) = sqrt(dot(a, a))
private fun normalize(a: DoubleArray): DoubleArray {
    val n = norm(a)
    return if (n == 0.0) a else DoubleArray(3) { a[it] / n }
}
private fun mean(list: List<DoubleArray>) = DoubleArray(3) { k -> list.sumOf { it[k] } / list.size }
private fun angle(a: DoubleArray, b: DoubleArray) = acos((dot(a, b) / (norm(a) * norm(b))).coerceIn(-1.0, 1.0)) * 180 / PI
