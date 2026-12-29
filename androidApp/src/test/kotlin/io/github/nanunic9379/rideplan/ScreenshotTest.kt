package io.github.nanunic9379.rideplan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.cockpit.CockpitInput
import io.github.nanunic9379.rideplan.cockpit.CockpitSnapshotProvider
import io.github.nanunic9379.rideplan.cockpit.NavInput
import io.github.nanunic9379.rideplan.cockpit.RideDisplayItem
import io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile
import io.github.nanunic9379.rideplan.cockpit.RideLayouts
import io.github.nanunic9379.rideplan.cockpit.RideSize
import io.github.nanunic9379.rideplan.cockpit.RideSlot
import io.github.nanunic9379.rideplan.live.FollowConfirmPreview
import io.github.nanunic9379.rideplan.live.FriendView
import io.github.nanunic9379.rideplan.nav.NavUpdate
import io.github.nanunic9379.rideplan.nav.PlacedManeuver
import io.github.nanunic9379.rideplan.nav.RideDisplayLayer
import io.github.nanunic9379.rideplan.nav.RideGroupPanelBody
import io.github.nanunic9379.rideplan.nav.FriendEdgeIndicators
import io.github.nanunic9379.rideplan.nav.RideMusicBubble
import io.github.nanunic9379.rideplan.nav.RideZones
import io.github.nanunic9379.rideplan.nav.rideZone
import io.github.nanunic9379.rideplan.nav.StopMark
import io.github.nanunic9379.rideplan.nav.TurnBanner
import io.github.nanunic9379.rideplan.nav.NowPlayingInfo
import androidx.compose.foundation.layout.fillMaxSize
import io.github.nanunic9379.rideplan.route.Maneuver
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.nav.CheapFuelHintPreview
import io.github.nanunic9379.rideplan.nav.RideDisplayCheapFuelPreview
import io.github.nanunic9379.rideplan.nav.PlannedFuelHintPreview
import io.github.nanunic9379.rideplan.nav.RideDisplayPlannedFuelPreview
import io.github.nanunic9379.rideplan.ride.RidePlanCardPreview
import io.github.nanunic9379.rideplan.ride.RidePlanFuelOnlyPreview
import io.github.nanunic9379.rideplan.ride.RidePlanDaysPreview
import io.github.nanunic9379.rideplan.ride.RidePlanDayByDayPreview
import io.github.nanunic9379.rideplan.ride.RidePlanSheetPreview
import io.github.nanunic9379.rideplan.ride.FuelStopDetailPreview
import io.github.nanunic9379.rideplan.ride.CheapFuelNoDataPreview
import io.github.nanunic9379.rideplan.ride.CheapFuelOldPreview
import io.github.nanunic9379.rideplan.ride.CheapFuelSheetPreview
import io.github.nanunic9379.rideplan.ride.FuelPriceDetailPreview
import io.github.nanunic9379.rideplan.ride.PlanDraft
import io.github.nanunic9379.rideplan.ride.PlanTopBar
import io.github.nanunic9379.rideplan.ride.RideKnowPreview
import io.github.nanunic9379.rideplan.ride.RideOptionsPreview
import io.github.nanunic9379.rideplan.ride.RideSheetSummaryPreview
import io.github.nanunic9379.rideplan.ride.RoadConditionListPreview
import io.github.nanunic9379.rideplan.ride.RoadConditionOtherReportDetailPreview
import io.github.nanunic9379.rideplan.ride.RoadConditionReportDetailPreview
import io.github.nanunic9379.rideplan.ride.RoadConditionUnpavedDetailPreview
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.NicknameNote
import io.github.nanunic9379.rideplan.ride.RideCredit
import io.github.nanunic9379.rideplan.ride.RideDetails
import io.github.nanunic9379.rideplan.ride.RiderRef
import io.github.nanunic9379.rideplan.ride.ShareIdentity
import io.github.nanunic9379.rideplan.personal.RideDetailsCard
import io.github.nanunic9379.rideplan.ride.SharePreview
import io.github.nanunic9379.rideplan.ride.SharePreviewText
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.AreasDownloadPreview
import io.github.nanunic9379.rideplan.personal.GarageMaintenancePreview
import io.github.nanunic9379.rideplan.personal.RoadReportDataPreview
import io.github.nanunic9379.rideplan.personal.ColdHintPreview
import io.github.nanunic9379.rideplan.personal.RideFixPreview
import io.github.nanunic9379.rideplan.personal.RideFixShorterPreview
import io.github.nanunic9379.rideplan.personal.RideTimelinePreview
import io.github.nanunic9379.rideplan.personal.RideWarningsPreview
import io.github.nanunic9379.rideplan.personal.WarnPreviewCase
import io.github.nanunic9379.rideplan.personal.WarningThresholdsPreview
import io.github.nanunic9379.rideplan.personal.RoadReportExportPreview
import io.github.nanunic9379.rideplan.personal.RoadReportImportPreview
import io.github.nanunic9379.rideplan.personal.RoadReportWrongFilePreview
import io.github.nanunic9379.rideplan.personal.MaintenanceAddPreview
import io.github.nanunic9379.rideplan.personal.MaintenanceListPreview
import io.github.nanunic9379.rideplan.route.RoadDataStatesPreview
import io.github.nanunic9379.rideplan.ride.GroupLinkRenewalPreview
import io.github.nanunic9379.rideplan.personal.RidesSortSheetPreview
import io.github.nanunic9379.rideplan.personal.RidesToolsCase
import io.github.nanunic9379.rideplan.personal.RidesToolsPreview
import io.github.nanunic9379.rideplan.ride.HomePlacesPreview
import io.github.nanunic9379.rideplan.ride.QuickTripPreview
import io.github.nanunic9379.rideplan.ride.QuickTripPreviewState
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.social.HiddenContentPreview
import io.github.nanunic9379.rideplan.social.ModerationReportPreview
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import io.github.nanunic9379.rideplan.personal.StoreUpdatesSection
import io.github.nanunic9379.rideplan.personal.UpdateCheck
import io.github.nanunic9379.rideplan.personal.UpdatesSection
import io.github.nanunic9379.rideplan.update.UpdateBanner
import io.github.nanunic9379.rideplan.update.UpdateChannel
import io.github.nanunic9379.rideplan.update.UpdateError
import io.github.nanunic9379.rideplan.update.UpdateUi
import android.content.ComponentName
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshots of the screens that render without a map or GPS (#188): light and dark, font scale 1
 * and 2. A layout change fails `verifyRoborazziGithubDebug` until the new PNGs are recorded with
 * `recordRoborazziGithubDebug` and reviewed in the PR. Subclasses run the same cases per language.
 */
abstract class ScreenshotCases {
    protected abstract val lang: String

    private val composeRule = createComposeRule()

    // The activity createComposeRule launches is not in the app manifest (and ui-test-manifest is not
    // merged into unit tests), so register it before the rule starts.
    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() { override fun before() = registerComposeActivity() }).around(composeRule)

    @Test
    fun turnBanner() = variants("turn-banner") {
        TurnBanner(TurnSign.RIGHT, "350 m", "Turn right onto Via Roma", then = null)
    }

    /** The Ride Display on a phone-sized dark "map": the banner, the chips, the music bubble (design "Ride Display esploso"). */
    @Test
    fun rideDisplay() {
        val turn = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")
        val update = NavUpdate(
            position = LatLon(45.0, 9.0), onRoute = true, offRoute = false, offsetM = 0.0, alongM = 1000.0, remainingM = 18_000.0,
            remainingSeconds = 2880.0, next = PlacedManeuver(1, turn, 1300.0), distanceToNextM = 300.0, then = null,
            speedMps = 62 / 3.6, speedLimitKmh = 70, bearing = 0.0, announcements = emptyList(), reroute = false, finished = false, lastArrival = null,
        )
        val stop = StopMark(1, Stop("Bar Alpina", LatLon(45.1, 9.0)), 8000.0, arrival = true, finish = false)
        val nav = NavInput(update = update, fixAgeMs = 0L, nextStop = stop, nextStopSeconds = 420.0, pauseMinutes = 0, rangeLeftKm = 140.0, paused = false)
        fun rider(id: String, name: String, gap: Double, speed: Int?, stale: Boolean = false) =
            FriendView(id, name, LatLon(45.0, 9.0), speed, stopped = false, ageMs = if (stale) 180_000L else 1_000L, stale = stale, straightM = kotlin.math.abs(gap), gapM = gap)
        val friends = listOf(rider("m", "Marco", 1200.0, 82), rider("g", "Giulia", 800.0, 76), rider("l", "Luca", 300.0, null, stale = true), rider("s", "Sara", -2400.0, 70))
        val touring = CockpitSnapshotProvider.build(CockpitInput(10_000L, nav))
        val group = CockpitSnapshotProvider.build(CockpitInput(10_000L, nav, friends = friends))
        var profile by mutableStateOf(RideDisplayProfile.TOURING)
        composeRule.setContent {
            RidePlanTheme(dark = true) {
                val w = 411.dp
                val h = 891.dp
                val zones = remember { RideZones() }
                Box(Modifier.size(w, h).background(Color(0xFF111111))) {
                    Box(Modifier.fillMaxWidth().padding(8.dp).rideZone(zones, "banner")) { TurnBanner(TurnSign.RIGHT, "300 m", "Turn right", then = null, street = "Via Roma", compact = false) }
                    Box(Modifier.fillMaxSize().padding(8.dp)) {
                        RideMusicBubble(
                            NowPlayingInfo("Song", "Artist", isPlaying = true), spin = false, onToggle = {}, onNext = {}, onHide = {},
                            zones = zones,
                        )
                        RideDisplayLayer(
                            if (profile == RideDisplayProfile.GROUP) group else touring, profile, landscape = false, gpsLost = false, height = h - 16.dp,
                            onChange = {}, onMenu = {}, onGroup = {}, onRecenter = null, onReport = {}, zones = zones,
                        )
                        if (profile == RideDisplayProfile.GROUP) FriendEdgeIndicators(
                            friends = friends.filter { it.id == "s" },
                            project = { androidx.compose.ui.unit.DpOffset(520.dp, 560.dp) },
                            width = w - 16.dp, height = h - 16.dp, topInset = 120.dp, bottomInset = 80.dp, onShow = {},
                        )
                    }
                }
            }
        }
        for ((name, p) in listOf("touring" to RideDisplayProfile.TOURING, "group" to RideDisplayProfile.GROUP)) {
            profile = p
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage("src/test/screenshots/ride-display-$name-$lang.png", TOLERANCE)
        }
    }

    /**
     * The open music bar of the Ride Display (#836): 64 dp high, the cover at its start end with the
     * disc centred in the ring, the title and artist on one line, play and next 56 dp wide. First at
     * the default spot under the banner, then low on the end side where the cover is at the right end
     * and the bar grows leftwards (paused: grey ring and a play sign).
     */
    @Test
    fun rideDisplayMusicBar() {
        val turn = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")
        val update = NavUpdate(
            position = LatLon(45.0, 9.0), onRoute = true, offRoute = false, offsetM = 0.0, alongM = 1000.0, remainingM = 18_000.0,
            remainingSeconds = 2880.0, next = PlacedManeuver(1, turn, 1300.0), distanceToNextM = 300.0, then = null,
            speedMps = 62 / 3.6, speedLimitKmh = 70, bearing = 0.0, announcements = emptyList(), reroute = false, finished = false, lastArrival = null,
        )
        val stop = StopMark(1, Stop("Bar Alpina", LatLon(45.1, 9.0)), 8000.0, arrival = true, finish = false)
        val nav = NavInput(update = update, fixAgeMs = 0L, nextStop = stop, nextStopSeconds = 420.0, pauseMinutes = 0, rangeLeftKm = 140.0, paused = false)
        val touring = CockpitSnapshotProvider.build(CockpitInput(10_000L, nav))
        var saved by mutableStateOf("")
        var playing by mutableStateOf(true)
        composeRule.setContent {
            RidePlanTheme(dark = true) {
                val h = 891.dp
                val zones = remember { RideZones() }
                androidx.compose.runtime.key(saved) {
                    Box(Modifier.size(411.dp, h).background(Color(0xFF111111))) {
                        Box(Modifier.fillMaxWidth().padding(8.dp).rideZone(zones, "banner")) { TurnBanner(TurnSign.RIGHT, "300 m", "Turn right", then = null, street = "Via Roma", compact = false) }
                        Box(Modifier.fillMaxSize().padding(8.dp)) {
                            RideMusicBubble(
                                NowPlayingInfo("Nightcall", "Kavinsky", isPlaying = playing), spin = false, onToggle = {}, onNext = {}, onHide = {},
                                zones = zones, savedDock = saved, initiallyOpen = true,
                            )
                            RideDisplayLayer(touring, RideDisplayProfile.TOURING, landscape = false, gpsLost = false, height = h - 16.dp, onChange = {}, onMenu = {}, onGroup = {}, onRecenter = null, onReport = {}, zones = zones)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/ride-display-music-bar-top-$lang.png", TOLERANCE)
        saved = "0.890:0.570"
        playing = false
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/ride-display-music-bar-end-$lang.png", TOLERANCE)
    }

    /** A rider's own copy of Touring (#641): a compact stop, the limit sign, an extended speed that takes the arrival slot. */
    @Test
    fun rideDisplayCustomLayout() {
        val turn = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")
        val update = NavUpdate(
            position = LatLon(45.0, 9.0), onRoute = true, offRoute = false, offsetM = 0.0, alongM = 1000.0, remainingM = 18_000.0,
            remainingSeconds = 2880.0, next = PlacedManeuver(1, turn, 1300.0), distanceToNextM = 300.0, then = null,
            speedMps = 62 / 3.6, speedLimitKmh = 70, bearing = 0.0, announcements = emptyList(), reroute = false, finished = false, lastArrival = null,
        )
        val stop = StopMark(1, Stop("Bar Alpina", LatLon(45.1, 9.0)), 8000.0, arrival = true, finish = false)
        val nav = NavInput(update = update, fixAgeMs = 0L, nextStop = stop, nextStopSeconds = 420.0, pauseMinutes = 0, rangeLeftKm = 140.0, paused = false)
        val snapshot = CockpitSnapshotProvider.build(CockpitInput(10_000L, nav))
        var layout = RideLayouts.default(RideDisplayProfile.TOURING)
        layout = RideLayouts.resize(layout, RideSlot.TOP_START, RideSize.COMPACT)
        layout = RideLayouts.place(layout, RideSlot.TOP_END, RideDisplayItem.SPEED_LIMIT)
        layout = RideLayouts.resize(layout, RideSlot.BOTTOM_START, RideSize.EXTENDED)
        composeRule.setContent {
            RidePlanTheme(dark = true) {
                val h = 891.dp
                Box(Modifier.size(411.dp, h).background(Color(0xFF111111))) {
                    Box(Modifier.fillMaxWidth().padding(8.dp)) { TurnBanner(TurnSign.RIGHT, "300 m", "Turn right", then = null, street = "Via Roma", compact = false) }
                    Box(Modifier.fillMaxSize().padding(8.dp)) {
                        RideDisplayLayer(
                            snapshot, RideDisplayProfile.TOURING, landscape = false, gpsLost = false, height = h - 16.dp,
                            onChange = {}, onMenu = {}, onGroup = {}, onRecenter = null, onReport = {}, layout = layout,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/ride-display-custom-$lang.png", TOLERANCE)
    }

    /** The group panel of the Ride Display: leader star, behind, faded and dashed row for a rider with no news. */
    @Test
    fun rideDisplayGroupPanel() {
        fun rider(id: String, name: String, gap: Double, speed: Int?, stale: Boolean = false) =
            FriendView(id, name, LatLon(45.0, 9.0), speed, stopped = false, ageMs = if (stale) 180_000L else 1_000L, stale = stale, straightM = kotlin.math.abs(gap), gapM = gap)
        val friends = listOf(rider("m", "Marco", 1200.0, 82), rider("g", "Giulia", 800.0, 76), rider("l", "Luca", 300.0, null, stale = true), rider("s", "Sara", -2400.0, 70))
        composeRule.setContent {
            RidePlanTheme(dark = true) {
                Box(Modifier.size(411.dp, 560.dp).background(Color(0xFF1C1A17))) {
                    RideGroupPanelBody(friends, io.github.nanunic9379.rideplan.cockpit.GroupInfo(friends.map { io.github.nanunic9379.rideplan.cockpit.GroupRiderInfo(it.id, it.nickname, it.gapM, it.ageMs, it.stale, it.stopped) }, behindM = 1000.0), showSpeeds = true, onShow = {}, onGroupMenu = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/ride-display-group-panel-$lang.png", TOLERANCE)
    }

    // Road condition reports (#732, #733, #735).
    @Test
    fun reportPicker() = variants("report-picker") { io.github.nanunic9379.rideplan.nav.ReportPickerPreview() }

    @Test
    fun reportToast() = variants("report-toast") { io.github.nanunic9379.rideplan.nav.ReportToastPreview() }

    @Test
    fun finishReports() = variants("report-finish") { io.github.nanunic9379.rideplan.nav.FinishReportsPreview() }

    @Test
    fun roadConditionWarning() = variants("road-condition-warning") { io.github.nanunic9379.rideplan.nav.RoadConditionWarningPreview() }

    @Test
    fun updateBanner() = variants("update-banner") {
        UpdateBanner(UpdateUi.Available("1.2.3"), onUpdate = {}, onOpenSettings = {}, onDismiss = {})
    }

    // Stable and Beta update channels (#183).
    @Test
    fun updateBannerBeta() = variants("update-banner-beta") {
        UpdateBanner(
            UpdateUi.Available("0.1.343", "Fuel stops now show their price age.", UpdateChannel.BETA, "v0.1.343"),
            onUpdate = {}, onOpenSettings = {}, onDismiss = {},
        )
    }

    @Test
    fun updateBannerSignature() = variants("update-banner-signature") {
        UpdateBanner(UpdateUi.Failed(UpdateError.SIGNATURE_CONFLICT), onUpdate = {}, onOpenSettings = {}, onDismiss = {})
    }

    private fun updatesSection(
        channel: UpdateChannel,
        status: UpdateCheck,
        available: String? = null,
        lastCheckedMs: Long? = null,
        failureDetail: String? = null,
        expanded: Boolean = false,
        stableName: String? = null,
    ) = @Composable {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            UpdatesSection(
                channel = channel, status = status, available = available, installedVersionCode = 343, latestStableVersionCode = 340,
                onChannel = {}, onCheck = {}, autoCheck = true, onAutoCheck = {}, backgroundAvailable = true, background = false, onBackground = {},
                lastCheckedMs = lastCheckedMs, failureDetail = failureDetail, installedStableName = stableName,
                initialDetailsExpanded = expanded, nowMs = SCREENSHOT_NOW,
            )
        }
    }

    @Test
    fun updatesStable() = variants("updates-stable", updatesSection(UpdateChannel.STABLE, UpdateCheck.LATEST))

    @Test
    fun updatesBetaAvailable() = variants("updates-beta-available", updatesSection(UpdateChannel.BETA, UpdateCheck.AVAILABLE, "0.1.344"))

    @Test
    fun updatesWaitingForStable() = variants("updates-waiting-stable", updatesSection(UpdateChannel.STABLE, UpdateCheck.WAITING_FOR_STABLE))

    @Test
    fun updatesNoStableYet() = variants("updates-no-stable", updatesSection(UpdateChannel.STABLE, UpdateCheck.NO_STABLE_YET))

    @Test
    fun updatesLastChecked() {
        // The line shows local time: pin the zone so the golden is the same on every machine.
        val zone = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
        try {
            variants(
                "updates-last-checked",
                updatesSection(UpdateChannel.STABLE, UpdateCheck.LATEST, lastCheckedMs = SCREENSHOT_NOW - 3_600_000L, stableName = "1.0.0"),
            )
        } finally {
            java.util.TimeZone.setDefault(zone)
        }
    }

    @Test
    fun updatesCheckFailedCollapsed() = variants(
        "updates-check-failed-collapsed",
        updatesSection(UpdateChannel.BETA, UpdateCheck.FAILED, failureDetail = "IOException: GitHub update manifest HTTP 503"),
    )

    @Test
    fun updatesCheckFailedExpanded() = variants(
        "updates-check-failed-expanded",
        updatesSection(UpdateChannel.BETA, UpdateCheck.FAILED, failureDetail = "IOException: GitHub update manifest HTTP 503", expanded = true),
    )

    @Test
    fun updatesFdroid() = variants("updates-fdroid") {
        Column(Modifier.fillMaxWidth().padding(16.dp)) { StoreUpdatesSection(onOpenStore = {}) }
    }

    @Test
    fun sharePreview() {
        val a = LatLon(41.12, 16.87)
        val b = LatLon(40.67, 16.60)
        val ride = Ride("Bari to Matera", listOf(a, b), listOf(Stop("Bari", a), Stop("Matera", b)), Ride.Source.PLANNED)
        variants("share-preview") {
            Column(Modifier.fillMaxWidth().padding(16.dp)) { SharePreviewText(SharePreview.of(ride, emptyList(), trimEnds = false)) }
        }
    }

    // Created by, Received from and Times on the ride page, and the nickname note of the share dialog (#847).
    @Test
    fun rideDetails() {
        val key = "7e7e9c42a91bfef19fa929e5fda1b72e0ebc1a4c1141673e2794234d86addf4e"
        val received = RideDetails(RideCredit.Rider(RiderRef("Marco", key)), RideCredit.Rider(RiderRef("Giulia")), 3)
        val own = RideDetails(RideCredit.You, null, 0)
        variants("ride-details") {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                RideDetailsCard(received)
                RideDetailsCard(own)
                NicknameNote(ShareIdentity(RiderRef("Marco", key), share = true))
                NicknameNote(ShareIdentity(RiderRef("Marco", key), share = false))
                NicknameNote(ShareIdentity(RiderRef("Marco"), share = true))
                NicknameNote(ShareIdentity(RiderRef("", key), share = true))
            }
        }
    }

    // The ride sheet and its two pages (#498), without a map.
    @Test
    fun rideSheetSummary() = variants("ride-sheet-summary") { RideSheetSummaryPreview() }

    @Test
    fun rideOptions() = variants("ride-options") { RideOptionsPreview() }

    @Test
    fun rideKnow() = variants("ride-know") { RideKnowPreview() }

    // The cheapest fuel stops (#743): ride sheet, old prices, no data, map detail, navigation hint, Ride Display hint.
    @Test
    fun cheapFuelSheet() = variants("cheap-fuel-sheet") { CheapFuelSheetPreview() }

    @Test
    fun cheapFuelOld() = variants("cheap-fuel-old") { CheapFuelOldPreview() }

    @Test
    fun cheapFuelNoData() = variants("cheap-fuel-no-data") { CheapFuelNoDataPreview() }

    @Test
    fun cheapFuelDetail() = variants("cheap-fuel-detail") { FuelPriceDetailPreview() }

    @Test
    fun cheapFuelHint() = variants("cheap-fuel-hint") { CheapFuelHintPreview() }

    @Test
    fun cheapFuelRideDisplay() = variants("cheap-fuel-ride-display") { RideDisplayCheapFuelPreview() }

    // Ride plan: the card, the plan sheet, a fuel stop's why, and the planned stop in navigation.
    @Test
    fun ridePlanCard() = variants("ride-plan-card") { RidePlanCardPreview() }

    @Test
    fun ridePlanFuelOnly() = variants("ride-plan-fuel-only") { RidePlanFuelOnlyPreview() }

    @Test
    fun ridePlanSheet() = variants("ride-plan-sheet") { RidePlanSheetPreview() }
    @Test
    fun ridePlanDays() = variants("ride-plan-days") { RidePlanDaysPreview() }

    @Test
    fun ridePlanDayByDay() = variants("ride-plan-day-by-day") { RidePlanDayByDayPreview() }

    @Test
    fun ridePlanStopDetail() = variants("ride-plan-stop-detail") { FuelStopDetailPreview() }

    @Test
    fun ridePlanNavHint() = variants("ride-plan-nav-hint") { PlannedFuelHintPreview() }

    @Test
    fun ridePlanRideDisplay() = variants("ride-plan-ride-display") { RideDisplayPlannedFuelPreview() }

    // Road condition (#736, #737): the list in the ride sheet and the two details.
    @Test
    fun roadConditionList() = variants("road-condition-list") { RoadConditionListPreview() }

    @Test
    fun roadConditionReportDetail() = variants("road-condition-report-detail") { RoadConditionReportDetailPreview() }

    @Test
    fun roadConditionOtherReportDetail() = variants("road-condition-other-detail") { RoadConditionOtherReportDetailPreview() }

    @Test
    fun roadConditionUnpavedDetail() = variants("road-condition-unpaved-detail") { RoadConditionUnpavedDetailPreview() }

    // Restricted zones (#287): the tap sheet, a low-emission zone, the honesty sheet, the ride sheet warning, the route option, the map key, the Ride Display alert and the settings group.
    @Test
    fun ztlSheet() = variants("ztl-sheet") { io.github.nanunic9379.rideplan.ride.ZtlSheetPreview() }

    @Test
    fun lezSheet() = variants("lez-sheet") { io.github.nanunic9379.rideplan.ride.LezSheetPreview() }

    @Test
    fun ztlTrust() = variants("ztl-trust") { io.github.nanunic9379.rideplan.ride.ZtlTrustPreview() }

    @Test
    fun ztlWarning() = variants("ztl-warning") { io.github.nanunic9379.rideplan.ride.ZtlWarningPreview() }

    @Test
    fun ztlOptions() = variants("ztl-options") { io.github.nanunic9379.rideplan.ride.ZtlOptionsPreview() }

    @Test
    fun ztlLegend() = variants("ztl-legend") { io.github.nanunic9379.rideplan.ride.ZtlLegendPreview() }

    @Test
    fun ztlAlert() = variants("ztl-alert") { io.github.nanunic9379.rideplan.nav.ZtlAlertPreview() }

    @Test
    fun ztlSettings() = variants("ztl-settings") { io.github.nanunic9379.rideplan.personal.ZtlSettingsPreview() }

    @Test
    fun areasDownload() = variants("areas-download") { AreasDownloadPreview() }

    @Test
    fun roadDataStates() = variants("road-data-states") { RoadDataStatesPreview() }

    // "Go to" a saved place (#170): the row on the Rides page and the sheet of the quick trip.
    @Test
    fun homePlaces() = variants("home-places") { HomePlacesPreview() }

    // Search and filters of the Rides list (#845): three rides (no magnifier), a long list, active filters, and the sheet.
    @Test
    fun ridesToolsFew() = variants("rides-tools-few") { RidesToolsPreview(RidesToolsCase.FEW) }

    @Test
    fun ridesToolsLong() = variants("rides-tools-long") { RidesToolsPreview(RidesToolsCase.LONG) }

    @Test
    fun ridesToolsActive() = variants("rides-tools-active") { RidesToolsPreview(RidesToolsCase.ACTIVE) }

    @Test
    fun ridesSortSheet() = variants("rides-sort-sheet") { RidesSortSheetPreview() }

    @Test
    fun quickTripReady() = variants("quick-trip-ready") { QuickTripPreview(QuickTripPreviewState.READY) }

    @Test
    fun quickTripDownloading() = variants("quick-trip-downloading") { QuickTripPreview(QuickTripPreviewState.DOWNLOADING) }

    @Test
    fun quickTripWifi() = variants("quick-trip-wifi") { QuickTripPreview(QuickTripPreviewState.WIFI) }

    @Test
    fun quickTripNoGps() = variants("quick-trip-no-gps") { QuickTripPreview(QuickTripPreviewState.NO_GPS) }

    // Sunset and cold warnings (#231): the card in its cases, Fix it, the timeline, the Ride Display hint and the presets.
    @Test
    fun sunsetColdCard() = variants("sunset-cold-card") { RideWarningsPreview(WarnPreviewCase.MAIN) }

    @Test
    fun sunsetColdOfflineKept() = variants("sunset-cold-offline-kept") { RideWarningsPreview(WarnPreviewCase.OFFLINE_KEPT) }

    @Test
    fun sunsetColdOfflineNone() = variants("sunset-cold-offline-none") { RideWarningsPreview(WarnPreviewCase.OFFLINE_NONE) }

    @Test
    fun sunsetColdTooFar() = variants("sunset-cold-too-far") { RideWarningsPreview(WarnPreviewCase.TOO_FAR) }

    @Test
    fun sunsetColdNoTimes() = variants("sunset-cold-no-times") { RideWarningsPreview(WarnPreviewCase.NO_TIMES) }

    @Test
    fun sunsetColdMultiDay() = variants("sunset-cold-multi-day") { RideWarningsPreview(WarnPreviewCase.MULTI_DAY) }

    @Test
    fun sunsetColdFix() = variants("sunset-cold-fix") { RideFixPreview() }

    @Test
    fun sunsetColdFixShorter() = variants("sunset-cold-fix-shorter") { RideFixShorterPreview() }

    @Test
    fun sunsetColdTimeline() = variants("sunset-cold-timeline") { RideTimelinePreview() }

    @Test
    fun groupLinkRenewal() = variants("group-link-renewal") { GroupLinkRenewalPreview() }

    @Test
    fun followReadOnly() = variants("follow-read-only") { FollowConfirmPreview() }

    @Test
    fun sunsetColdRideDisplay() = variants("sunset-cold-ride-display") { ColdHintPreview() }

    @Test
    fun sunsetColdThresholds() = variants("sunset-cold-thresholds") { WarningThresholdsPreview() }

    @Test
    fun roadReportData() = variants("road-report-data") { RoadReportDataPreview() }

    @Test
    fun roadReportExport() = variants("road-report-export") { RoadReportExportPreview() }

    @Test
    fun roadReportImport() = variants("road-report-import") { RoadReportImportPreview() }

    @Test
    fun roadReportWrongFile() = variants("road-report-wrong-file") { RoadReportWrongFilePreview() }

    @Test
    fun garageMaintenance() = variants("garage-maintenance") { GarageMaintenancePreview() }

    @Test
    fun bikeHistory() = variants("bike-history") { io.github.nanunic9379.rideplan.personal.BikeHistoryPreview() }

    @Test
    fun bikeHistoryExport() = variants("bike-history-export") { io.github.nanunic9379.rideplan.personal.BikeHistoryExportPreview() }

    @Test
    fun officialCheck() = variants("official-check") { io.github.nanunic9379.rideplan.personal.OfficialCheckPreview() }

    @Test
    fun maintenanceList() = variants("maintenance-list") { MaintenanceListPreview() }

    @Test
    fun maintenanceListEmpty() = variants("maintenance-list-empty") { MaintenanceListPreview(empty = true) }

    @Test
    fun maintenanceDoneConfirm() = variants("maintenance-done-confirm") { MaintenanceListPreview(confirming = true) }

    @Test
    fun maintenanceService() = variants("maintenance-service") { MaintenanceListPreview(service = true) }

    @Test
    fun maintenanceServiceConfirm() = variants("maintenance-service-confirm") { MaintenanceListPreview(service = true, confirming = true) }

    @Test
    fun maintenanceLimitSheet() = variants("maintenance-limit-sheet") { io.github.nanunic9379.rideplan.personal.LimitSheetPreview() }

    @Test
    fun servicePage() = variants("service-page") { io.github.nanunic9379.rideplan.personal.ServicePagePreview() }

    @Test
    fun bikePage() = variants("bike-page") { io.github.nanunic9379.rideplan.personal.BikePagePreview() }

    @Test
    fun addBike() = variants("add-bike") { io.github.nanunic9379.rideplan.personal.AddBikePreview(io.github.nanunic9379.rideplan.personal.AddBikeStep.MODEL, chosen = false) }

    @Test
    fun addBikeFound() = variants("add-bike-found") { io.github.nanunic9379.rideplan.personal.AddBikePreview(io.github.nanunic9379.rideplan.personal.AddBikeStep.MODEL) }

    @Test
    fun addBikeMakes() = variants("add-bike-makes") { io.github.nanunic9379.rideplan.personal.PickMakePreview() }

    @Test
    fun addBikeByHand() = variants("add-bike-by-hand") { io.github.nanunic9379.rideplan.personal.AddBikePreview(io.github.nanunic9379.rideplan.personal.AddBikeStep.BY_HAND, chosen = false) }

    @Test
    fun addBikeDistance() = variants("add-bike-distance") { io.github.nanunic9379.rideplan.personal.AddBikePreview(io.github.nanunic9379.rideplan.personal.AddBikeStep.DISTANCE) }

    @Test
    fun addBikeCare() = variants("add-bike-care") { io.github.nanunic9379.rideplan.personal.AddBikePreview(io.github.nanunic9379.rideplan.personal.AddBikeStep.CARE) }

    @Test
    fun bikePageData() = variants("bike-page-data") { io.github.nanunic9379.rideplan.personal.BikePagePreview(io.github.nanunic9379.rideplan.ride.BikeTopic.DATA) }

    @Test
    fun maintenanceAdd() = variants("maintenance-add") { MaintenanceAddPreview() }

    @Test
    fun areasDownloadNoSpace() = variants("areas-download-no-space") { AreasDownloadPreview(freeBytes = 600_000_000) }

    @Test
    fun moderationReport() = variants("moderation-report") { ModerationReportPreview() }

    @Test
    fun rideReportSettings() = variants("ride-report-settings") { io.github.nanunic9379.rideplan.personal.RideReportSettingsPreview() }

    @Test
    fun rideReportReady() = variants("ride-report-ready") { io.github.nanunic9379.rideplan.personal.RideReportReadyPreview() }

    @Test
    fun rideReportFolderError() = variants("ride-report-folder-error") { io.github.nanunic9379.rideplan.personal.RideReportFolderErrorPreview() }

    @Test
    fun hiddenContent() = variants("hidden-content") { HiddenContentPreview() }

    @Test
    fun planTopBarIconButtonsAreLabelled() {
        composeRule.setContent { RidePlanTheme(dark = false) { PlanTopBar(PlanDraft(), onBack = {}, onUndo = {}) } }
        val back = if (lang == "de") "Planung verlassen" else "Leave planning"
        composeRule.onNode(hasContentDescription(back)).assertExists()
    }

    private fun variants(name: String, content: @Composable () -> Unit) {
        // setContent works once per test: the variants change state and recompose.
        var dark by mutableStateOf(false)
        var fontScale by mutableFloatStateOf(1f)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                RidePlanTheme(dark = dark) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
            }
        }
        for (d in listOf(false, true)) for (f in listOf(1f, 2f)) {
            dark = d
            fontScale = f
            composeRule.waitForIdle()
            val file = "src/test/screenshots/$name-$lang-${if (d) "dark" else "light"}-font${f.toInt()}.png"
            composeRule.onRoot().captureRoboImage(file, TOLERANCE)
        }
    }

    private fun registerComposeActivity() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
    }

    private companion object {
        // Text anti-aliasing differs a little between the Windows and Linux JVMs: allow 1 % of changed pixels.
        /** 2026-12-23 10:41 UTC. */
        const val SCREENSHOT_NOW = 1_798_022_460_000L
        val TOLERANCE = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    }
}

// SDK 36 = targetSdk. Robolectric on SDK 37 can return stale frames from the real surface.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h891dp-xxhdpi")
class EnglishScreenshotTest : ScreenshotCases() {
    override val lang = "en"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w411dp-h891dp-xxhdpi")
class GermanScreenshotTest : ScreenshotCases() {
    override val lang = "de"
}
