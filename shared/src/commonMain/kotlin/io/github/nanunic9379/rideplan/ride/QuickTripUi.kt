package io.github.nanunic9379.rideplan.ride

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.nav.NavEta
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.localMinutesOfDay
import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.profile.vector
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.quick_arrival
import io.github.nanunic9379.rideplan.resources.quick_auto_start
import io.github.nanunic9379.rideplan.resources.quick_cancel_trip
import io.github.nanunic9379.rideplan.resources.quick_data_ready
import io.github.nanunic9379.rideplan.resources.quick_distance
import io.github.nanunic9379.rideplan.resources.quick_download_mobile
import io.github.nanunic9379.rideplan.resources.quick_download_size
import io.github.nanunic9379.rideplan.resources.quick_downloading_detail
import io.github.nanunic9379.rideplan.resources.quick_downloading_title
import io.github.nanunic9379.rideplan.resources.quick_failed_title
import io.github.nanunic9379.rideplan.resources.quick_guard_text
import io.github.nanunic9379.rideplan.resources.quick_locating
import io.github.nanunic9379.rideplan.resources.quick_missing_manual
import io.github.nanunic9379.rideplan.resources.quick_missing_title
import io.github.nanunic9379.rideplan.resources.quick_mode_label
import io.github.nanunic9379.rideplan.resources.quick_no_gps_text
import io.github.nanunic9379.rideplan.resources.quick_no_gps_title
import io.github.nanunic9379.rideplan.resources.quick_no_space_text
import io.github.nanunic9379.rideplan.resources.quick_no_space_title
import io.github.nanunic9379.rideplan.resources.quick_not_covered_title
import io.github.nanunic9379.rideplan.resources.quick_other_start
import io.github.nanunic9379.rideplan.resources.quick_start
import io.github.nanunic9379.rideplan.resources.quick_time
import io.github.nanunic9379.rideplan.resources.quick_trip_title
import io.github.nanunic9379.rideplan.resources.quick_wifi_ask
import io.github.nanunic9379.rideplan.resources.quick_wifi_text
import io.github.nanunic9379.rideplan.resources.quick_wifi_title
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.route_computing
import io.github.nanunic9379.rideplan.resources.route_mode_balanced
import io.github.nanunic9379.rideplan.resources.route_mode_curvy
import io.github.nanunic9379.rideplan.resources.route_mode_fast
import io.github.nanunic9379.rideplan.resources.route_retry
import io.github.nanunic9379.rideplan.route.DataDownload
import io.github.nanunic9379.rideplan.route.NotCoveredText
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.route.failureText
import io.github.nanunic9379.rideplan.route.formatBytes
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What the sheet of a quick trip (#170) can ask for; the host wires each one. */
class QuickTripActions(
    val onStart: () -> Unit,
    val onMode: (RidingMode) -> Unit,
    val onDownload: (DataDownload) -> Unit,
    val onDownloadMobile: (DataDownload) -> Unit,
    val onRetry: () -> Unit,
    val onOtherStart: () -> Unit,
    val onCancel: () -> Unit,
)

/** What the sheet is about: the road, or the position that is missing. */
sealed interface QuickTripView {
    /** Same key = same content that updates in place (a progress bar); another one fades through. */
    fun key(): Any = if (this is Road) step::class else this

    data object Locating : QuickTripView
    data object NoGps : QuickTripView
    data class Road(val step: QuickTripFlow.Step) : QuickTripView
}

/**
 * The sheet of a quick trip to a saved place (#170), over the map: the place, then what the trip
 * needs. A ready road shows time, distance and arrival with the riding mode; missing road data shows
 * its progress or what to do about it; no position offers Retry, another start or Cancel.
 * Place names are drawn on screen only. [nowMinutes]: the clock the arrival is counted from.
 */
@Composable
fun QuickTripSheet(
    place: SavedPlace,
    view: QuickTripView,
    mode: RidingMode?,
    actions: QuickTripActions,
    modifier: Modifier = Modifier,
    nowMinutes: Int = localMinutesOfDay(),
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = Radius.Sheet,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp,
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 36.dp, height = 4.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(place.pin.vector, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(24.dp))
                }
                Text(
                    stringResource(Res.string.quick_trip_title, place.name),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
            }
            AnimatedContent(view, contentKey = { it.key() }, label = "quick-trip") { shown ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (shown) {
                        QuickTripView.Locating -> Waiting(stringResource(Res.string.quick_locating), actions)
                        QuickTripView.NoGps -> NoGps(actions)
                        is QuickTripView.Road -> RoadBody(shown.step, mode, actions, nowMinutes)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoadBody(step: QuickTripFlow.Step, mode: RidingMode?, actions: QuickTripActions, nowMinutes: Int) {
    when (step) {
        QuickTripFlow.Step.Working -> Waiting(stringResource(Res.string.route_computing), actions)
        is QuickTripFlow.Step.Ready -> {
            val arrival = StopPlan.timeText(NavEta.clockAfter(nowMinutes, step.seconds), is24HourClock())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(stringResource(Res.string.quick_time), durationText(step.seconds), Modifier.weight(1f))
                Stat(stringResource(Res.string.quick_distance), distanceText(step.km), Modifier.weight(1f))
                Stat(stringResource(Res.string.quick_arrival), arrival, Modifier.weight(1f))
            }
            ModePicker(mode, actions.onMode)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.quick_data_ready), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            BigButton(stringResource(Res.string.quick_start), AppIcons.Route, actions.onStart)
        }
        is QuickTripFlow.Step.Downloading -> {
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, Radius.Card).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(Res.string.quick_downloading_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text("${step.percent}%", style = MaterialTheme.typography.titleSmall)
                }
                LinearProgressIndicator(progress = { step.percent / 100f }, modifier = Modifier.fillMaxWidth())
                Text(
                    stringResource(Res.string.quick_downloading_detail, formatBytes(step.done), formatBytes(step.total)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(stringResource(Res.string.quick_auto_start), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CancelButton(stringResource(Res.string.quick_cancel_trip), actions.onCancel)
        }
        is QuickTripFlow.Step.Manual -> {
            Notice(AppIcons.Download, stringResource(Res.string.quick_missing_title), stringResource(Res.string.quick_missing_manual, formatBytes(step.download.bytes)))
            BigButton(stringResource(Res.string.quick_download_size, formatBytes(step.download.bytes)), AppIcons.Download) { actions.onDownload(step.download) }
            CancelButton(stringResource(Res.string.route_cancel), actions.onCancel)
        }
        is QuickTripFlow.Step.WaitWifi -> {
            val bytes = formatBytes(step.download.bytes)
            Notice(
                AppIcons.Wifi,
                stringResource(Res.string.quick_wifi_title),
                if (step.ask) stringResource(Res.string.quick_wifi_ask, bytes) else stringResource(Res.string.quick_wifi_text, bytes),
            )
            TonalBigButton(stringResource(Res.string.quick_download_mobile), AppIcons.Download) { actions.onDownloadMobile(step.download) }
            CancelButton(stringResource(Res.string.route_cancel), actions.onCancel)
        }
        is QuickTripFlow.Step.NoSpace -> {
            Notice(
                AppIcons.Warning,
                stringResource(Res.string.quick_no_space_title),
                stringResource(Res.string.quick_no_space_text, formatBytes(step.needed), formatBytes(step.free)),
                error = true,
            )
            BigButton(stringResource(Res.string.route_retry), AppIcons.Refresh, actions.onRetry)
            CancelButton(stringResource(Res.string.route_cancel), actions.onCancel)
        }
        is QuickTripFlow.Step.NotCovered -> {
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer, Radius.Card).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(Res.string.quick_not_covered_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                NotCoveredText(step.state)
            }
            CancelButton(stringResource(Res.string.route_cancel), actions.onCancel)
        }
        is QuickTripFlow.Step.Failed -> {
            Notice(AppIcons.Warning, stringResource(Res.string.quick_failed_title), failureText(step.state), error = true)
            BigButton(stringResource(Res.string.route_retry), AppIcons.Refresh, actions.onRetry)
            CancelButton(stringResource(Res.string.route_cancel), actions.onCancel)
        }
    }
}

@Composable
private fun NoGps(actions: QuickTripActions) {
    Notice(AppIcons.Warning, stringResource(Res.string.quick_no_gps_title), stringResource(Res.string.quick_no_gps_text), error = true)
    BigButton(stringResource(Res.string.route_retry), AppIcons.MyLocation, actions.onRetry)
    TonalBigButton(stringResource(Res.string.quick_other_start), AppIcons.Pin, actions.onOtherStart)
    CancelButton(stringResource(Res.string.route_cancel), actions.onCancel)
}

@Composable
private fun Waiting(text: String, actions: QuickTripActions) {
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.Glove), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
    CancelButton(stringResource(Res.string.route_cancel), actions.onCancel)
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, Radius.Card).padding(12.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Fast, Balanced, Curvy: the choice of the road for this trip; Fast is the one a quick trip starts with. */
@Composable
private fun ModePicker(selected: RidingMode?, onChange: (RidingMode) -> Unit) {
    val modes = listOf(
        RidingMode.FAST to stringResource(Res.string.route_mode_fast),
        RidingMode.BALANCED to stringResource(Res.string.route_mode_balanced),
        RidingMode.CURVY to stringResource(Res.string.route_mode_curvy),
    )
    val label = stringResource(Res.string.quick_mode_label)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape).padding(2.dp)
            .selectableGroup().semantics { contentDescription = label },
    ) {
        for ((mode, name) in modes) {
            val on = mode == selected
            Box(
                Modifier.weight(1f).heightIn(min = Touch.Min)
                    .background(if (on) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, CircleShape)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { if (!on) onChange(mode) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun Notice(icon: ImageVector, title: String, text: String, error: Boolean = false) {
    val container = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
    val content = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
    Row(
        Modifier.fillMaxWidth().background(container, Radius.Card).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = content)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = content)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = content)
        }
    }
}

@Composable
private fun BigButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = CircleShape) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun TonalBigButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = CircleShape) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun CancelButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = CircleShape) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Runs the quick trips (#170) for the whole app: a saved place asked from the Rides page or the
 * Explore map ([RideScreenState.quickRequest]) is routed from where the rider is, in Fast mode,
 * and the trip goes straight to the Ride Display when the road is ready. Otherwise the sheet says
 * what it waits for (road data, a position) and what the rider can do. Nothing is kept in "Your rides".
 */
@Composable
fun QuickTripHost(
    rides: RideScreenState,
    routeActions: RouteActions?,
    navigation: NavigationPlatform?,
    modifier: Modifier = Modifier,
) {
    var place by remember { mutableStateOf<SavedPlace?>(null) }
    var locating by remember { mutableStateOf(false) }
    var noGps by remember { mutableStateOf(false) }
    // The rider touched the mode: the road waits for "Start" even if Fast is picked again.
    var chose by remember { mutableStateOf(false) }
    // Asked from a widget or a shortcut (#755): a ready trip waits behind a Cancel strip, unless the rider already waited on the sheet.
    var external by remember { mutableStateOf(false) }
    var waited by remember { mutableStateOf(false) }
    var guarding by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun begin(target: SavedPlace) {
        val nav = navigation ?: return
        val actions = routeActions ?: return
        place = target
        noGps = false
        chose = false
        locating = true
        scope.launch {
            val here = rides.positionWithMap({ nav.lastKnownPosition() }, { nav.currentPosition() })
            locating = false
            if (here == null) noGps = true
            else actions.editStops(rides.startQuickTrip(here, target).ride())
        }
    }

    fun leave() {
        routeActions?.cancel?.invoke()
        val back = rides.quickOrigin
        if (rides.quickTrip || rides.plan != null) rides.goHome()
        rides.page = back
        place = null
        locating = false
        noGps = false
    }

    val request = rides.quickRequest
    LaunchedEffect(request) {
        val target = request ?: return@LaunchedEffect
        rides.quickRequest = null
        val outside = rides.quickFromOutside
        rides.quickFromOutside = false
        if (rides.plan != null || rides.ride != null || rides.navigating) return@LaunchedEffect
        external = outside
        waited = false
        guarding = false
        rides.quickOrigin = rides.page
        begin(target)
    }

    val target = place ?: return
    val step = QuickTripFlow.step(rides.route, rides.ride)
    val mode = QuickTripFlow.modeOf(rides.options)
    val onRoad = rides.quickTrip && rides.plan != null && !rides.navigating

    LaunchedEffect(step) { if (QuickTripFlow.waits(step)) waited = true }
    // The road is ready and nothing is left to choose: straight to the Ride Display (after the Cancel strip when asked from outside).
    LaunchedEffect(step, mode, onRoad, chose) {
        if (onRoad && QuickTripFlow.startsAtOnce(step, mode, chose)) {
            if (QuickTripFlow.guards(external, waited)) {
                guarding = true
                try { delay(QuickTripFlow.GUARD_MS) } finally { guarding = false }
            }
            place = null
            rides.finishPlan(target.name)
            rides.navigating = true
        }
    }
    // A short wait for the road is not worth a sheet; a long one is.
    var slow by remember(target) { mutableStateOf(false) }
    LaunchedEffect(step is QuickTripFlow.Step.Working, onRoad) {
        slow = false
        if (onRoad && step is QuickTripFlow.Step.Working) { delay(SLOW_MS); slow = true }
    }
    // The trip ended by itself (back from the Ride Display, the plan was left): the sheet goes.
    LaunchedEffect(rides.quickTrip, rides.plan == null, locating, noGps) {
        if (!rides.quickTrip && !locating && !noGps) place = null
    }

    if (guarding) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) { QuickTripGuard(target, ::leave) }
        return
    }
    val view: QuickTripView? = when {
        locating -> QuickTripView.Locating
        noGps -> QuickTripView.NoGps
        onRoad && (QuickTripFlow.showsSheet(step, mode, chose) || slow) -> QuickTripView.Road(step)
        else -> null
    }
    if (view == null) return
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        QuickTripSheet(
            target,
            view,
            mode,
            QuickTripActions(
                onStart = { place = null; rides.finishPlan(target.name); rides.navigating = true },
                onMode = { chosen ->
                    chose = true
                    rides.options = chosen.options
                    rides.plan?.let { routeActions?.editStops?.invoke(it.ride()) }
                },
                onDownload = { routeActions?.download?.invoke(it) },
                onDownloadMobile = { routeActions?.downloadOnMobile?.invoke(it) },
                onRetry = { if (noGps) begin(target) else routeActions?.retry?.invoke() },
                onOtherStart = {
                    routeActions?.cancel?.invoke()
                    place = null
                    noGps = false
                    rides.startPlan()
                    val draft = io.github.nanunic9379.rideplan.ride.PlanDraft.toDestination(target.name, target.point)
                    rides.plan = draft
                    rides.ride = draft.ride()
                    chose = false
                },
                onCancel = ::leave,
            ),
        )
    }
}

private const val SLOW_MS = 700L

/**
 * The strip of a trip asked from a widget or a launcher shortcut (#755): "Starting trip to Home" with Cancel, for
 * [QuickTripFlow.GUARD_MS] before the Ride Display opens, so a tap in a pocket can be undone.
 */
@Composable
fun QuickTripGuard(place: SavedPlace, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 14.dp),
        shape = Radius.Control,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.heightIn(min = Touch.Min).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.quick_guard_text, place.name),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            androidx.compose.material3.TextButton(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = Touch.Min),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary),
            ) { Text(stringResource(Res.string.route_cancel), style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** What "Go to" does with a saved place from any page: the host takes it from here (#170). */
fun RideScreenState.goTo(place: SavedPlace) {
    quickFromOutside = false
    quickRequest = place
}

/** The same, asked from a widget tile or a launcher shortcut (#755): the trip waits behind the Cancel strip. */
fun RideScreenState.goToFromOutside(place: SavedPlace) {
    quickFromOutside = true
    quickRequest = place
}

/** The states of the quick trip sheet (#170), for the screenshot tests. Sizes and places are made up; the strings are the real ones. */
enum class QuickTripPreviewState { READY, DOWNLOADING, WIFI, NO_GPS }

@Composable
fun QuickTripPreview(state: QuickTripPreviewState) {
    val work = SavedPlace("work", "Work", 44.49, 11.34, io.github.nanunic9379.rideplan.profile.PlaceIcon.WORK.key)
    val region = io.github.nanunic9379.rideplan.route.RoutingRegion("it-nord-est", listOf(6.0, 43.0, 14.0, 47.0), "f.tar", 212_000_000, 500_000_000, "sha", "2026-12-01", "3.5")
    val view = when (state) {
        QuickTripPreviewState.READY -> QuickTripView.Road(QuickTripFlow.Step.Ready(14.2, 1080.0))
        QuickTripPreviewState.DOWNLOADING -> QuickTripView.Road(QuickTripFlow.Step.Downloading(91_000_000, 212_000_000))
        QuickTripPreviewState.WIFI -> QuickTripView.Road(QuickTripFlow.Step.WaitWifi(io.github.nanunic9379.rideplan.route.RegionDownload(region), ask = false))
        QuickTripPreviewState.NO_GPS -> QuickTripView.NoGps
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.BottomCenter) {
        QuickTripSheet(
            work,
            view,
            mode = RidingMode.FAST,
            actions = QuickTripActions({}, {}, {}, {}, {}, {}, {}),
            nowMinutes = 8 * 60 + 29,
        )
    }
}

/** The "Go to" row of the Rides page with four places, for the screenshot tests. */
@Composable
fun HomePlacesPreview() {
    val keys = io.github.nanunic9379.rideplan.profile.PlaceIcon.entries.associateBy { it.name }
    val places = listOf(
        SavedPlace("a", "Home", 45.0, 9.0, keys.getValue("HOME").key),
        SavedPlace("b", "Work", 45.1, 9.1, keys.getValue("WORK").key),
        SavedPlace("c", "Garage", 45.2, 9.2, keys.getValue("GARAGE").key),
        SavedPlace("d", "Bar Sole", 45.3, 9.3, keys.getValue("FOOD").key),
    )
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) { HomePlacesRow(places, onGo = {}, onAdd = {}) }
}
