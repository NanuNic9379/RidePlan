package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The bound to physics must not trust a turn rate that vibration inflated (#455). After the first
 * fix, a re-export of the real ride still showed 52° in a curve where the GPS turned 29° in 9 s:
 * its stored physics lean was the largest single sample of atan(v·ω/g) on the raw gyroscope rate,
 * and at 65 km/h a 2 rad/s spike alone is 75°.
 */
class LeanPhysicsBoundTest {
    private val t0 = 1_000_000L

    /** A road ridden at [kmh], turning at [turn] (rad/s, positive to the right) at each second, recorded at 1 Hz. */
    private class Road(val fixes: List<Fix>, val points: List<TrackPoint>)

    private fun road(seconds: Int, kmh: Double, turn: (Double) -> Double): Road {
        val v = kmh / 3.6
        var north = 0.0
        var east = 0.0
        var heading = 0.4
        val fixes = ArrayList<Fix>()
        val points = ArrayList<TrackPoint>()
        val dt = 0.05
        var step = 0
        while (step * dt <= seconds) {
            val t = step * dt
            if (step % 20 == 0) {
                val lat = 45.0 + north / 111_195.0
                val lon = 9.0 + east / (111_195.0 * cos(45 * PI / 180))
                fixes += Fix(LatLon(lat, lon), t0 + step * 50L, speedMps = v, accuracyM = 5.0)
                points += TrackPoint(lat, lon, step / 20, kmh = kmh.toInt())
            }
            north += v * cos(heading) * dt
            east += v * sin(heading) * dt
            heading += turn(t) * dt
            step++
        }
        return Road(fixes, points)
    }

    /** Curve 75 of the issue: 29° to the right in 9.3 s at 65 km/h, from 20 s. */
    private val curve75 = road(60, 65.0) { t -> if (t in 20.0..29.3) 29 * PI / 180 / 9.3 else 0.0 }

    private fun saved(t: Int, durS: Double, lean: Int, physics: Int) = CurveStat(
        t = t, durS = durS, lat = 45.0, lon = 9.0, right = lean > 0, maxLean = lean, meanLean = lean * 2 / 3,
        physicsLean = physics, entryKmh = 65, apexKmh = 63, exitKmh = 65, brake = 0.5, brakeAt = null,
        trailBraking = false, reopenS = null, corrections = 0,
        leanSeries = TrackCodec.encodeInts(listOf(0, lean / 2, lean, lean / 2, 0)), kmhSeries = TrackCodec.encodeInts(List(5) { 65 }),
        lateral = 9.0,
    )

    private fun outing(road: Road, curve: CurveStat) = OutingTrack(
        "r", 1, 1, TrackCodec.encodePoints(road.points), TrackSummary(10.0, 60, 60, 65.0),
        LeanSummary(LeanStatus.OK, listOf(curve), listOf(20, 0, 0, 0, 10)),
    )

    /**
     * Stored with a physics lean of 45° (one vibration spike), the 52° of curve 75 passed the old
     * check. Read back from the saved track, the GPS course says ~6°: the curve is capped there,
     * old outings included, and what is stored does not change.
     */
    @Test
    fun aSavedCurveWithAPhysicsLeanInflatedByAYawSpikeIsBoundByTheGpsCourse() {
        val curve = saved(20, 9.3, lean = 52, physics = 45)
        val stored = outing(curve75, curve)
        assertEquals(52, stored.storedLean!!.curves.single().maxLean, "the stored physics lean alone lets it through")

        val json = Json { encodeDefaults = true }
        val text = json.encodeToString(OutingTrack.serializer(), stored)
        val read = json.decodeFromString(OutingTrack.serializer(), text)
        val shown = read.lean!!.curves.single()
        val gps = atan(65 / 3.6 * (29 * PI / 180 / 9.3) / LeanAnalysis.G) * 180 / PI // 5.7°
        assertTrue(abs(shown.physicsLean - gps) <= 2, "physics ${shown.physicsLean}°, the GPS course says ${gps.toInt()}°")
        assertEquals(LeanPlausibility.maxLean(shown.physicsLean), shown.maxLean)
        assertTrue(shown.maxLean <= 13, "${shown.maxLean}°")
        assertTrue(TrackCodec.decodeSeries(shown.leanSeries).all { abs(it) <= shown.maxLean })
        assertTrue(shown.lateral!! < 2.0, "lateral ${shown.lateral}")
        // Nothing past the band of the largest curve, and the lean along the track capped too.
        assertEquals(listOf(20, 10, 0, 0, 0), read.lean!!.bucketsS)
        // Stored as it was, and written back unchanged.
        assertEquals(stored, read)
        assertEquals(text, json.encodeToString(OutingTrack.serializer(), read))
    }

    /** Curve 142: "55° right" in a curve the GPS saw turn 35° to the left. Gone, whatever its stored physics lean. */
    @Test
    fun aSavedCurveOnTheOtherSideOfTheGpsTurnIsDropped() {
        val left = road(60, 40.0) { t -> if (t in 20.0..33.0) -35 * PI / 180 / 13 else 0.0 }
        val track = outing(left, saved(20, 13.0, lean = 55, physics = 50))
        assertEquals(1, track.storedLean!!.curves.size, "the stored physics lean is on the curve's side")
        assertTrue(track.lean!!.curves.isEmpty())
        assertTrue(LeanPlausibility.trackLean(track.storedLean.storedCurves.single(), left.points)!! < 0)
    }

    /** A track that cannot tell (a GPS gap in the curve, or no positions) leaves the stored physics lean. */
    @Test
    fun withoutAUsableTrackTheStoredPhysicsLeanIsUsed() {
        val gap = saved(20, 9.3, lean = 30, physics = 28).copy(gpsGapS = 6.0)
        assertEquals(null, LeanPlausibility.trackLean(gap, curve75.points))
        assertEquals(gap, LeanPlausibility.check(gap, curve75.points))
        val still = List(10) { TrackPoint(45.0, 9.0, it * 10, kmh = 60) }
        assertEquals(null, LeanPlausibility.trackLean(saved(20, 9.3, lean = 30, physics = 28), still))
    }

    /**
     * The live analysis: the same curve with a sensor lean that drifted to 40° and a gyroscope that
     * vibration makes spike to 2 rad/s now and then. The largest single sample would allow 75°; the
     * curve's physics lean comes out from the smoothed rate and the GPS course, and so does its lean.
     */
    @Test
    fun yawSpikesDoNotInflateThePhysicsLeanOfANewAnalysis() {
        val gps = GpsSpeed(curve75.fixes)
        val omega = 29 * PI / 180 / 9.3
        val times = LongArray(600) { t0 + it * 100L }
        fun inCurve(k: Int) = k in 200..293
        val yaw = FloatArray(times.size) { k -> ((if (inCurve(k)) omega else 0.0) + if (k % 17 == 0) 2.0 else 0.0).toFloat() }
        val lean = FloatArray(times.size) { k -> if (inCurve(k)) 40f else 0f }
        val speed = FloatArray(times.size) { (65 / 3.6).toFloat() }
        val s = LeanSeries(times, lean, speed, yaw)
        val peak = (200..293).maxOf { atan(speed[it] * yaw[it] / LeanAnalysis.G) * 180 / PI }
        assertTrue(peak > 70, "the single-sample peak: $peak°")

        val physics = LeanAnalysis.physicsLean(s, gps)
        LeanAnalysis.boundToPhysics(s, physics)
        val curves = LeanAnalysis.curves(s, physics, gps, curve75.fixes, t0)
        val c = curves.single()
        assertTrue(c.right)
        assertTrue(c.physicsLean in 4..8, "physics ${c.physicsLean}°")
        assertTrue(c.absLean <= LeanPlausibility.maxLean(c.physicsLean), "${c.maxLean}° with physics ${c.physicsLean}°")

        // Without the GPS course (a gap in the fixes) the median of the gyroscope still ignores the spikes.
        val gap = curve75.fixes.filter { it.timeMs < t0 + 18_000 || it.timeMs > t0 + 32_000 }
        val gyroOnly = LeanAnalysis.physicsLean(s, GpsSpeed(gap))
        val p = LeanPlausibility.tightest((200..293).map { gyroOnly[it] }, right = true)
        assertTrue(p in 4.0..8.0, "gyroscope only: $p°")
    }

    /**
     * A sensor lean that drifted to the other side of a turn: a right turn on the GPS and the
     * gyroscope, a "left lean" on the sensors. No curve.
     */
    @Test
    fun aNewCurveOnTheOtherSideOfTheTurnIsDropped() {
        val gps = GpsSpeed(curve75.fixes)
        val omega = 29 * PI / 180 / 9.3
        val times = LongArray(600) { t0 + it * 100L }
        val yaw = FloatArray(times.size) { k -> if (k in 200..293) omega.toFloat() else 0f }
        val lean = FloatArray(times.size) { k -> if (k in 200..293) -30f else 0f }
        val s = LeanSeries(times, lean, FloatArray(times.size) { (65 / 3.6).toFloat() }, yaw)
        val physics = LeanAnalysis.physicsLean(s, gps)
        LeanAnalysis.boundToPhysics(s, physics)
        assertTrue(LeanAnalysis.curves(s, physics, gps, curve75.fixes, t0).isEmpty())
    }

    /**
     * The long twisty stretch with a gyroscope error that shows only while riding (#455), saved and
     * read back: the physics lean from the GPS course of the simplified track matches the curves,
     * so the bound on read cuts none of them.
     */
    @Test
    fun aLongTwistyStretchSavedAndReadBackKeepsItsCurves() {
        val truth = RideSimulation.TWISTY_CURVES
        for (seed in 1..3) {
            val sim = RideSimulation.simulate(seed, vibration = 2.5, course = RideSimulation.twisty(), ridingRollBias = 0.02)
            val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
            val track = TrackRecorder.build(sim.fixes, "r", 1, 1_000_000, result)
            assertNotNull(track)
            val curves = track.lean!!.curves
            assertEquals(truth.map { it > 0 }, curves.map { it.right }, "seed $seed: ${curves.map { it.maxLean }}")
            curves.zip(truth).forEach { (c, want) ->
                assertTrue(abs(c.maxLean - want) <= 5, "seed $seed: lean ${c.maxLean}, expected $want")
                assertTrue(abs(c.physicsLean - want) <= 6, "seed $seed: physics from the track ${c.physicsLean}, expected $want")
            }
        }
    }
}
