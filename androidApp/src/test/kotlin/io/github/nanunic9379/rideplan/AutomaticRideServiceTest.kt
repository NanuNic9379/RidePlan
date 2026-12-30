package io.github.nanunic9379.rideplan

import android.Manifest
import android.app.Application
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.withOdometerCounting
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.Duration

/** The rides recorded without navigation (#391), with a fake GPS. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class AutomaticRideServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val location = context.getSystemService(LocationManager::class.java)
    private val store = ProfileStore(read = { null }, write = {}, now = System::currentTimeMillis)
    private val service by lazy { Robolectric.buildService(AutomaticRideService::class.java, Intent()) }

    @Before
    fun start() {
        shadowOf(context).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        shadowOf(location).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        RideDetectionRuntime.attach(store)
        RideDetectionRuntime.setConsented(context)
        RideDetectionRuntime.setEnabled(context, true)
        service.create().startCommand(0, 1)
    }

    @After
    fun stop() {
        RideDetectionRuntime.setEnabled(context, false)
        runCatching { service.destroy() }
    }

    /** Straight north at 72 km/h, a position every five seconds. */
    private fun ride(minutes: Int, from: Int = 0) {
        repeat(minutes * 12) { n ->
            val i = from + n
            ShadowLooper.idleMainLooper(5, java.util.concurrent.TimeUnit.SECONDS)
            shadowOf(location).simulateLocation(
                Location(LocationManager.GPS_PROVIDER).apply {
                    latitude = 45.0 + i * 0.0009
                    longitude = 9.0
                    speed = 20f
                    bearing = 0f
                    accuracy = 5f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                },
            )
            ShadowLooper.idleMainLooper()
        }
    }

    /** The saving works on other threads: wait for them, not for a fixed time. */
    private fun waitFor(what: () -> Boolean) {
        val end = System.nanoTime() + Duration.ofSeconds(20).toNanos()
        while (!what() && System.nanoTime() < end) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        assertTrue(what())
    }

    @Test
    fun aRideIsSavedWhenTheRecordingIsTurnedOffInTheMiddleOfIt() {
        ride(minutes = 6)
        assertTrue(store.data.rides.isEmpty())
        AutomaticRideService.stop(context)
        waitFor { store.data.rides.isNotEmpty() }
        assertEquals(1, store.data.rides.single().ridden.size)
        waitFor { shadowOf(service.get()).isStoppedBySelf }
    }

    @Test
    fun recordingTurnedOnDuringARideAndOffAgainKeepsIt() {
        store.update { it.saveBike(Bike(id = "b", name = "Tracer"), default = true).withOdometerCounting(true) }
        AutomaticRideService.stop(context)
        ride(minutes = 3)
        RideDetectionRuntime.setEnabled(context, true)
        AutomaticRideService.settingsChanged(context)
        ride(minutes = 3, from = 36)
        AutomaticRideService.stop(context)
        waitFor { store.data.rides.isNotEmpty() }
        assertTrue(AutomaticRideService.running)
    }

    @Test
    fun turnedOnAgainWhileSavingItGoesOn() {
        ride(minutes = 6)
        // The save cannot end before the recording is on again: with a fast one the service has already stopped, rightly.
        assertTrue(service.get().doneLock.tryLock())
        AutomaticRideService.stop(context)
        assertFalse(AutomaticRideService.running)
        RideDetectionRuntime.setEnabled(context, true)
        service.startCommand(0, 2)
        service.get().doneLock.unlock()
        waitFor { store.data.rides.isNotEmpty() }
        repeat(20) { ShadowLooper.idleMainLooper(); Thread.sleep(20) }
        assertTrue(AutomaticRideService.running)
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
    }
}
