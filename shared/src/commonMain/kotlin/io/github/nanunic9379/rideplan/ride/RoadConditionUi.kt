package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.dateText
import io.github.nanunic9379.rideplan.personal.distanceNumber
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.road_condition_badge_osm
import io.github.nanunic9379.rideplan.resources.road_condition_badge_report
import io.github.nanunic9379.rideplan.resources.road_condition_cat_damaged
import io.github.nanunic9379.rideplan.resources.road_condition_cat_loose
import io.github.nanunic9379.rideplan.resources.road_condition_cat_oil
import io.github.nanunic9379.rideplan.resources.road_condition_cat_other
import io.github.nanunic9379.rideplan.resources.road_condition_cat_pothole
import io.github.nanunic9379.rideplan.resources.road_condition_cat_roadworks
import io.github.nanunic9379.rideplan.resources.road_condition_cat_unspecified
import io.github.nanunic9379.rideplan.resources.road_condition_close
import io.github.nanunic9379.rideplan.resources.road_condition_conf_high
import io.github.nanunic9379.rideplan.resources.road_condition_conf_line
import io.github.nanunic9379.rideplan.resources.road_condition_conf_low
import io.github.nanunic9379.rideplan.resources.road_condition_conf_medium
import io.github.nanunic9379.rideplan.resources.road_condition_conf_none
import io.github.nanunic9379.rideplan.resources.road_condition_confidence
import io.github.nanunic9379.rideplan.resources.road_condition_confirmations
import io.github.nanunic9379.rideplan.resources.road_condition_days_ago
import io.github.nanunic9379.rideplan.resources.road_condition_dir_e
import io.github.nanunic9379.rideplan.resources.road_condition_dir_n
import io.github.nanunic9379.rideplan.resources.road_condition_dir_ne
import io.github.nanunic9379.rideplan.resources.road_condition_dir_nw
import io.github.nanunic9379.rideplan.resources.road_condition_dir_s
import io.github.nanunic9379.rideplan.resources.road_condition_dir_se
import io.github.nanunic9379.rideplan.resources.road_condition_dir_sw
import io.github.nanunic9379.rideplan.resources.road_condition_dir_w
import io.github.nanunic9379.rideplan.resources.road_condition_dirt
import io.github.nanunic9379.rideplan.resources.road_condition_disputes
import io.github.nanunic9379.rideplan.resources.road_condition_expired
import io.github.nanunic9379.rideplan.resources.road_condition_expires
import io.github.nanunic9379.rideplan.resources.road_condition_expires_date
import io.github.nanunic9379.rideplan.resources.road_condition_gravel
import io.github.nanunic9379.rideplan.resources.road_condition_join
import io.github.nanunic9379.rideplan.resources.road_condition_mark_resolved
import io.github.nanunic9379.rideplan.resources.road_condition_no_expiry
import io.github.nanunic9379.rideplan.resources.road_condition_none_note
import io.github.nanunic9379.rideplan.resources.road_condition_not_so
import io.github.nanunic9379.rideplan.resources.road_condition_ago_dir
import io.github.nanunic9379.rideplan.resources.road_condition_osm
import io.github.nanunic9379.rideplan.resources.road_condition_osm_confidence
import io.github.nanunic9379.rideplan.resources.road_condition_osm_note
import io.github.nanunic9379.rideplan.resources.road_condition_osm_source
import io.github.nanunic9379.rideplan.resources.road_condition_osm_validity
import io.github.nanunic9379.rideplan.resources.road_condition_other
import io.github.nanunic9379.rideplan.resources.road_condition_own
import io.github.nanunic9379.rideplan.resources.road_condition_own_note
import io.github.nanunic9379.rideplan.resources.road_condition_position
import io.github.nanunic9379.rideplan.resources.road_condition_question
import io.github.nanunic9379.rideplan.resources.road_condition_range
import io.github.nanunic9379.rideplan.resources.road_condition_reports
import io.github.nanunic9379.rideplan.resources.road_condition_resolved
import io.github.nanunic9379.rideplan.resources.road_condition_row_report
import io.github.nanunic9379.rideplan.resources.road_condition_row_unpaved
import io.github.nanunic9379.rideplan.resources.road_condition_sev_high
import io.github.nanunic9379.rideplan.resources.road_condition_sev_low
import io.github.nanunic9379.rideplan.resources.road_condition_sev_medium
import io.github.nanunic9379.rideplan.resources.road_condition_source
import io.github.nanunic9379.rideplan.resources.road_condition_still_there
import io.github.nanunic9379.rideplan.resources.road_condition_stretch
import io.github.nanunic9379.rideplan.resources.know_title
import io.github.nanunic9379.rideplan.resources.road_condition_title
import io.github.nanunic9379.rideplan.resources.road_condition_today
import io.github.nanunic9379.rideplan.resources.road_condition_unpaved
import io.github.nanunic9379.rideplan.resources.road_condition_unpaved_count
import io.github.nanunic9379.rideplan.resources.road_condition_unpaved_not_avoided
import io.github.nanunic9379.rideplan.resources.road_condition_validity
import io.github.nanunic9379.rideplan.route.Compass
import io.github.nanunic9379.rideplan.route.ConditionAction
import io.github.nanunic9379.rideplan.route.ConditionCategory
import io.github.nanunic9379.rideplan.route.ConditionSeverity
import io.github.nanunic9379.rideplan.route.ConfidenceLevel
import io.github.nanunic9379.rideplan.route.ReportDetail
import io.github.nanunic9379.rideplan.route.Rough
import io.github.nanunic9379.rideplan.route.RoadCondition
import io.github.nanunic9379.rideplan.route.RoadConditionDetails
import io.github.nanunic9379.rideplan.route.RoadConditionItem
import io.github.nanunic9379.rideplan.route.RoadConditionsAlong
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import kotlin.time.Clock

/**
 * The road conditions the screens read and act on (#736, #737, epic #623): the reported
 * [conditions] stored on the phone, who the rider is, and how a change is saved.
 *
 * Whoever owns the storage builds this; the screens only match it to the ride they show.
 */
class RoadConditionsInput(
    val conditions: List<RoadCondition> = emptyList(),
    /** The local pseudonymous rider id: reports with this author are "yours". */
    val riderId: String = "",
    /** Saves a change: the store's `update(id, block)`. Null = read only. */
    val update: ((id: String, change: (RoadCondition) -> RoadCondition?) -> Unit)? = null,
) {
    /** Does [action] on report [id] for this rider, now. */
    fun act(id: String, action: ConditionAction) {
        val save = update ?: return
        val now = Clock.System.now().toEpochMilliseconds()
        save(id) { RoadConditionDetails.apply(it, action, riderId, now) }
    }

    companion object {
        /** No reports yet: the unpaved stretches of the road data are still listed. */
        val NONE = RoadConditionsInput()
    }
}

/**
 * The "Road condition" list of the ride on screen: its unpaved stretches and the stored reports it
 * passes, in order along the route. Empty until there is a route on roads: nothing is shown on a
 * ride drawn with straight lines, nor while planning (#623).
 */
@Composable
fun rememberRoadConditionItems(ride: Ride?, input: RoadConditionsInput, planning: Boolean = false): List<RoadConditionItem> {
    val applies = ride != null && !planning && !ride.straightLines && ride.line.size >= 2
    return remember(applies, ride?.line, ride?.surfaces, ride?.lengthKm, input.conditions) {
        if (!applies || ride == null) return@remember emptyList()
        val now = Clock.System.now().toEpochMilliseconds()
        RoadConditionsAlong.forRoute(ride.line, input.conditions, now, ride.surfaces, bans = null, totalKm = ride.lengthKm)
    }
}

/** Stable identity of a row, so an open detail survives the list being rebuilt. */
val RoadConditionItem.conditionKey: String
    get() = when (this) {
        is RoadConditionItem.Report -> "r-" + onRide.condition.id + "-" + onRide.m.toLong()
        is RoadConditionItem.Unpaved -> "u-" + stretch.fromM.toLong() + "-" + stretch.toM.toLong()
        is RoadConditionItem.Banned -> "b-" + fromM.toLong()
    }

// ---- words ------------------------------------------------------------------------------------

internal fun categoryRes(c: ConditionCategory): StringResource = when (c) {
    ConditionCategory.UNSPECIFIED -> Res.string.road_condition_cat_unspecified
    ConditionCategory.POTHOLE -> Res.string.road_condition_cat_pothole
    ConditionCategory.LOOSE_MATERIAL -> Res.string.road_condition_cat_loose
    ConditionCategory.DAMAGED_ASPHALT -> Res.string.road_condition_cat_damaged
    ConditionCategory.OIL_WET -> Res.string.road_condition_cat_oil
    ConditionCategory.ROADWORKS -> Res.string.road_condition_cat_roadworks
    ConditionCategory.OTHER -> Res.string.road_condition_cat_other
}

internal fun severityRes(s: ConditionSeverity): StringResource = when (s) {
    ConditionSeverity.LOW -> Res.string.road_condition_sev_low
    ConditionSeverity.MEDIUM -> Res.string.road_condition_sev_medium
    ConditionSeverity.HIGH -> Res.string.road_condition_sev_high
}

private fun confidenceRes(c: ConfidenceLevel): StringResource = when (c) {
    ConfidenceLevel.LOW -> Res.string.road_condition_conf_low
    ConfidenceLevel.MEDIUM -> Res.string.road_condition_conf_medium
    ConfidenceLevel.HIGH -> Res.string.road_condition_conf_high
}

private fun compassRes(c: Compass): StringResource = when (c) {
    Compass.NORTH -> Res.string.road_condition_dir_n
    Compass.NORTH_EAST -> Res.string.road_condition_dir_ne
    Compass.EAST -> Res.string.road_condition_dir_e
    Compass.SOUTH_EAST -> Res.string.road_condition_dir_se
    Compass.SOUTH -> Res.string.road_condition_dir_s
    Compass.SOUTH_WEST -> Res.string.road_condition_dir_sw
    Compass.WEST -> Res.string.road_condition_dir_w
    Compass.NORTH_WEST -> Res.string.road_condition_dir_nw
}

private fun roughRes(r: Rough): StringResource = if (r == Rough.GRAVEL) Res.string.road_condition_gravel else Res.string.road_condition_dirt

@Composable
private fun join(a: String, b: String) = stringResource(Res.string.road_condition_join, a, b)

@Composable
private fun reportedText(d: ReportDetail, bearing: Double?): String {
    val ago = if (d.ageDays <= 0) stringResource(Res.string.road_condition_today) else pluralStringResource(Res.plurals.road_condition_days_ago, d.ageDays, d.ageDays)
    return if (bearing == null) ago else stringResource(Res.string.road_condition_ago_dir, ago, stringResource(compassRes(Compass.of(bearing))))
}

@Composable
private fun expiryText(d: ReportDetail, withDate: Boolean): String = when {
    d.status == io.github.nanunic9379.rideplan.route.ConditionStatus.RESOLVED -> stringResource(Res.string.road_condition_resolved)
    d.daysLeft <= 0 -> stringResource(Res.string.road_condition_expired)
    withDate -> pluralStringResource(Res.plurals.road_condition_expires_date, d.daysLeft, d.daysLeft, dateText(d.expiresAt))
    else -> pluralStringResource(Res.plurals.road_condition_expires, d.daysLeft, d.daysLeft)
}

@Composable
private fun confidenceDetailText(d: ReportDetail): String {
    val counts = buildList {
        if (d.confirmations > 0) add(pluralStringResource(Res.plurals.road_condition_confirmations, d.confirmations, d.confirmations))
        if (d.disputes > 0) add(pluralStringResource(Res.plurals.road_condition_disputes, d.disputes, d.disputes))
    }.ifEmpty { listOf(stringResource(Res.string.road_condition_conf_none)) }.joinToString(", ")
    val level = stringResource(confidenceRes(d.confidence)).replaceFirstChar { it.uppercase() }
    return stringResource(Res.string.road_condition_conf_line, level, counts)
}

// ---- the ride sheet section -------------------------------------------------------------------

/** The one-line summary of the list: "2 reports · 1 unpaved stretch". */
@Composable
internal fun roadConditionSummary(items: List<RoadConditionItem>, unpavedNotAvoided: Boolean = false): String {
    val reports = items.count { it is RoadConditionItem.Report }
    val unpaved = items.count { it is RoadConditionItem.Unpaved }
    return listOfNotNull(
        stringResource(Res.string.road_condition_unpaved_not_avoided).takeIf { unpavedNotAvoided && unpaved > 0 },
        pluralStringResource(Res.plurals.road_condition_reports, reports, reports).takeIf { reports > 0 },
        pluralStringResource(Res.plurals.road_condition_unpaved_count, unpaved, unpaved).takeIf { unpaved > 0 },
    ).joinToString(" · ")
}

/**
 * "Road condition" in the ride sheet (#736): reports and unpaved stretches in one list, ordered by
 * kilometre. A tap on a row opens its detail ([RoadConditionDetailSheet]). Says plainly that no
 * report is not a good road.
 */
@Composable
internal fun RoadConditionSection(items: List<RoadConditionItem>, input: RoadConditionsInput, nowMs: Long = Clock.System.now().toEpochMilliseconds()) {
    var selected by remember { mutableStateOf<String?>(null) }
    val now = nowMs
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEach { item ->
            if (item !is RoadConditionItem.Banned) ConditionRow(item, input.riderId, now) { selected = item.conditionKey }
        }
        Text(
            stringResource(Res.string.road_condition_none_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    val current = items.firstOrNull { it.conditionKey == selected }
    if (current != null) RoadConditionDetailSheet(current, input) { selected = null }
}

@Composable
private fun ConditionRow(item: RoadConditionItem, riderId: String, nowMs: Long, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Min).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val high = item is RoadConditionItem.Report && item.onRide.condition.severity == ConditionSeverity.HIGH
        Icon(
            if (item is RoadConditionItem.Report) AppIcons.Warning else AppIcons.Route,
            contentDescription = null,
            tint = if (high) colors.error else colors.primary,
            modifier = Modifier.padding(top = 2.dp).size(20.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when (item) {
                is RoadConditionItem.Report -> {
                    val c = item.onRide.condition
                    val d = RoadConditionDetails.of(c, riderId, nowMs)
                    Text(
                        stringResource(Res.string.road_condition_row_report, stringResource(categoryRes(c.category)), stringResource(severityRes(c.severity)), distanceText(item.fromM / 1000)),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(reportedText(d, item.onRide.bearingDeg), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Text(
                        join(stringResource(if (d.own) Res.string.road_condition_own else Res.string.road_condition_other), expiryText(d, withDate = false)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                is RoadConditionItem.Unpaved -> {
                    Text(
                        stringResource(Res.string.road_condition_row_unpaved, distanceText((item.toM - item.fromM) / 1000), distanceNumber(item.fromM / 1000), distanceText(item.toM / 1000)),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(stringResource(roughRes(item.stretch.kind)), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Text(
                        join(join(stringResource(Res.string.road_condition_osm), stringResource(confidenceRes(ConfidenceLevel.MEDIUM))), stringResource(Res.string.road_condition_no_expiry)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                is RoadConditionItem.Banned -> Unit
            }
        }
        Icon(AppIcons.Chevron, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp).size(18.dp))
    }
}

// ---- the detail (#737) ------------------------------------------------------------------------

/** The detail of one row, in a sheet over the ride sheet. Actions save through [input]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoadConditionDetailSheet(item: RoadConditionItem, input: RoadConditionsInput, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val now = remember(item) { Clock.System.now().toEpochMilliseconds() }
        RoadConditionDetailContent(
            item, input.riderId, now,
            onAction = { action ->
                val report = item as? RoadConditionItem.Report ?: return@RoadConditionDetailContent
                input.act(report.onRide.condition.id, action)
                onDismiss()
            },
            onClose = onDismiss,
        )
    }
}

/** The detail itself, without the sheet around it: category, severity, source, confidence, expiry and the three actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoadConditionDetailContent(item: RoadConditionItem, riderId: String, nowMs: Long, onAction: (ConditionAction) -> Unit, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (item) {
            is RoadConditionItem.Report -> {
                val c = item.onRide.condition
                val d = RoadConditionDetails.of(c, riderId, nowMs)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(categoryRes(c.category)),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    Tag(stringResource(severityRes(c.severity)), strong = c.severity == ConditionSeverity.HIGH)
                }
                Fact(
                    Res.string.road_condition_position,
                    join(distanceText(item.fromM / 1000), stringResource(compassRes(Compass.of(c.headingDeg ?: item.onRide.bearingDeg)))),
                )
                Fact(Res.string.road_condition_source, stringResource(if (d.own) Res.string.road_condition_own else Res.string.road_condition_other))
                Fact(Res.string.road_condition_confidence, confidenceDetailText(d))
                Fact(Res.string.road_condition_validity, expiryText(d, withDate = true))
                if (d.canResolve) {
                    if (d.canReview) Text(stringResource(Res.string.road_condition_question), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (d.canReview) {
                            Button(onClick = { onAction(ConditionAction.CONFIRM) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                                Text(stringResource(Res.string.road_condition_still_there))
                            }
                            OutlinedButton(onClick = { onAction(ConditionAction.DISPUTE) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                                Text(stringResource(Res.string.road_condition_not_so))
                            }
                        }
                        OutlinedButton(onClick = { onAction(ConditionAction.RESOLVE) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                            Text(stringResource(Res.string.road_condition_mark_resolved))
                        }
                    }
                    if (d.own) Text(stringResource(Res.string.road_condition_own_note), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Tag(stringResource(Res.string.road_condition_badge_report), strong = false)
            }
            is RoadConditionItem.Unpaved -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(Res.string.road_condition_unpaved) + " · " + stringResource(roughRes(item.stretch.kind)),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                }
                Text(stringResource(Res.string.road_condition_stretch, distanceText((item.toM - item.fromM) / 1000)), style = MaterialTheme.typography.bodyLarge)
                Fact(
                    Res.string.road_condition_position,
                    stringResource(Res.string.road_condition_range, distanceNumber(item.fromM / 1000), distanceText(item.toM / 1000)),
                )
                Fact(Res.string.road_condition_source, stringResource(Res.string.road_condition_osm_source))
                Fact(Res.string.road_condition_confidence, stringResource(Res.string.road_condition_osm_confidence))
                Fact(Res.string.road_condition_validity, stringResource(Res.string.road_condition_osm_validity))
                Text(stringResource(Res.string.road_condition_osm_note), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Tag(stringResource(Res.string.road_condition_badge_osm), strong = false)
            }
            is RoadConditionItem.Banned -> Unit
        }
        OutlinedButton(onClick = onClose, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.road_condition_close)) }
    }
}

@Composable
private fun Fact(label: StringResource, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun Tag(text: String, strong: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = Radius.Tag,
        color = if (strong) colors.errorContainer else colors.surfaceContainerHighest,
        contentColor = if (strong) colors.onErrorContainer else colors.onSurface,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) }
}

// ---- the map (#736) ---------------------------------------------------------------------------

/** The reported conditions of [items] as pins on the route map, severe ones in a deeper red. */
@Composable
fun RoadConditionLayers(items: List<RoadConditionItem>) {
    val reports = items.filterIsInstance<RoadConditionItem.Report>()
    val json = remember(reports) { conditionPinsJson(reports) }
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    val size = DpSize(36.dp, 44.dp)
    SymbolLayer(
        id = "ride-conditions",
        source = source,
        filter = feature["sev"].asString() eq const("other"),
        iconImage = image(rememberVectorPainter(AppIcons.RoadConditionMarker), size = size),
        iconAnchor = const(SymbolAnchor.Bottom),
        // Collision thins the pins out at whole-route zoom; the minor ones also wait for a readable zoom.
        minZoom = io.github.nanunic9379.rideplan.ROUTE_MARKER_MIN_ZOOM,
    )
    SymbolLayer(
        id = "ride-conditions-high",
        source = source,
        filter = feature["sev"].asString() eq const("high"),
        iconImage = image(rememberVectorPainter(AppIcons.RoadConditionMarkerHigh), size = size),
        iconAnchor = const(SymbolAnchor.Bottom),
        // Severe reports stay at every zoom, but collision keeps them from piling on the line.
    )
}

/** Hand-made GeoJSON, one point per report with its severity class ("high" or "other"). */
internal fun conditionPinsJson(reports: List<RoadConditionItem.Report>): String =
    reports.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") {
        val c = it.onRide.condition
        val sev = if (c.severity == ConditionSeverity.HIGH) "high" else "other"
        """{"type":"Feature","properties":{"sev":"$sev"},"geometry":{"type":"Point","coordinates":[${c.lon},${c.lat}]}}"""
    }

/** The pin size on the map: a tap counts on the drawn pin ([RoadConditionLayers]). */
val RoadConditionPinSize = DpSize(36.dp, 44.dp)

// ---- previews for the screenshot tests (#188) -------------------------------------------------

private const val PREVIEW_NOW = 1_800_000_000_000L
private const val PREVIEW_DAY = RoadCondition.MS_PER_DAY

private fun previewReport(
    id: String, category: ConditionCategory, severity: ConditionSeverity, km: Double, author: String, ageDays: Int, expiresInDays: Int,
    status: io.github.nanunic9379.rideplan.route.ConditionStatus = io.github.nanunic9379.rideplan.route.ConditionStatus.ACTIVE,
    reviews: List<io.github.nanunic9379.rideplan.route.ConditionReview> = emptyList(),
) = RoadConditionItem.Report(
    io.github.nanunic9379.rideplan.route.ConditionOnRide(
        RoadCondition(
            id, category, severity, 45.0, 10.0, headingDeg = 0.0, createdAt = PREVIEW_NOW - ageDays * PREVIEW_DAY,
            expiresAt = PREVIEW_NOW + expiresInDays * PREVIEW_DAY, status = status, authorId = author, reviews = reviews,
        ),
        km * 1000, 3.0, 0.0,
    ),
)

private val PreviewPothole = previewReport("p", ConditionCategory.POTHOLE, ConditionSeverity.HIGH, 12.4, "me", 2, 12)
private val PreviewOil = previewReport(
    "o", ConditionCategory.OIL_WET, ConditionSeverity.MEDIUM, 41.0, "me", 6, 1,
    reviews = listOf(io.github.nanunic9379.rideplan.route.ConditionReview("me", true, PREVIEW_NOW)),
)
private val PreviewUnpaved = RoadConditionItem.Unpaved(io.github.nanunic9379.rideplan.route.RoughStretch(58_000.0, 61_200.0, Rough.GRAVEL))

/** "Road condition" in the ride sheet: two reports and an unpaved stretch in km order, open. */
@Composable
fun RoadConditionListPreview() {
    val items = listOf(PreviewPothole, PreviewOil, PreviewUnpaved)
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.know_title), style = MaterialTheme.typography.titleLarge)
        KnowCard(
            KnowItem(
                "conditions", AppIcons.Warning, MaterialTheme.colorScheme.primary,
                stringResource(Res.string.road_condition_title), roadConditionSummary(items), startsOpen = true,
            ) { RoadConditionSection(items, RoadConditionsInput(riderId = "me"), PREVIEW_NOW) },
        )
    }
}

/** The detail of a rider's own severe report: only "Resolved" and the note on why their own confirmation adds nothing. */
@Composable
fun RoadConditionReportDetailPreview() =
    RoadConditionDetailContent(PreviewPothole, "me", PREVIEW_NOW, onAction = {}, onClose = {})

/** The detail of an unpaved stretch from the map data: read only. */
@Composable
fun RoadConditionUnpavedDetailPreview() =
    RoadConditionDetailContent(PreviewUnpaved, "me", PREVIEW_NOW, onAction = {}, onClose = {})

/** The detail of another rider's report: confirm, dispute and resolve are all there. */
@Composable
fun RoadConditionOtherReportDetailPreview() =
    RoadConditionDetailContent(PreviewOil, "someone-else", PREVIEW_NOW, onAction = {}, onClose = {})
