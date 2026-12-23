package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.profile.EmergencyContact
import io.github.nanunic9379.rideplan.profile.EmergencySettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Always-on ride and crash detection (#391): each switch on its own, battery care, restarts. */
class BackgroundDetectionTest {
    private val withContact = EmergencySettings(enabled = true, contacts = listOf(EmergencyContact("Ann", "+39123456")))

    @Test
    fun eachFeatureRunsOnItsOwn() {
        val crashOnly = DetectionPlan.of(rideDetection = false, crashDetection = true, emergency = withContact)
        assertTrue(crashOnly.running)
        assertTrue(crashOnly.detectCrashes)
        assertFalse(crashOnly.recordRides)
        assertTrue(crashOnly.needsSensors(leanStats = false))

        val ridesOnly = DetectionPlan.of(rideDetection = true, crashDetection = false, emergency = withContact)
        assertTrue(ridesOnly.running)
        assertFalse(ridesOnly.detectCrashes)
        assertFalse(ridesOnly.needsSensors(leanStats = false))
        assertTrue(ridesOnly.needsSensors(leanStats = true))

        assertFalse(DetectionPlan.of(rideDetection = false, crashDetection = false, emergency = withContact).running)
    }

    @Test
    fun crashWatchingNeedsSomeoneToWarn() {
        assertFalse(DetectionPlan.of(false, true, EmergencySettings(enabled = true)).running)
        assertFalse(DetectionPlan.of(false, true, withContact.copy(enabled = false)).running)
        // Stats keep running when the crash alert is turned off.
        assertEquals(DetectionPlan(recordRides = true, detectCrashes = false), DetectionPlan.of(true, true, withContact.copy(enabled = false)))
    }

    @Test
    fun navigationTakesOverSoCrashesAreNeverDetectedTwice() {
        val both = DetectionPlan(recordRides = true, detectCrashes = true)
        assertEquals(DetectionPlan.OFF, both.whileNavigating(true))
        assertEquals(both, both.whileNavigating(false))
    }

    @Test
    fun crashWatchingAloneRestsTheSensorsSooner() {
        assertEquals(DetectionPlan.RIDE_END_AFTER_MS, DetectionPlan(true, true).restAfterMs)
        assertEquals(DetectionPlan.SENSORS_REST_AFTER_MS, DetectionPlan(false, true).restAfterMs)
        assertTrue(DetectionPlan.SENSORS_REST_AFTER_MS < DetectionPlan.RIDE_END_AFTER_MS)
    }

    @Test
    fun listensSlowlyWhileStillAndRampsUpOnMovement() {
        val p = DetectionPower()
        assertEquals(SensingMode.ALERT, p.start(0))
        assertEquals(DetectionPower.ALERT_FIX_MS, p.fixIntervalMs)
        // Walking speed does not keep it alert.
        p.onSpeed(60_000, 1.5)
        assertEquals(SensingMode.ALERT, p.onTick(DetectionPower.IDLE_AFTER_MS - 1, busy = false))
        assertEquals(SensingMode.IDLE, p.onTick(DetectionPower.IDLE_AFTER_MS, busy = false))
        assertEquals(DetectionPower.IDLE_FIX_MS, p.fixIntervalMs)
        // A fix at riding speed wakes it up.
        assertEquals(SensingMode.ALERT, p.onSpeed(400_000, 12.0))
        assertEquals(SensingMode.ALERT, p.onTick(400_000 + DetectionPower.IDLE_AFTER_MS - 1, busy = false))
        assertEquals(SensingMode.IDLE, p.onTick(400_000 + DetectionPower.IDLE_AFTER_MS, busy = false))
        // So does the significant-motion trigger.
        assertEquals(SensingMode.ALERT, p.onMotionTrigger(900_000))
    }

    @Test
    fun idleDropsGpsOnlyWhereTheMotionSensorWakesIt() {
        val withSensor = DetectionPower(hasMotionTrigger = true)
        val without = DetectionPower()
        withSensor.start(0)
        without.start(0)
        assertTrue(withSensor.usesGps)
        assertTrue(without.usesGps)
        withSensor.onTick(DetectionPower.IDLE_AFTER_MS, busy = false)
        without.onTick(DetectionPower.IDLE_AFTER_MS, busy = false)
        assertFalse(withSensor.usesGps)
        // No sensor: the 60 s GPS fallback stays, or a ride could never start.
        assertTrue(without.usesGps)
        // The sensor firing, or a passive fix at riding speed, brings GPS back.
        withSensor.onMotionTrigger(500_000)
        assertTrue(withSensor.usesGps)
        withSensor.onTick(500_000 + DetectionPower.IDLE_AFTER_MS, busy = false)
        assertFalse(withSensor.usesGps)
        withSensor.onSpeed(900_000, 12.0)
        assertTrue(withSensor.usesGps)
    }

    @Test
    fun neverSlowsDownDuringARideOrACrashAlert() {
        val p = DetectionPower()
        p.start(0)
        assertEquals(SensingMode.ALERT, p.onTick(DetectionPower.IDLE_AFTER_MS * 5, busy = true))
        // Counted from the last busy tick.
        assertEquals(SensingMode.ALERT, p.onTick(DetectionPower.IDLE_AFTER_MS * 5 + 1_000, busy = false))
    }

    @Test
    fun restartAfterBootFollowsAndroidRules() {
        assertEquals(DetectionRestart.NOTHING, BackgroundRestart.decide(running = false, location = true, backgroundLocation = true, sdk = 36))
        assertEquals(DetectionRestart.OPEN_APP, BackgroundRestart.decide(running = true, location = false, backgroundLocation = false, sdk = 36))
        assertEquals(DetectionRestart.START, BackgroundRestart.decide(running = true, location = true, backgroundLocation = true, sdk = 34))
        // Android 14+: a location service from BOOT_COMPLETED without "all the time" would throw.
        assertEquals(DetectionRestart.TAP_TO_RESUME, BackgroundRestart.decide(running = true, location = true, backgroundLocation = false, sdk = 34))
        // Android 11-13: it would start without location; ask for the tap there too.
        assertEquals(DetectionRestart.TAP_TO_RESUME, BackgroundRestart.decide(running = true, location = true, backgroundLocation = false, sdk = 30))
        // Before Android 11 a background start still gets location.
        assertEquals(DetectionRestart.START, BackgroundRestart.decide(running = true, location = true, backgroundLocation = false, sdk = 29))
    }

    @Test
    fun noticeSaysTheMostImportantMissingPiece() {
        assertNull(DetectionNotice.of(running = false, location = false, notifications = false, backgroundLocation = false, sdk = 36))
        assertEquals(DetectionNotice.LOCATION, DetectionNotice.of(true, location = false, notifications = false, backgroundLocation = false, sdk = 36))
        assertEquals(DetectionNotice.NOTIFICATIONS, DetectionNotice.of(true, location = true, notifications = false, backgroundLocation = true, sdk = 36))
        assertEquals(DetectionNotice.RESTART_NEEDS_TAP, DetectionNotice.of(true, location = true, notifications = true, backgroundLocation = false, sdk = 36))
        assertNull(DetectionNotice.of(true, location = true, notifications = true, backgroundLocation = true, sdk = 36))
        assertNull(DetectionNotice.of(true, location = true, notifications = true, backgroundLocation = false, sdk = 29))
    }
}
