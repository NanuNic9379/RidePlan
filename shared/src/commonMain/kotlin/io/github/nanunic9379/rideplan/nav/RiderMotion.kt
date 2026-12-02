package io.github.nanunic9379.rideplan.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.abs
import kotlin.math.exp
import kotlin.time.TimeSource

/**
 * Where the rider is drawn, frame by frame. GPS fixes arrive about once a second: instead of
 * jumping (or easing in and out) at every fix, the pose glides from what is on screen to the new
 * fix in the time the next fix takes to arrive, so the movement never stops between fixes.
 * On the route the glide follows the road through bends instead of cutting across them.
 */
@Stable
class RiderPose {
    var position by mutableStateOf<LatLon?>(null)
        internal set
    var bearing by mutableDoubleStateOf(0.0)
        internal set
    var alongM by mutableDoubleStateOf(0.0)
        internal set
    var zoom by mutableDoubleStateOf(RiderMotion.ZOOM_SLOW)
        internal set

    internal var zoomTarget: Double? = null
    internal var line: RouteLine? = null
    internal var onRoute = false
    internal var lastFix: TimeSource.Monotonic.ValueTimeMark? = null
    /** The frame the glide last drew, while it is running; null once it has settled. */
    internal var lastFrameNanos: Long? = null
}

/*
 * The glide restarts at every fix (keyed on [update]) instead of running in one long-lived loop
 * (#300). Restarting is cheap and seamless: each glide starts from the pose on screen, bearing and
 * zoom ease exponentially from wherever they are, and the frame clock carries over through
 * [RiderPose.lastFrameNanos], so no frame is skipped when a glide is cut short. A single loop would
 * have to rebuild that same hand-over itself, idle when settled and read [update] through
 * rememberUpdatedState, for no visible gain. The camera loop in NavigationScreen is already
 * long-lived: it is keyed on the follow mode only and reads the pose through snapshotFlow.
 */
@Composable
fun rememberRiderPose(update: NavUpdate?, line: RouteLine, glide: Boolean = true): RiderPose {
    val pose = remember { RiderPose() }
    LaunchedEffect(update, line) {
        val u = update ?: return@LaunchedEffect
        val now = TimeSource.Monotonic.markNow()
        val durationMs = RiderMotion.glideMs(pose.lastFix?.let { (now - it).inWholeMilliseconds })
        pose.lastFix = now
        u.speedMps?.let { pose.zoomTarget = RiderMotion.zoomFor(it * 3.6, pose.zoomTarget) }
        val zoomTarget = pose.zoomTarget ?: pose.zoom

        val from = pose.position
        val fromAlong = pose.alongM
        val alongRoad = u.onRoute && pose.onRoute && pose.line === line && line.points.size >= 2 &&
            abs(u.alongM - fromAlong) <= RiderMotion.SNAP_M
        // Battery saver (#172): one move per fix, so the map is drawn once per fix, not every frame.
        val jump = !glide || from == null || distanceKm(from, u.position) * 1000 > RiderMotion.SNAP_M
        pose.line = line
        pose.onRoute = u.onRoute
        if (jump) {
            pose.position = u.position
            pose.alongM = u.alongM
            pose.bearing = if (u.onRoute) line.headingAt(u.alongM) else u.bearing ?: pose.bearing
            pose.zoom = zoomTarget
            pose.lastFrameNanos = null
            return@LaunchedEffect
        }

        var start = -1L
        var previous = 0L
        while (true) {
            val frame = withFrameNanos { it }
            if (start < 0) {
                // A glide cut short by this fix drew the last frame: carry on from it, so the
                // first frame of this glide already moves instead of standing still.
                start = RiderMotion.glideStart(pose.lastFrameNanos, frame)
                previous = start
            }
            pose.lastFrameNanos = frame
            val t = ((frame - start) / 1_000_000.0 / durationMs).coerceIn(0.0, 1.0)
            val dt = (frame - previous) / 1_000_000_000.0
            previous = frame
            val heading: Double
            if (alongRoad) {
                val along = fromAlong + (u.alongM - fromAlong) * t
                pose.alongM = along
                pose.position = line.pointAt(along) ?: u.position
                heading = line.headingAt(along)
            } else {
                pose.alongM = u.alongM
                pose.position = RiderMotion.lerp(from!!, u.position, t)
                heading = if (u.onRoute) line.headingAt(u.alongM) else u.bearing ?: pose.bearing
            }
            pose.bearing = RiderMotion.approachAngle(pose.bearing, heading, dt, RiderMotion.BEARING_TAU_S)
            pose.zoom = RiderMotion.approach(pose.zoom, zoomTarget, dt, RiderMotion.ZOOM_TAU_S)
            val settled = t >= 1.0 &&
                abs(RiderMotion.angleDelta(pose.bearing, heading)) < 0.2 &&
                abs(pose.zoom - zoomTarget) < 0.005
            if (settled) {
                pose.bearing = heading
                pose.zoom = zoomTarget
                pose.lastFrameNanos = null
                break
            }
        }
    }
    return pose
}

/** The pure maths behind [RiderPose], kept apart so it can be tested. */
object RiderMotion {
    const val ZOOM_SLOW = 17.0
    const val ZOOM_MEDIUM = 16.0
    const val ZOOM_FAST = 15.0

    /** Above this distance between two fixes the rider is moved without gliding (reroute, GPS jump). */
    const val SNAP_M = 200.0
    const val BEARING_TAU_S = 0.45
    const val ZOOM_TAU_S = 1.2
    private const val HYSTERESIS_KMH = 5.0
    private const val DEFAULT_GLIDE_MS = 1000L

    /** How long to glide to a fix: the time since the previous one, within sane bounds. */
    fun glideMs(sincePreviousMs: Long?): Long = (sincePreviousMs ?: DEFAULT_GLIDE_MS).coerceIn(400L, 1500L)

    /**
     * Frame time a new glide counts from: the last frame drawn by the glide it replaces when that
     * was moments ago, otherwise the [frame] it starts on.
     */
    fun glideStart(lastFrameNanos: Long?, frame: Long): Long =
        if (lastFrameNanos != null && frame - lastFrameNanos in 1..MAX_CARRY_NANOS) lastFrameNanos else frame

    private const val MAX_CARRY_NANOS = 100_000_000L

    private fun bandZoom(kmh: Double): Double = when {
        kmh < 40 -> ZOOM_SLOW
        kmh < 80 -> ZOOM_MEDIUM
        else -> ZOOM_FAST
    }

    /**
     * Map zoom for [kmh]. Near a threshold the zoom changes only once the speed is clearly past it,
     * so riding at 40 km/h does not make the map pump in and out.
     */
    fun zoomFor(kmh: Double, current: Double?): Double {
        val band = bandZoom(kmh)
        if (current == null || band == current) return band
        val clear = if (band < current) bandZoom(kmh - HYSTERESIS_KMH) else bandZoom(kmh + HYSTERESIS_KMH)
        return if (clear == band) band else current
    }

    fun lerp(a: LatLon, b: LatLon, t: Double): LatLon =
        LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)

    /** Signed shortest turn from [from] to [to], in degrees (-180..180). */
    fun angleDelta(from: Double, to: Double): Double {
        val d = ((to - from) % 360 + 540) % 360 - 180
        return if (d == -180.0) 180.0 else d
    }

    /** Moves [value] towards [target], covering most of the gap in about [tauS] seconds. */
    fun approach(value: Double, target: Double, dtS: Double, tauS: Double): Double =
        value + (target - value) * (1 - exp(-dtS.coerceAtLeast(0.0) / tauS))

    /** [approach] for compass angles: turns the short way round, result in 0..360. */
    fun approachAngle(value: Double, target: Double, dtS: Double, tauS: Double): Double {
        val next = value + angleDelta(value, target) * (1 - exp(-dtS.coerceAtLeast(0.0) / tauS))
        return (next % 360 + 360) % 360
    }
}
