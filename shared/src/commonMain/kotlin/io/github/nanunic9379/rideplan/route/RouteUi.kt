package io.github.nanunic9379.rideplan.route

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Choice
import io.github.nanunic9379.rideplan.ui.ChoiceBar
import io.github.nanunic9379.rideplan.ui.Motion
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.region_around_ride
import io.github.nanunic9379.rideplan.resources.region_around_ride_many
import io.github.nanunic9379.rideplan.resources.route_areas_total
import io.github.nanunic9379.rideplan.resources.route_needs_space
import io.github.nanunic9379.rideplan.resources.region_it_calabria_sicilia
import io.github.nanunic9379.rideplan.resources.region_it_centro
import io.github.nanunic9379.rideplan.resources.region_it_nord_est
import io.github.nanunic9379.rideplan.resources.region_it_nord_ovest
import io.github.nanunic9379.rideplan.resources.region_it_sardegna
import io.github.nanunic9379.rideplan.resources.region_it_sud
import io.github.nanunic9379.rideplan.resources.ride_duration
import io.github.nanunic9379.rideplan.resources.ride_duration_min
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.route_alternative
import io.github.nanunic9379.rideplan.resources.route_alternatives_two_stops
import io.github.nanunic9379.rideplan.resources.route_checking
import io.github.nanunic9379.rideplan.resources.route_computing
import io.github.nanunic9379.rideplan.resources.route_done_note
import io.github.nanunic9379.rideplan.resources.route_detour
import io.github.nanunic9379.rideplan.resources.route_detour_long
import io.github.nanunic9379.rideplan.resources.road_data_download_now
import io.github.nanunic9379.rideplan.resources.road_data_downloading_bg
import io.github.nanunic9379.rideplan.resources.road_data_ready
import io.github.nanunic9379.rideplan.resources.route_first_details_progress
import io.github.nanunic9379.rideplan.resources.route_first_details_title
import io.github.nanunic9379.rideplan.resources.route_first_done_text
import io.github.nanunic9379.rideplan.resources.route_first_done_title
import io.github.nanunic9379.rideplan.resources.route_first_ready_text
import io.github.nanunic9379.rideplan.resources.route_first_ready_title
import io.github.nanunic9379.rideplan.resources.road_data_waiting_wifi
import io.github.nanunic9379.rideplan.resources.route_download
import io.github.nanunic9379.rideplan.resources.route_downloading
import io.github.nanunic9379.rideplan.resources.route_auto_fetching
import io.github.nanunic9379.rideplan.resources.route_err_checksum
import io.github.nanunic9379.rideplan.resources.route_err_engine
import io.github.nanunic9379.rideplan.resources.route_err_engine_avoid
import io.github.nanunic9379.rideplan.resources.route_err_engine_long
import io.github.nanunic9379.rideplan.resources.route_err_engine_stops
import io.github.nanunic9379.rideplan.resources.route_err_wifi
import io.github.nanunic9379.rideplan.resources.route_area_no_space
import io.github.nanunic9379.rideplan.resources.route_area_on_phone
import io.github.nanunic9379.rideplan.resources.route_areas_title
import io.github.nanunic9379.rideplan.resources.route_mobile_ask
import io.github.nanunic9379.rideplan.resources.route_mobile_confirm
import io.github.nanunic9379.rideplan.resources.route_mobile_wait
import io.github.nanunic9379.rideplan.resources.route_err_network
import io.github.nanunic9379.rideplan.resources.route_err_no_route
import io.github.nanunic9379.rideplan.resources.route_err_no_space
import io.github.nanunic9379.rideplan.resources.route_err_no_space_numbers
import io.github.nanunic9379.rideplan.resources.route_needs_data
import io.github.nanunic9379.rideplan.resources.route_curves_max
import io.github.nanunic9379.rideplan.resources.route_curves_more
import io.github.nanunic9379.rideplan.resources.route_curves_normal
import io.github.nanunic9379.rideplan.resources.route_curves_some
import io.github.nanunic9379.rideplan.resources.route_retry
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.routeChoicesInStableOrder
import io.github.nanunic9379.rideplan.personal.distanceText
import org.jetbrains.compose.resources.stringResource
import io.github.nanunic9379.rideplan.personal.osmDateText
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Where the routing of the ride on screen stands. */
sealed interface RouteState {
    data object Idle : RouteState
    data object Checking : RouteState
    /**
     * [onMobile]: the rider asked to download while on mobile data with "Wi-Fi only" on: confirm first.
     * [freeBytes]: free space on the phone when known (#664): too little and the download is not offered.
     */
    data class NeedsData(
        val download: DataDownload,
        val onMobile: Boolean = false,
        val freeBytes: Long? = null,
        /** "Get road data automatically" is on, but this is over the mobile-data limit (#418): it waits for Wi-Fi. */
        val waitingForWifi: Boolean = false,
    ) : RouteState
    /**
     * [automatic]: fetched by itself while the route waits (#418), shown as a short status line;
     * [areaNames]: the areas being fetched, for that line ("Getting road data for Alps…").
     */
    data class Downloading(
        val download: DataDownload,
        val done: Long,
        val automatic: Boolean = false,
        val areaNames: List<String> = emptyList(),
    ) : RouteState
    data object Computing : RouteState
    /**
     * [outside]: the stops with no published road data (#14); empty if not known.
     * [missing]: the countries with no road data the ride needs (#270), named when known.
     */
    data class NotCovered(val outside: List<OutsideStop> = emptyList(), val missing: MissingCoverage? = null) : RouteState
    data class Failed(val error: RouteError, val detail: String? = null) : RouteState

    companion object {
        /**
         * Whether the end of the calculation of [asked] belongs to the ride [shown] now. The ride on screen may be a
         * copy by then (a name, a day): the same stops are enough, or it would wait for ever (#1030). During a download
         * the stops can change with no new calculation, so its end always counts.
         */
        fun isAbout(shown: Ride?, asked: Ride, state: RouteState): Boolean =
            shown != null && (shown.stops == asked.stops || state is Downloading)
    }
}

enum class RouteError { NETWORK, CHECKSUM, NO_SPACE, NO_ROUTE, ENGINE, WIFI_ONLY }

class RouteException(val error: RouteError, val detail: String? = null, cause: Throwable? = null) :
    Exception(error.name + (detail?.let { ": $it" } ?: ""), cause)

/** What the user can do; the platform carries it out. */
class RouteActions(
    val download: (DataDownload) -> Unit,
    /** Download confirmed on mobile data, despite "Download only on Wi-Fi". */
    val downloadOnMobile: (DataDownload) -> Unit = {},
    val cancel: () -> Unit,
    val retry: () -> Unit,
    /** Preferences changed: the platform remembers them and routes the ride again (#4). */
    val changeOptions: (RouteOptions) -> Unit = {},
    /** Applies a ride's options and bike; only [makeDefault] changes preferences for future rides. */
    val applyRideSettings: (options: RouteOptions, bikeId: String?, makeDefault: Boolean) -> Unit = { _, _, _ -> },
    /** Another garage bike for the ride on screen (#102): routed again when its rules differ. */
    val changeBike: (bikeId: String) -> Unit = {},
    /** Saves the options with a name, kept on the phone (#30). */
    val savePreset: (name: String, options: RouteOptions) -> Unit = { _, _ -> },
    val deletePreset: (id: String) -> Unit = {},
    /** A stop switches between "stop" and "pass near" or back: route again (#29). */
    val toggleStop: (index: Int) -> Unit = {},
    /** The stops were edited on the map (#2): show the new ride and route it again. */
    val editStops: (Ride) -> Unit = {},
    /** Fuel stations that may be near a line (#7), from the data on the phone; null = unknown. */
    val fuelStations: (suspend (List<io.github.nanunic9379.rideplan.ride.LatLon>) -> List<FuelStation>?)? = null,
    /**
     * Fuel stations in an area of the map (#403), from the lists on the phone; null = no list on
     * the phone covers it (then the map keeps the tile pins only).
     */
    val fuelStationsIn: (suspend (FuelMap.Area) -> List<FuelStation>?)? = null,
    /**
     * The towns near the road of a ride (#820), offline from the place indexes on the phone, for the
     * day ends of the Ride plan; null = not offered (the plan then names stops and kilometres).
     */
    val townsAlong: (suspend (io.github.nanunic9379.rideplan.ride.Ride) -> List<io.github.nanunic9379.rideplan.ride.Town>)? = null,
    /**
     * Petrol prices of the stations along a line (#743), from the tiles on the phone (downloaded
     * under the rules of the average prices, #436). Null = the feature is off or not offered.
     */
    val stationPrices: (suspend (List<io.github.nanunic9379.rideplan.ride.LatLon>) -> StationPriceResult?)? = null,
    /**
     * Seasonal closures and fixed speed cameras (#13), from the file on the phone; null = not
     * known (no file): then nothing is said. Cameras are left out when the rider turned them off.
     */
    val roadNotes: (suspend () -> RoadNotes?)? = null,
    /** Ban check of a track drawn as it is (#9), on the road data on the phone; null = not checked. */
    val checkTrack: (suspend (track: List<io.github.nanunic9379.rideplan.ride.LatLon>, noMotorways: Boolean) -> TrackBans?)? = null,
    /** Search a place name or address with the platform geocoder (online) and return map coordinates. */
    val searchPlaces: (suspend (String) -> List<io.github.nanunic9379.rideplan.ride.PlaceResult>)? = null,
    /**
     * Search a place name in the place index of the road data on the phone (#90), offline; the
     * places nearest to the second argument come first among equal matches.
     */
    val searchPlacesOffline: (suspend (String, io.github.nanunic9379.rideplan.ride.LatLon?) -> OfflinePlaces)? = null,
    /** Select one of the alternatives returned by the local router. */
    val selectAlternative: (Ride) -> Unit = {},
    /**
     * Loops from a start (#168), see [LoopSearch], with the ride's riding mode and bike, only on the
     * road data already on the phone. [turn] turns every direction; [progress] counts engine calls.
     * Null where there is no engine on the phone.
     */
    val findLoops: (suspend (start: io.github.nanunic9379.rideplan.ride.LatLon, target: LoopTarget, turn: Double, progress: (Int) -> Unit) -> LoopOutcome)? = null,
)

/**
 * What the chosen options cost, measured on the real ride against the fastest route (#30).
 * Below 5% nothing is said; from 20% up the warning is highlighted.
 */
@Composable
fun DetourNote(info: RouteInfo) {
    val share = info.extraShare ?: return
    val base = info.baseline ?: return
    if (share < 0.05) return
    val long = share >= RouteInfo.LONG_DETOUR
    val text = stringResource(
        if (long) Res.string.route_detour_long else Res.string.route_detour,
        "${(share * 100).roundToInt()}",
        io.github.nanunic9379.rideplan.personal.distanceText((info.km - base.km).coerceAtLeast(0.0)),
        durationText((info.seconds - base.seconds).coerceAtLeast(0.0)),
    )
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (long) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun curvesLabel(level: Curves): String = when (level) {
    Curves.NORMAL -> stringResource(Res.string.route_curves_normal)
    Curves.SOME -> stringResource(Res.string.route_curves_some)
    Curves.MORE -> stringResource(Res.string.route_curves_more)
    Curves.MAX -> stringResource(Res.string.route_curves_max)
}

/**
 * Route state in the ride sheet. Things that need a decision (download, retry) get a
 * tinted card with a full-width 56 dp button; waiting gets a progress bar.
 */
@Composable
fun RouteSection(state: RouteState, actions: RouteActions?, ride: Ride? = null, background: RoadDataStatus? = null) {
    // One state crossfades into the next; a download's progress stays the same content.
    AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = { (fadeIn(Motion.enter()) togetherWith Motion.fadeOut).using(SizeTransform(clip = false)) },
        label = "route",
    ) { shown ->
        when (shown) {
            RouteState.Idle -> when (background) {
                is RoadDataStatus.Ready ->
                    Text(stringResource(Res.string.road_data_ready), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                is RoadDataStatus.Details, is RoadDataStatus.DetailsReady -> RouteFirstStatus(background)
                else -> Unit
            }
            RouteState.Checking -> Waiting(stringResource(Res.string.route_checking))
            RouteState.Computing -> Waiting(stringResource(Res.string.route_computing))
            is RouteState.NotCovered -> NotCoveredText(shown)
            is RouteState.NeedsData -> if (background is RoadDataStatus.Downloading) BackgroundDownload(background)
            else if ((shown.waitingForWifi || background is RoadDataStatus.WaitingForWifi) && !lacksSpace(shown.download, shown.freeBytes)) WifiWaitCard(
                shown.download.bytes,
                onDownloadNow = actions?.let { a -> { a.downloadOnMobile(shown.download) } },
            ) { AreaList(shown.download) } else StatusCard(
                icon = AppIcons.Download,
                text = if (shown.onMobile) stringResource(Res.string.route_mobile_ask, formatBytes(shown.download.bytes))
                    else stringResource(Res.string.route_needs_data, dataName(shown.download), formatBytes(shown.download.bytes)) + " " + spaceNote(shown.download),
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
            ) {
                AreaList(shown.download)
                val short = lacksSpace(shown.download, shown.freeBytes)
                if (short) {
                    Text(
                        stringResource(Res.string.route_area_no_space, formatBytes(shown.download.tileBytes), formatBytes(FREE_MARGIN_BYTES), formatBytes(shown.freeBytes ?: 0)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (actions != null && !short) {
                    if (shown.onMobile) {
                        Button(onClick = { actions.downloadOnMobile(shown.download) }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                            Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(stringResource(Res.string.route_mobile_confirm))
                        }
                        TextButton(onClick = actions.retry, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
                            Text(stringResource(Res.string.route_mobile_wait))
                        }
                    } else {
                    Button(onClick = { actions.download(shown.download) }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                        Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(Res.string.route_download))
                    }
                    }
                }
            }
            is RouteState.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (shown.automatic) stringResource(
                        Res.string.route_auto_fetching,
                        shown.areaNames.joinToString(", ").ifEmpty { dataName(shown.download) },
                        formatBytes(shown.done),
                        formatBytes(shown.download.bytes),
                    ) else stringResource(
                        Res.string.route_downloading,
                        dataName(shown.download),
                        formatBytes(shown.done),
                        formatBytes(shown.download.bytes),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                LinearProgressIndicator(
                    progress = { (shown.done.toFloat() / shown.download.bytes.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (actions != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = actions.cancel, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
                    }
                }
            }
            is RouteState.Failed -> StatusCard(
                icon = AppIcons.Warning,
                text = failureText(shown),
                container = MaterialTheme.colorScheme.errorContainer,
                content = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                if (actions != null) {
                    OutlinedButton(onClick = actions.retry, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                        Text(stringResource(Res.string.route_retry))
                    }
                }
            }
        }
    }
    if (state == RouteState.Idle && ride != null && ride.routeAlternatives.isNotEmpty() && actions != null) {
        ChoiceBar(
            ride.routeChoicesInStableOrder().mapIndexedNotNull { index, candidate ->
                val route = candidate.route ?: return@mapIndexedNotNull null
                val chosen = index == ride.routeChoiceIndex
                Choice(
                    stringResource(Res.string.route_alternative, index + 1, distanceText(route.km), durationText(route.seconds)),
                    chosen,
                    { if (!chosen) actions.selectAlternative(candidate) },
                )
            },
        )
    }
    if (state == RouteState.Idle && ride != null && ride.stops.size > 2) {
        Text(stringResource(Res.string.route_alternatives_two_stops), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Over the mobile-data limit (#418): says it waits for Wi-Fi; "Download now" forces it for this one. */
@Composable
internal fun WifiWaitCard(bytes: Long, onDownloadNow: (() -> Unit)?, extra: @Composable () -> Unit = {}) {
    StatusCard(
        icon = AppIcons.Download,
        text = stringResource(Res.string.road_data_waiting_wifi, formatBytes(bytes), formatBytes(AutoData.SMALL_BYTES)),
        container = MaterialTheme.colorScheme.tertiaryContainer,
        content = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        extra()
        if (onDownloadNow != null) {
            TextButton(onClick = onDownloadNow, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.road_data_download_now))
            }
        }
    }
}

/** The road data states of the route card, for the screenshot tests (#418). Sizes are made up; the strings are the real ones. */
@Composable
fun RoadDataStatesPreview() {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WifiWaitCard(212_000_000, onDownloadNow = {})
        BackgroundDownload(RoadDataStatus.Downloading(89_000_000, 212_000_000))
        Text(stringResource(Res.string.road_data_ready), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RouteFirstStatus(RoadDataStatus.Details(38_000_000, 91_000_000))
        RouteFirstStatus(RoadDataStatus.DetailsReady(91_000_000))
    }
}

/**
 * Route first (#898): the route is ready and the navigation details load in the background
 * ([RoadDataStatus.Details]), then everything is on the phone ([RoadDataStatus.DetailsReady]).
 */
@Composable
internal fun RouteFirstStatus(status: RoadDataStatus) {
    val loading = status as? RoadDataStatus.Details
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(if (loading != null) Res.string.route_first_ready_title else Res.string.route_first_done_title),
            style = MaterialTheme.typography.titleSmall,
        )
        if (loading != null) {
            Text(stringResource(Res.string.route_first_ready_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.route_first_details_title), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${loading.percent}%", style = MaterialTheme.typography.bodyMedium)
            }
            LinearProgressIndicator(progress = { loading.percent / 100f }, modifier = Modifier.fillMaxWidth())
            Text(
                stringResource(Res.string.route_first_details_progress, formatBytes(loading.done), formatBytes(loading.total)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (status is RoadDataStatus.DetailsReady) {
            Text(
                stringResource(Res.string.route_first_done_text, formatBytes(status.bytes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Road data of a saved ride fetched by the background download (#418): a percentage and a bar, nothing to press. */
@Composable
private fun BackgroundDownload(status: RoadDataStatus.Downloading) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.road_data_downloading_bg, "${status.percent}%"), style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(progress = { status.percent / 100f }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun StatusCard(icon: ImageVector, text: String, container: Color, content: Color, action: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = container, contentColor = content)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null)
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            action()
        }
    }
}

/**
 * A ride across several areas (#664): which areas it needs and how much each one downloads, so the
 * total in the sentence above is no surprise. Nothing for a ride in one area.
 */
@Composable
private fun AreaList(download: DataDownload) {
    val shares = (download as? AreasDownload)?.shares?.takeIf { it.size > 1 } ?: return
    AreaShares(shares)
}

/** The list itself: a divider, one row per area with its size on the right, and the total. */
@Composable
internal fun AreaShares(shares: List<AreaShare>) {
    val line = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.25f)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = line)
        Text(stringResource(Res.string.route_areas_title, shares.size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 2.dp))
        for (share in shares) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(areaDisplayName(share.id, share.name), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (share.onPhone) stringResource(Res.string.route_area_on_phone) else formatBytes(share.bytes),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.End,
                )
            }
        }
        HorizontalDivider(color = line)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.route_areas_total), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(formatBytes(shares.sumOf { it.bytes }), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
        }
    }
}

/**
 * Screenshot-test preview (#664): the card of a ride across three areas, with enough space or
 * with [freeBytes] too small for it. Sizes are made up; the strings are the real ones.
 */
@Composable
fun AreasDownloadPreview(freeBytes: Long? = null) {
    val shares = listOf(
        AreaShare("france-south", "France south", 410_000_000),
        AreaShare("switzerland", "Switzerland", 0),
        AreaShare("it", "Italy", 380_000_000),
    )
    val bytes = shares.sumOf { it.bytes }
    val tile = 2_000_000_000L
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        StatusCard(
            icon = AppIcons.Download,
            text = stringResource(Res.string.route_needs_data, stringResource(Res.string.region_around_ride_many, shares.size), formatBytes(bytes)) + " " +
                stringResource(Res.string.route_needs_space, formatBytes(tile)),
            container = MaterialTheme.colorScheme.tertiaryContainer,
            content = MaterialTheme.colorScheme.onTertiaryContainer,
        ) {
            AreaShares(shares)
            if (freeBytes != null) {
                Text(
                    stringResource(Res.string.route_area_no_space, formatBytes(tile), formatBytes(FREE_MARGIN_BYTES), formatBytes(freeBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun Waiting(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

/** Note under a routed ride: which data was used. */
@Composable
fun routeDoneNote(info: RouteInfo): String {
    val dates = info.osmDates.ifEmpty { listOf(OsmAreaDate(info.regionId, info.osmDate)) }
    val labels = mutableListOf<String>()
    dates.forEach { item ->
        val area = areaName(item.area)
        labels += "$area: ${osmDateText(item.date)}"
    }
    val byArea = labels.joinToString(" · ")
    return stringResource(Res.string.route_done_note, byArea)
}

/**
 * The one "3 h 10 min" for every screen, in the language of the app (no-break spaces from the
 * strings): a function from whole minutes, usable in callbacks outside composition.
 */
@Composable
fun durationFormatter(): (Int) -> String {
    val minutesOnly = stringResource(Res.string.ride_duration_min, "\u0001")
    val hoursAndMinutes = stringResource(Res.string.ride_duration, "\u0001", "\u0002")
    return { total ->
        if (total < 60) minutesOnly.replace("\u0001", "$total")
        else hoursAndMinutes.replace("\u0001", "${total / 60}").replace("\u0002", (total % 60).toString().padStart(2, '0'))
    }
}

@Composable
fun durationText(seconds: Double): String = durationFormatter()((seconds / 60).roundToInt())

@Composable
internal fun failureText(state: RouteState.Failed): String = when (state.error) {
    RouteError.NETWORK -> stringResource(Res.string.route_err_network)
    RouteError.CHECKSUM -> stringResource(Res.string.route_err_checksum)
    RouteError.NO_SPACE -> StorageFull.numbersOf(state.detail)
        ?.let { (needed, free) -> stringResource(Res.string.route_err_no_space_numbers, formatBytes(needed), formatBytes(free)) }
        ?: stringResource(Res.string.route_err_no_space)
    RouteError.NO_ROUTE -> stringResource(Res.string.route_err_no_route)
    // The engine's own text (state.detail) is for logs only, never shown (#843).
    RouteError.ENGINE -> when (EngineFailure.of(state.detail)) {
        EngineFailure.TOO_MANY_STOPS -> stringResource(Res.string.route_err_engine_stops)
        EngineFailure.TOO_LONG -> stringResource(Res.string.route_err_engine_long)
        EngineFailure.TOO_MANY_AVOIDS -> stringResource(Res.string.route_err_engine_avoid)
        EngineFailure.NO_ROAD -> stringResource(Res.string.route_err_no_route)
        EngineFailure.GENERIC -> stringResource(Res.string.route_err_engine)
    }
    RouteError.WIFI_ONLY -> stringResource(Res.string.route_err_wifi)
}

@Composable
private fun dataName(download: DataDownload): String = when (download) {
    is RegionDownload -> regionName(download.region.id)
    is AreasDownload -> if (download.parts.size > 1) stringResource(Res.string.region_around_ride_many, download.parts.size) else stringResource(Res.string.region_around_ride)
    is CellsDownload -> stringResource(Res.string.region_around_ride)
}

@Composable
internal fun regionName(id: String): String = when (id) {
    "it-nord-ovest" -> stringResource(Res.string.region_it_nord_ovest)
    "it-nord-est" -> stringResource(Res.string.region_it_nord_est)
    "it-centro" -> stringResource(Res.string.region_it_centro)
    "it-sud" -> stringResource(Res.string.region_it_sud)
    "it-calabria-sicilia" -> stringResource(Res.string.region_it_calabria_sicilia)
    "it-sardegna" -> stringResource(Res.string.region_it_sardegna)
    else -> id
}

/** "410 MB", "1.2 GB": at a glance, not to the byte. */

internal fun formatBytes(bytes: Long): String {
    val mb = bytes / 1_000_000.0
    return if (mb < 1000) "${mb.roundToLong()} MB" else "${(mb / 100).roundToLong() / 10.0} GB"
}
