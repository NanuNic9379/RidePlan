package io.github.nanunic9379.rideplan.log

import kotlin.math.roundToLong

/**
 * Turns one CoreMotion `CMDeviceMotion` reading (iPhone, #296) into a [MotionSink] sample with the
 * same meaning as the Android one, so the lean analysis and the crash detection read both alike.
 *
 * - Axes: CoreMotion and Android use the same device axes (x to the right, y to the top of the
 *   screen, z out of the screen) and the same right-hand sign for rotations, so the rotation rate
 *   (rad/s) goes through unchanged.
 * - Acceleration: Android gives the specific force in m/s², +9.81 on z with the phone face up at
 *   rest. CoreMotion splits the reading into `gravity` and `userAcceleration`, in g, with the
 *   opposite sign (gravity is (0, 0, -1) face up). The specific force is therefore
 *   -(gravity + userAcceleration) × [STANDARD_GRAVITY].
 * - Time: CoreMotion stamps readings in seconds since boot (the uptime clock); the sample takes it
 *   in milliseconds. The GPS fixes must be stamped on that same clock (as Android stamps both on
 *   elapsed realtime), otherwise the lean analysis cannot pair motion with speed.
 *
 * Pure, so it is tested on every platform; the CoreMotion side lives in iosMain (`IosMotion`).
 */
object CoreMotionSample {
    /** m/s² per g, the value CoreMotion's g refers to. */
    const val STANDARD_GRAVITY = 9.80665

    /** Uptime seconds (CoreMotion timestamp) to the sample clock, nearest millisecond. */
    fun timeMs(uptimeSeconds: Double): Long = (uptimeSeconds * 1000.0).roundToLong()

    /** One axis of the specific force, m/s² with the Android sign, from CoreMotion's g. */
    fun specificForce(gravityG: Double, userAccelerationG: Double): Float =
        (-(gravityG + userAccelerationG) * STANDARD_GRAVITY).toFloat()

    /**
     * Pushes one reading into [into]. [rx]..[rz]: `rotationRate` (rad/s); [gx]..[gz]: `gravity`
     * (g); [ux]..[uz]: `userAcceleration` (g); [uptimeSeconds]: `timestamp`.
     */
    fun push(
        into: MotionSink,
        uptimeSeconds: Double,
        rx: Double, ry: Double, rz: Double,
        gx: Double, gy: Double, gz: Double,
        ux: Double, uy: Double, uz: Double,
    ) {
        if (!uptimeSeconds.isFinite()) return
        into.add(
            timeMs(uptimeSeconds),
            rx.toFloat(), ry.toFloat(), rz.toFloat(),
            specificForce(gx, ux), specificForce(gy, uy), specificForce(gz, uz),
        )
    }
}
