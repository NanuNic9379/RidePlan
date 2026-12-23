package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.intl.Locale
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.know_avoided_line
import io.github.nanunic9379.rideplan.resources.know_avoided_title
import io.github.nanunic9379.rideplan.resources.know_cameras_line
import io.github.nanunic9379.rideplan.resources.know_cameras_title
import io.github.nanunic9379.rideplan.resources.know_clear_borders
import io.github.nanunic9379.rideplan.resources.know_clear_bans
import io.github.nanunic9379.rideplan.resources.know_clear_closures
import io.github.nanunic9379.rideplan.resources.know_clear_ztl
import io.github.nanunic9379.rideplan.resources.know_closure_closed
import io.github.nanunic9379.rideplan.resources.know_closure_line
import io.github.nanunic9379.rideplan.resources.know_closure_partly
import io.github.nanunic9379.rideplan.resources.know_closure_unknown
import io.github.nanunic9379.rideplan.resources.know_closures_title
import io.github.nanunic9379.rideplan.resources.know_country_line
import io.github.nanunic9379.rideplan.resources.know_fuel_long_title
import io.github.nanunic9379.rideplan.resources.know_recomputed_title
import io.github.nanunic9379.rideplan.resources.know_sunset_line
import io.github.nanunic9379.rideplan.resources.know_sunset_title
import io.github.nanunic9379.rideplan.resources.know_toll_line
import io.github.nanunic9379.rideplan.resources.know_toll_title
import io.github.nanunic9379.rideplan.resources.know_ztl_line
import io.github.nanunic9379.rideplan.resources.know_ztl_title
import io.github.nanunic9379.rideplan.resources.closure_avoiding
import io.github.nanunic9379.rideplan.resources.closure_unnamed
import io.github.nanunic9379.rideplan.resources.fuel_longest
import io.github.nanunic9379.rideplan.resources.fuel_none
import io.github.nanunic9379.rideplan.resources.road_condition_title
import io.github.nanunic9379.rideplan.resources.route_bans_title
import io.github.nanunic9379.rideplan.resources.route_diff_title
import io.github.nanunic9379.rideplan.resources.track_bans_motorroad
import io.github.nanunic9379.rideplan.resources.track_bans_motorway
import io.github.nanunic9379.rideplan.resources.track_bans_no_access
import io.github.nanunic9379.rideplan.resources.track_bans_title
import io.github.nanunic9379.rideplan.resources.track_recomputed
import io.github.nanunic9379.rideplan.resources.track_recomputed_undo
import io.github.nanunic9379.rideplan.route.BanKind
import io.github.nanunic9379.rideplan.route.ClosureRule
import io.github.nanunic9379.rideplan.route.CountryWarnings
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.TollRates
import io.github.nanunic9379.rideplan.route.TrackBans
import io.github.nanunic9379.rideplan.route.TrackClosures
import io.github.nanunic9379.rideplan.route.unroutedTrack
import io.github.nanunic9379.rideplan.resources.track_closed_title
import io.github.nanunic9379.rideplan.route.TollEstimateSection
import io.github.nanunic9379.rideplan.route.moneyText
import io.github.nanunic9379.rideplan.route.rememberTollEstimate
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * One thing to know about a ride (#498): an icon, one bold line, one muted line, and [detail], the
 * full section with its buttons, shown when the card is opened. Every warning the ride sheet used
 * to stack is one of these.
 */
internal class KnowItem(
    val key: String,
    val icon: ImageVector,
    /** Icon colour; [Color.Unspecified] keeps the colours of the icon itself. */
    val tint: Color,
    val title: String,
    val line: String?,
    val startsOpen: Boolean = false,
    /** What opens under the card; null = the two lines say it all. */
    val detail: (@Composable () -> Unit)? = null,
)

/** What there is to know, and what was checked and found nothing (named for the rider). */
internal class KnowReport(val items: List<KnowItem>, val clear: List<String>) {
    val count: Int get() = items.size
}

/** The things the ride sheet reads from the settings and the platform to build [rememberKnow]. */
internal class KnowInputs(
    val state: RideScreenState,
    val routeActions: RouteActions?,
    val bike: Bike?,
    val busy: Boolean,
    val tollEstimate: Boolean,
    val onTollEstimate: ((Boolean) -> Unit)?,
    val tollRates: Map<String, TollRates.Rate>,
    val routeDiffWarning: Boolean,
    val onRouteDiffWarning: ((Boolean) -> Unit)?,
    val openFile: (() -> Unit)?,
    val sunsetWarnings: Boolean,
    val fuelCost: FuelCostSettings?,
    /** Reported road conditions (#736); the unpaved stretches of the road data are listed even without any. */
    val roadConditions: RoadConditionsInput = RoadConditionsInput.NONE,
    /** "Count as dark" lead before sunset, in minutes (#231). */
    val darkLeadMinutes: Int = 0,
    /** Restricted zones in planning (#287): whose rules apply, the switch, the one-time offer and honesty sheet. */
    val ztl: ZtlPlanning = ZtlPlanning(),
)

/**
 * Every warning of the ride, as cards in the order that matters most on the road: sunset, the
 * route that is not the sender's, banned roads, fuel, closures, restricted zones, borders, tolls,
 * cameras. The checks run here, always, so the count on the ride sheet is right before the list is
 * opened; the cards only draw what was found.
 */
@Composable
internal fun rememberKnow(inputs: KnowInputs): KnowReport {
    val state = inputs.state
    val ride = state.ride ?: return KnowReport(emptyList(), emptyList())
    val actions = inputs.routeActions
    val planning = state.plan != null
    val items = ArrayList<KnowItem>()
    val clear = ArrayList<String>()
    val warn = MaterialTheme.colorScheme.primary
    val bad = MaterialTheme.colorScheme.error
    val cool = MaterialTheme.colorScheme.tertiary
    val h24 = is24HourClock()

    // Arriving after sunset, from the planned times (#231).
    val sunset = remember(ride.stops, ride.route, ride.date, inputs.sunsetWarnings, inputs.darkLeadMinutes) {
        if (!inputs.sunsetWarnings) return@remember null
        val table = Timetable.of(ride)
        if (!table.hasTimes) return@remember null
        val now = Clock.System.now().toEpochMilliseconds()
        val offset = localUtcOffsetMinutes(now)
        // The ride's own day when it has one (#231), else today.
        val day = ride.date?.takeIf { it >= RideWeather.localDay(now, offset) }
        val midnight = if (day != null) RideWeather.midnightOf(day, offset) else SunsetWatch.localMidnight(now, offset)
        val found = SunsetWatch.forSheet(table, ride.stops, midnight, inputs.darkLeadMinutes) ?: return@remember null
        Triple(SunsetWatch.clockMinutes(found.sunsetMillis, offset), table.rows.getOrNull(found.stopIndex)?.arrival, found)
    }
    if (sunset != null) {
        val (sunsetMinutes, arrival, _) = sunset
        val arrives = arrival?.let { StopPlan.timeText(it % StopPlan.MINUTES_PER_DAY, h24) }
        items += KnowItem(
            "sunset", AppIcons.Moon, warn,
            stringResource(Res.string.know_sunset_title),
            if (arrives != null) stringResource(Res.string.know_sunset_line, StopPlan.timeText(sunsetMinutes, h24), arrives) else null,
        )
    }

    // A ride received by link that computes differently from the sender's (#105).
    var diffHidden by remember(ride.sent) { mutableStateOf(false) }
    val diff = remember(ride.sent, ride.route, ride.stops, ride.sharedOptions) { RouteDifference.of(ride) }
    if (inputs.routeDiffWarning && !diffHidden && diff != null) {
        items += KnowItem(
            "diff", AppIcons.Warning, bad,
            stringResource(Res.string.route_diff_title, distanceText(diff.diffKm)),
            stringResource(diff.reason.text),
        ) {
            RouteDifferenceSection(ride, inputs.routeDiffWarning, inputs.onRouteDiffWarning, inputs.openFile, onHidden = { diffHidden = true })
        }
    }

    // Roads closed to the bike: an imported track drawn as it is (#9), or a computed route that
    // still touches a motorroad (#77). A track over a pass closed on the ride day is flagged here too (#145).
    // The route says whether motorways were banned for it (#148: only where a crossed country forbids the bike); an imported track keeps the safe rule.
    val noMotorways = inputs.bike?.avoidsMotorways == true && ride.route?.options?.noMotorways != false
    val ban = rememberBanCheck(ride, noMotorways, actions?.checkTrack)
    val roadsApply = actions?.roadNotes != null && !ride.straightLines && !planning
    val notes = rememberNotesOnRide(if (roadsApply) ride.line else emptyList(), ride.lengthKm, actions?.roadNotes.takeIf { roadsApply })
    val language = Locale.current.language
    val trackClosed = if (ride.unroutedTrack) TrackClosures.closedOn(notes?.closures.orEmpty(), rideMonthDay(ride), rideDayStarts(ride)) else emptyList()
    val recompute: ((TrackBans) -> Unit)? = actions?.takeIf { !inputs.busy }?.let { a -> { bans -> a.editStops(state.recomputeTrack(ride, bans.stretches)) } }
    val banned = (ban as? BanCheck.Done)?.takeIf { !it.bans.isEmpty }
    if (banned != null || trackClosed.isNotEmpty()) {
        items += KnowItem(
            "bans", AppIcons.Block, bad,
            stringResource(if (banned != null) Res.string.track_bans_title else Res.string.track_closed_title),
            if (banned != null) banLine(banned.bans) else closureTitle(trackClosed.first(), language),
        ) { TrackBansContent(banned ?: BanCheck.Running, onRecompute = recompute, closed = trackClosed, ride = ride) }
    }
    if (ride.motorroads.isNotEmpty()) {
        val motorroads = TrackBans(ride.motorroads, 0.0, 0.0)
        items += KnowItem(
            "motorroads", AppIcons.Block, bad,
            stringResource(Res.string.route_bans_title), banLine(motorroads),
        ) { MotorroadsSection(ride) }
    }
    // Reports and unpaved stretches of the road, in one list (#736); only once there is a route on roads.
    val conditionItems = rememberRoadConditionItems(ride, inputs.roadConditions, planning)
    if (conditionItems.isNotEmpty()) {
        items += KnowItem(
            "conditions", AppIcons.Warning, warn,
            stringResource(Res.string.road_condition_title), roadConditionSummary(conditionItems),
        ) { RoadConditionSection(conditionItems, inputs.roadConditions) }
    }
    if (state.trackOriginal != null && actions != null) {
        items += KnowItem(
            "recomputed", AppIcons.Route, cool,
            stringResource(Res.string.know_recomputed_title), stringResource(Res.string.track_recomputed),
            startsOpen = true,
        ) {
            OutlinedButton(
                onClick = { state.undoTrackRecompute()?.let(actions.editStops) },
                modifier = Modifier.heightIn(min = Touch.Min),
                shape = io.github.nanunic9379.rideplan.ui.Radius.Control,
            ) { Text(stringResource(Res.string.track_recomputed_undo)) }
        }
    }

    // Fuel: only a stretch longer than the bike's range, or no station at all, is a warning (#7).
    val fuelLoad = actions?.fuelStations
    val fuelApplies = fuelLoad != null && !ride.straightLines && !planning
    val fuel = if (fuelApplies) rememberFuelView(ride, fuelLoad!!) else FuelView.Unknown
    if (fuel is FuelView.Ready) {
        val range = inputs.bike?.rangeKm?.toDouble()
        val over = range?.let(fuel.report::overRange).orEmpty()
        val detail: @Composable () -> Unit = { FuelSection(state, actions, inputs.bike, inputs.fuelCost) }
        if (over.isNotEmpty()) {
            items += KnowItem(
                "fuel", AppIcons.Fuel, warn,
                stringResource(Res.string.know_fuel_long_title),
                stringResource(Res.string.fuel_longest, distanceText(fuel.report.longest.km)),
                detail = detail,
            )
        } else if (fuel.report.stations.isEmpty()) {
            items += KnowItem("fuel", AppIcons.Fuel, warn, stringResource(Res.string.fuel_none), null, detail = detail)
        }
    }

    // Seasonal closures, restricted zones and cameras (#13, #287), and the roads the route avoids.
    // A closure the track-ban card already lists for an unrouted track is not listed twice (#145).
    val closures = TrackClosures.without(notes?.closures.orEmpty(), trackClosed)
    if (closures.isNotEmpty() || ride.avoid.isNotEmpty()) {
        val title = when {
            closures.size == 1 -> closureTitle(closures.first(), language)
            closures.size > 1 -> pluralStringResource(Res.plurals.know_closures_title, closures.size, closures.size)
            ride.avoid.size == 1 -> stringResource(Res.string.closure_avoiding, ride.avoid.first().name ?: stringResource(Res.string.closure_unnamed))
            else -> pluralStringResource(Res.plurals.know_avoided_title, ride.avoid.size, ride.avoid.size)
        }
        items += KnowItem(
            "closures", AppIcons.Snowflake, cool, title,
            stringResource(if (closures.isNotEmpty()) Res.string.know_closure_line else Res.string.know_avoided_line),
        ) { RoadNotesSection(state, actions, setOf(RoadPart.CLOSURES)) }
    } else if (notes != null) clear += stringResource(Res.string.know_clear_closures)
    val ztl = notes?.ztl.orEmpty().takeIf { inputs.ztl.warn }.orEmpty()
    if (ztl.isNotEmpty()) {
        items += KnowItem(
            "ztl", AppIcons.Warning, ZtlColor,
            pluralStringResource(Res.plurals.know_ztl_title, ztl.size, ztl.size),
            stringResource(Res.string.know_ztl_line),
        ) { RoadNotesSection(state, actions, setOf(RoadPart.ZTL), inputs.ztl) }
    } else if (notes != null && inputs.ztl.warn) clear += stringResource(Res.string.know_clear_ztl)

    // The countries the ride crosses and their rules (#15).
    val home = Locale.current.region
    val line = ride.line
    val borders by produceState<CountryWarnings?>(null, line, home) {
        value = withContext(Dispatchers.Default) { CountryWarnings.forLine(line, home, smallBike = ride.route?.options?.noMotorways == true) }
    }
    borders?.let { warnings ->
        if (warnings.notices.isNotEmpty()) {
            items += KnowItem(
                "countries", AppIcons.Map, cool,
                warnings.countries.map { countryName(it) }.joinToString(" → "),
                pluralStringResource(Res.plurals.know_country_line, warnings.notices.size, warnings.notices.size),
            ) { CountryWarningsContent(warnings) }
        } else clear += stringResource(Res.string.know_clear_borders)
    }

    // What a computed road the rider could pay for: the toll estimate (#404).
    val toll = rememberTollEstimate(ride, inputs.tollRates)
    if (inputs.tollEstimate && toll != null) {
        items += KnowItem(
            "tolls", AppIcons.Route, cool,
            stringResource(Res.string.know_toll_title, moneyText(toll.roundedCost.toString(), toll.currency)),
            stringResource(Res.string.know_toll_line, distanceText(toll.pricedKm)),
        ) { TollEstimateSection(ride, inputs.tollEstimate, inputs.onTollEstimate, inputs.tollRates) }
    }

    val cameras = notes?.cameras.orEmpty()
    if (cameras.isNotEmpty()) {
        items += KnowItem(
            "cameras", AppIcons.SpeedCameraMarker, Color.Unspecified,
            pluralStringResource(Res.plurals.know_cameras_title, cameras.size, cameras.size),
            stringResource(Res.string.know_cameras_line),
        ) { RoadNotesSection(state, actions, setOf(RoadPart.CAMERAS)) }
    }

    // A computed road keeps to the rules of the bike: that is checked too.
    if (ride.route != null && ride.motorroads.isEmpty()) clear += stringResource(Res.string.know_clear_bans)
    else if (ban is BanCheck.Done && ban.bans.isEmpty) clear += stringResource(Res.string.know_clear_bans)
    return KnowReport(items, clear)
}

@Composable
internal fun closureTitle(c: io.github.nanunic9379.rideplan.route.ClosureOnRide, language: String): String {
    val name = c.closure.name(language) ?: stringResource(Res.string.closure_unnamed)
    val rule = c.rule
    return when {
        rule is ClosureRule.Seasonal && rule.closed.isNotEmpty() -> stringResource(Res.string.know_closure_closed, name, periodsText(rule.closed))
        rule is ClosureRule.Seasonal && rule.partly.isNotEmpty() -> stringResource(Res.string.know_closure_partly, name, periodsText(rule.partly))
        else -> stringResource(Res.string.know_closure_unknown, name)
    }
}

/** The biggest ban of a check in one line: how much of the ride is on roads the bike may not use. */
@Composable
private fun banLine(bans: TrackBans): String? {
    val kind = BanKind.entries.firstOrNull { bans.metres(it) > 0 } ?: return null
    val length = distanceText(bans.metres(kind) / 1000)
    return stringResource(
        when (kind) {
            BanKind.MOTORWAY -> Res.string.track_bans_motorway
            BanKind.NO_ACCESS -> Res.string.track_bans_no_access
            BanKind.MOTORROAD -> Res.string.track_bans_motorroad
        },
        length,
    )
}
