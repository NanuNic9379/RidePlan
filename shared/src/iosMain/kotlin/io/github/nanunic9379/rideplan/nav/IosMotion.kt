package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.log.CoreMotionSample
import io.github.nanunic9379.rideplan.log.MotionSamples
import io.github.nanunic9379.rideplan.log.MotionSink
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSDate
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.timeIntervalSinceNow

/**
 * The iPhone's motion source for the riding statistics and the crash detection (#296): CoreMotion
 * device motion at [MotionSamples.RATE_HZ] Hz, pushed into a [MotionSink] on the main thread with
 * the same meaning as the Android sensors (see [CoreMotionSample] for the units, axes and signs).
 *
 * Not wired yet: the iPhone app has no [NavigationPlatform] so far. The future iOS platform
 * implements the motion part by delegating to one instance of this class:
 *
 * ```
 * private val motion = IosMotion()
 * override fun startMotion(into: MotionSink) = motion.start(into)
 * override fun stopMotion() = motion.stop()
 * ```
 *
 * and stamps its GPS fixes on the same clock with [uptimeMs] (for a `CLLocation`,
 * `uptimeMs(location.timestamp)`), as Android stamps both on elapsed realtime. Readings keep
 * arriving with the screen locked only while the app runs in the background (location updates
 * in the background mode); `NSMotionUsageDescription` in Info.plist explains the use to the rider.
 */
class IosMotion {
    private val manager = CMMotionManager()
    private var sink: MotionSink? = null

    /**
     * Starts the readings into [into]; false when the phone has no device motion (no gyroscope),
     * so the session records "no sensors". Starting again with the same sink is a no-op.
     */
    @OptIn(ExperimentalForeignApi::class)
    fun start(into: MotionSink): Boolean {
        sink?.let { return it === into }
        if (!manager.deviceMotionAvailable) return false
        sink = into
        manager.deviceMotionUpdateInterval = 1.0 / MotionSamples.RATE_HZ
        manager.startDeviceMotionUpdatesToQueue(NSOperationQueue.mainQueue) { motion, _ ->
            val target = sink
            if (motion != null && target != null) {
                val r = motion.rotationRate.useContents { doubleArrayOf(x, y, z) }
                val g = motion.gravity.useContents { doubleArrayOf(x, y, z) }
                val u = motion.userAcceleration.useContents { doubleArrayOf(x, y, z) }
                CoreMotionSample.push(target, motion.timestamp, r[0], r[1], r[2], g[0], g[1], g[2], u[0], u[1], u[2])
            }
        }
        return true
    }

    /** Stops the readings; safe to call when they were never started. */
    fun stop() {
        if (sink == null) return
        manager.stopDeviceMotionUpdates()
        sink = null
    }

    companion object {
        /** Now on the motion samples' clock (CoreMotion's uptime), milliseconds. */
        fun uptimeMs(): Long = CoreMotionSample.timeMs(NSProcessInfo.processInfo.systemUptime)

        /** A wall-clock [date] (such as `CLLocation.timestamp`) moved onto the motion samples' clock. */
        fun uptimeMs(date: NSDate): Long =
            CoreMotionSample.timeMs(NSProcessInfo.processInfo.systemUptime + date.timeIntervalSinceNow)
    }
}
