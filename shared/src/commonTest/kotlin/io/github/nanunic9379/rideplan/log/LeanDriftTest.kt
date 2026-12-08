package io.github.nanunic9379.rideplan.log

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The lean of a long twisty stretch must not drift (#455). On a real ride (a V7 Stone, phone on
 * the handlebar) the lean came out 2–3 times what speed and turn rate allow, up to 55°, some curves
 * on the wrong side. Here: [RideSimulation.twisty], ten curves one into the next for 95 s, strong
 * engine vibration and a gyroscope error around the roll axis that shows only while riding, so it
 * cannot be learned at a standstill.
 */
class LeanDriftTest {
    private val truth = RideSimulation.TWISTY_CURVES

    private fun ride(seed: Int, gentleStart: Boolean = false, rollBias: Double = 0.02) = RideSimulation.simulate(
        seed, vibration = 2.5, course = RideSimulation.twisty(gentleStart), ridingRollBias = rollBias,
    )

    private fun check(seed: Int, gentleStart: Boolean, tolerance: Int) {
        val sim = ride(seed, gentleStart)
        val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
        val lean = result.summary
        assertEquals(LeanStatus.OK, lean.status, "seed $seed")
        assertEquals(!gentleStart, result.sensor?.forward, "seed $seed: forward axis")
        val got = lean.curves.map { it.maxLean }
        assertEquals(truth.map { it > 0 }, lean.curves.map { it.right }, "seed $seed: sides of $got, expected $truth")
        lean.curves.zip(truth).forEach { (c, want) ->
            assertTrue(abs(c.maxLean - want) <= tolerance, "seed $seed: lean $got, expected $truth")
            // Never far above what speed and turn rate allow, never on the other side.
            assertTrue(c.absLean <= LeanPlausibility.maxLean(c.physicsLean), "seed $seed: ${c.maxLean}° with physics ${c.physicsLean}°")
            assertEquals(c.right, c.physicsLean > 0)
        }
        // No time in the 40°+ band: no curve went past 35°.
        assertEquals(0, lean.bucketsS[4], "seed $seed: ${lean.bucketsS}")
    }

    /**
     * Before #455 this ride gave curves up to 9° off with no hidden error at all (the vibration kept
     * the accelerometer correction off) and far worse with it. The tolerance is the noise of the
     * peak of a series shaken 2.5 times as hard as in [LeanAnalysisTest], not drift.
     */
    @Test
    fun aLongTwistyStretchDoesNotDrift() {
        for (seed in 1..3) check(seed, gentleStart = false, tolerance = 5)
    }

    /**
     * Without a forward axis (no hard speeding up or braking) the lean was the whole tilt between
     * the bike's axis and the vertical, pitch and drift included, always on the side of the turn:
     * every drift made every curve larger. The bound to physics keeps it close.
     */
    @Test
    fun withoutAForwardAxisTheLeanStaysCloseToPhysics() {
        for (seed in 1..3) check(seed, gentleStart = true, tolerance = 7)
    }

    private fun saved(t: Int, lean: Int, physics: Int, mean: Int = abs(lean) * 2 / 3) = CurveStat(
        t = t, durS = 10.0, lat = 45.0, lon = 9.0, right = lean > 0, maxLean = lean, meanLean = mean,
        physicsLean = physics, entryKmh = 60, apexKmh = 50, exitKmh = 60, brake = 1.0, brakeAt = null,
        trailBraking = false, reopenS = null, corrections = 0,
        leanSeries = TrackCodec.encodeInts(listOf(0, lean / 2, lean, lean / 2, 0)), kmhSeries = TrackCodec.encodeInts(List(5) { 50 }),
    )

    /**
     * Outings saved before the fix (#455): the raw sensor data is gone, but each curve kept its
     * physics lean. Read back, nothing is above what it allows and wrong-side curves are gone, in
     * every figure built on them; what is stored does not change.
     */
    @Test
    fun anOutingSavedBeforeTheFixIsCorrectedWhenRead() {
        val sane = saved(10, 30, 28)
        val overestimated = saved(100, 52, 10) // curve 75 of the issue: 52° where the GPS says ~6–10°
        val wrongSide = saved(200, 55, -2) // curve 142: "55° right" in a curve to the left
        val slow = saved(300, -43, -3) // curve 141: 43° at 16 km/h
        val stored = LeanSummary(LeanStatus.OK, listOf(sane, overestimated, wrongSide, slow), listOf(100, 60, 30, 20, 40))
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val text = json.encodeToString(LeanSummary.serializer(), stored)
        val lean = json.decodeFromString(LeanSummary.serializer(), text)

        assertEquals(listOf(30, 16), lean.curves.map { it.maxLean })
        val capped = lean.curves[1]
        assertEquals(LeanPlausibility.maxLean(10), capped.maxLean)
        assertTrue(capped.meanLean <= capped.maxLean)
        assertTrue(TrackCodec.decodeSeries(capped.leanSeries).all { abs(it) <= capped.maxLean })
        assertEquals(sane, lean.curves[0], "a plausible curve is left as it is")
        assertTrue(lean.left.isEmpty())
        // No time past the largest curve (30°): the 40°+ seconds go to 30–40°.
        assertEquals(listOf(100, 60, 30, 60, 0), lean.bucketsS)
        // The stored data is untouched, and written back unchanged.
        assertEquals(stored, lean)
        assertEquals(text, json.encodeToString(LeanSummary.serializer(), lean))
        // Read again, the result is the same: the check does nothing to a checked curve.
        assertEquals(lean.curves, lean.curves.mapNotNull(LeanPlausibility::check))
    }

    @Test
    fun theLeanAlongTheTrackOfASavedOutingIsCappedCurveByCurve() {
        val stored = LeanSummary(
            LeanStatus.OK, listOf(saved(10, 30, 28), saved(100, 52, 10)),
            leanAt = TrackCodec.encodeInts(listOf(29, 52, 35, 20, 25)),
        )
        val points = listOf(
            TrackPoint(45.0, 9.0, 15, kmh = 60), // in the plausible curve
            TrackPoint(45.0, 9.0, 105, kmh = 60), // in the capped one
            TrackPoint(45.0, 9.0, 150, kmh = 60), // on the road between curves
            TrackPoint(45.0, 9.0, 160, kmh = 10), // slow, in a car park
            TrackPoint(45.0, 9.0, 170, kmh = 10),
        )
        assertEquals(listOf(29, 16, 10, 20, 25), stored.leanPoints(points))
        assertEquals(listOf(29, 52, 35, 20, 25), stored.leanPoints(), "without the points: as stored")
    }

    /** The same course without the hidden gyroscope error: the same accuracy (before #455: up to 9° off). */
    @Test
    fun aTwistyStretchWithoutTheHiddenErrorIsAsClose() {
        for (seed in 1..3) {
            val sim = ride(seed, rollBias = 0.0)
            val lean = LeanAnalysis.analyze(sim.samples, sim.fixes).summary
            assertEquals(truth.map { it > 0 }, lean.curves.map { it.right }, "seed $seed")
            lean.curves.zip(truth).forEach { (c, want) -> assertTrue(abs(c.maxLean - want) <= 5, "seed $seed: ${c.maxLean} vs $want") }
        }
    }
}
