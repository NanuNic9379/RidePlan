package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.cockpit.CockpitInput
import io.github.nanunic9379.rideplan.cockpit.CockpitSnapshotProvider
import io.github.nanunic9379.rideplan.cockpit.NavInput
import io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile
import io.github.nanunic9379.rideplan.nav.NavUpdate
import io.github.nanunic9379.rideplan.nav.NowPlayingInfo
import io.github.nanunic9379.rideplan.nav.PlacedManeuver
import io.github.nanunic9379.rideplan.nav.RideDisplayLayer
import io.github.nanunic9379.rideplan.nav.RideMusicBubble
import io.github.nanunic9379.rideplan.nav.RideZones
import io.github.nanunic9379.rideplan.nav.rideZone
import io.github.nanunic9379.rideplan.nav.StopMark
import io.github.nanunic9379.rideplan.nav.TurnBanner
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Ride Display in landscape (design 844 x 390), on a landscape phone window. */
abstract class RideDisplayLandscapeCases {
    protected abstract val lang: String

    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    @Test
    fun landscape() {
        val turn = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")
        val update = NavUpdate(
            position = LatLon(45.0, 9.0), onRoute = true, offRoute = false, offsetM = 0.0, alongM = 1000.0, remainingM = 18_000.0,
            remainingSeconds = 2880.0, next = PlacedManeuver(1, turn, 1300.0), distanceToNextM = 300.0, then = null,
            speedMps = 62 / 3.6, speedLimitKmh = 70, bearing = 0.0, announcements = emptyList(), reroute = false, finished = false, lastArrival = null,
        )
        val stop = StopMark(1, Stop("Bar Alpina", LatLon(45.1, 9.0)), 8000.0, arrival = true, finish = false)
        val nav = NavInput(update = update, fixAgeMs = 0L, nextStop = stop, nextStopSeconds = 420.0, pauseMinutes = 0, rangeLeftKm = 140.0, paused = false)
        val snapshot = CockpitSnapshotProvider.build(CockpitInput(10_000L, nav))
        var open by mutableStateOf(false)
        composeRule.setContent {
            RidePlanTheme(dark = true) {
                val zones = remember { RideZones() }
                Box(Modifier.fillMaxSize().background(Color(0xFF111111))) {
                    var bannerPx by remember { mutableStateOf(0) }
                    val bannerBottom = with(LocalDensity.current) { bannerPx.toDp() }
                    Box(Modifier.fillMaxWidth().padding(8.dp).onSizeChanged { bannerPx = it.height }.rideZone(zones, "banner")) { TurnBanner(TurnSign.RIGHT, "300 m", "Turn right", then = null, street = "Via Roma", compact = true) }
                    Box(Modifier.fillMaxSize().padding(8.dp)) {
                        androidx.compose.runtime.key(open) {
                            RideMusicBubble(
                                NowPlayingInfo("Heart of Gold", "Neil Young", isPlaying = true), spin = false, onToggle = {}, onNext = {}, onHide = {},
                                zones = zones, initiallyOpen = open,
                            )
                        }
                        RideDisplayLayer(snapshot, RideDisplayProfile.TOURING, landscape = true, gpsLost = false, height = 395.dp, onChange = {}, onMenu = {}, onGroup = {}, onRecenter = null, onReport = {}, topInset = bannerBottom, zones = zones)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/ride-display-landscape-$lang.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f)))
        // The open bar, 340 dp wide in landscape (#836).
        open = true
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/ride-display-landscape-music-bar-$lang.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f)))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w891dp-h411dp-xxhdpi")
class EnglishRideDisplayLandscapeTest : RideDisplayLandscapeCases() {
    override val lang = "en"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w891dp-h411dp-xxhdpi")
class GermanRideDisplayLandscapeTest : RideDisplayLandscapeCases() {
    override val lang = "de"
}
