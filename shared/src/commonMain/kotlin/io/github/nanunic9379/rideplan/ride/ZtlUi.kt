package io.github.nanunic9379.rideplan.ride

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.dateText
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.localMinutesOfDay
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.layers_lez_sub
import io.github.nanunic9379.rideplan.resources.lez_info
import io.github.nanunic9379.rideplan.resources.lez_title
import io.github.nanunic9379.rideplan.resources.lez_unnamed
import io.github.nanunic9379.rideplan.resources.closure_osm
import io.github.nanunic9379.rideplan.resources.ztl_active
import io.github.nanunic9379.rideplan.resources.ztl_allowed
import io.github.nanunic9379.rideplan.resources.ztl_allowed_moped
import io.github.nanunic9379.rideplan.resources.ztl_avoid
import io.github.nanunic9379.rideplan.resources.ztl_card_departure
import io.github.nanunic9379.rideplan.resources.ztl_card_explain
import io.github.nanunic9379.rideplan.resources.ztl_card_no_way
import io.github.nanunic9379.rideplan.resources.ztl_card_status_active
import io.github.nanunic9379.rideplan.resources.ztl_card_status_unknown
import io.github.nanunic9379.rideplan.resources.ztl_card_title
import io.github.nanunic9379.rideplan.resources.ztl_chip_active
import io.github.nanunic9379.rideplan.resources.ztl_chip_outside
import io.github.nanunic9379.rideplan.resources.ztl_chip_unknown
import io.github.nanunic9379.rideplan.resources.ztl_data_line
import io.github.nanunic9379.rideplan.resources.ztl_data_line_nodate
import io.github.nanunic9379.rideplan.resources.ztl_exempt_no
import io.github.nanunic9379.rideplan.resources.ztl_exempt_partial
import io.github.nanunic9379.rideplan.resources.ztl_exempt_unknown
import io.github.nanunic9379.rideplan.resources.ztl_exempt_yes
import io.github.nanunic9379.rideplan.resources.ztl_legend_active
import io.github.nanunic9379.rideplan.resources.ztl_legend_lez
import io.github.nanunic9379.rideplan.resources.ztl_legend_outside
import io.github.nanunic9379.rideplan.resources.ztl_legend_title
import io.github.nanunic9379.rideplan.resources.ztl_legend_unknown
import io.github.nanunic9379.rideplan.resources.ztl_map_title
import io.github.nanunic9379.rideplan.resources.ztl_mapped_rules
import io.github.nanunic9379.rideplan.resources.ztl_note
import io.github.nanunic9379.rideplan.resources.ztl_offer_always
import io.github.nanunic9379.rideplan.resources.ztl_offer_later
import io.github.nanunic9379.rideplan.resources.ztl_outside
import io.github.nanunic9379.rideplan.resources.ztl_rule_checked
import io.github.nanunic9379.rideplan.resources.ztl_rule_note
import io.github.nanunic9379.rideplan.resources.ztl_rule_source
import io.github.nanunic9379.rideplan.resources.ztl_trust_1
import io.github.nanunic9379.rideplan.resources.ztl_trust_2
import io.github.nanunic9379.rideplan.resources.ztl_trust_3
import io.github.nanunic9379.rideplan.resources.ztl_trust_4
import io.github.nanunic9379.rideplan.resources.ztl_trust_data
import io.github.nanunic9379.rideplan.resources.ztl_trust_key
import io.github.nanunic9379.rideplan.resources.ztl_trust_lead
import io.github.nanunic9379.rideplan.resources.ztl_trust_link
import io.github.nanunic9379.rideplan.resources.ztl_trust_ok
import io.github.nanunic9379.rideplan.resources.ztl_trust_title
import io.github.nanunic9379.rideplan.resources.ztl_unknown
import io.github.nanunic9379.rideplan.resources.ztl_unnamed
import io.github.nanunic9379.rideplan.resources.ztl_vehicle_mopeds
import io.github.nanunic9379.rideplan.resources.ztl_vehicle_motorcycles
import io.github.nanunic9379.rideplan.resources.ztl_card_quiet
import io.github.nanunic9379.rideplan.route.Lez
import io.github.nanunic9379.rideplan.route.RoadNotes
import io.github.nanunic9379.rideplan.route.Ztl
import io.github.nanunic9379.rideplan.route.ZtlExemption
import io.github.nanunic9379.rideplan.route.ZtlMap
import io.github.nanunic9379.rideplan.route.ZtlOnRide
import io.github.nanunic9379.rideplan.route.ZtlTime
import io.github.nanunic9379.rideplan.route.ZtlVehicle
import io.github.nanunic9379.rideplan.route.ZtlVerdict
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.layers.FillLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource

/**
 * What the rider has chosen about restricted zones (ZTL) while planning (#287), read by the ride
 * sheet: whose rules apply, the "Warn in route planning" switch, whether "Always avoid zones in
 * new routes" was already offered and the honesty sheet already shown. The defaults are the quiet
 * ones (nothing is offered), so a screen that does not care shows no extra surface.
 */
class ZtlPlanning(
    val vehicle: ZtlVehicle = ZtlVehicle.MOTORCYCLE,
    val warn: Boolean = true,
    val avoidOffered: Boolean = true,
    val trustSeen: Boolean = true,
    /** The rider answered the offer: true = always avoid zones in new routes. */
    val onAvoidOffer: (Boolean) -> Unit = {},
    val onTrustSeen: () -> Unit = {},
    /** The date of the road notes file, shown as "data of ...". */
    val dataDate: String? = null,
)

/** Every ZTL and low-emission zone of the road-notes file, and its date, loaded once from the phone (#287). */
data class RoadZones(val ztl: List<Ztl> = emptyList(), val lez: List<Lez> = emptyList(), val date: String? = null) {
    companion object {
        val NONE = RoadZones()

        internal fun of(notes: RoadNotes?): RoadZones =
            if (notes == null) NONE else RoadZones(notes.ztl.orEmpty(), notes.lez.orEmpty(), notes.osmDate.take(10).ifBlank { null })
    }
}

/** The zones of the road-notes file; empty while loading and without the file. Nothing is asked of a server. */
@Composable
internal fun rememberRoadZones(load: (suspend () -> RoadNotes?)?): RoadZones {
    val zones by produceState(RoadZones.NONE, load) {
        value = try {
            RoadZones.of(load?.invoke())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RoadZones.NONE
        }
    }
    return zones
}

// ---- words ----------------------------------------------------------------------------------

@Composable
internal fun ztlVehicleName(vehicle: ZtlVehicle): String =
    stringResource(if (vehicle == ZtlVehicle.MOPED) Res.string.ztl_vehicle_mopeds else Res.string.ztl_vehicle_motorcycles)

/** "Motorcycles: not exempt": what the checked rule, or failing that the map tags, say for [vehicle]. */
@Composable
internal fun ztlExemptText(zone: Ztl, vehicle: ZtlVehicle, verdict: ZtlVerdict): String {
    val checked = zone.exemption(vehicle)
    val id = when {
        checked == ZtlExemption.ALLOWED -> Res.string.ztl_exempt_yes
        checked == ZtlExemption.NOT_ALLOWED -> Res.string.ztl_exempt_no
        checked == ZtlExemption.PARTIAL -> Res.string.ztl_exempt_partial
        verdict == ZtlVerdict.ALLOWED -> Res.string.ztl_exempt_yes
        verdict == ZtlVerdict.ACTIVE || verdict == ZtlVerdict.OUTSIDE_HOURS -> Res.string.ztl_exempt_no
        else -> Res.string.ztl_exempt_unknown
    }
    return stringResource(id, ztlVehicleName(vehicle))
}

/** The plain sentence of one zone at one time: what the mapped rules say, always with "check the signs". */
@Composable
internal fun ztlSentence(name: String, verdict: ZtlVerdict, vehicle: ZtlVehicle, date: String, clock: String): String = when (verdict) {
    ZtlVerdict.ACTIVE -> stringResource(Res.string.ztl_active, name, date, clock)
    ZtlVerdict.OUTSIDE_HOURS -> stringResource(Res.string.ztl_outside, name, date, clock)
    ZtlVerdict.ALLOWED -> stringResource(if (vehicle == ZtlVehicle.MOPED) Res.string.ztl_allowed_moped else Res.string.ztl_allowed, name)
    ZtlVerdict.UNKNOWN -> stringResource(Res.string.ztl_unknown, name)
}

@Composable
private fun ztlVerdictChip(verdict: ZtlVerdict): String? = when (verdict) {
    ZtlVerdict.ACTIVE -> stringResource(Res.string.ztl_chip_active)
    ZtlVerdict.OUTSIDE_HOURS -> stringResource(Res.string.ztl_chip_outside)
    ZtlVerdict.UNKNOWN -> stringResource(Res.string.ztl_chip_unknown)
    ZtlVerdict.ALLOWED -> null
}

/** A rounded status pill: [strong] is the filled one ("Active now"), the other is the tinted one. */
@Composable
internal fun ZtlChip(text: String, strong: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (strong) scheme.primary else scheme.tertiaryContainer,
        contentColor = if (strong) scheme.onPrimary else scheme.onTertiaryContainer,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

/** The checked rule of a zone: its note, where it comes from and when it was checked. Nothing when there is none. */
@Composable
internal fun ZtlRuleLines(zone: Ztl, modifier: Modifier = Modifier) {
    if (zone.ruleNote == null && zone.ruleSource == null && zone.ruleChecked == null) return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        zone.ruleNote?.let { Text(stringResource(Res.string.ztl_rule_note, it), style = MaterialTheme.typography.bodyMedium) }
        zone.ruleSource?.let { Text(stringResource(Res.string.ztl_rule_source, it), style = MaterialTheme.typography.bodySmall, color = muted) }
        zone.ruleChecked?.let { Text(stringResource(Res.string.ztl_rule_checked, it), style = MaterialTheme.typography.bodySmall, color = muted) }
    }
}

// ---- the sheet of a zone tapped on the map ---------------------------------------------------

/**
 * A ZTL tapped on the map (#287): its name, two status pills, what the mapped rules say now, the
 * checked rule with its source and date, the tags as written, and always "check the signs".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ZtlSheet(zone: Ztl, vehicle: ZtlVehicle, dataDate: String?, onDismiss: () -> Unit) {
    val day = remember { today() }
    val minute = remember { localMinutesOfDay() }
    var trust by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        ZtlSheetContent(zone, vehicle, ZtlTime.of(day, minute), dateText(day), StopPlan.timeText(minute, is24HourClock()), dataDate, onTrust = { trust = true })
    }
    if (trust) ZtlTrustSheet { trust = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ZtlSheetContent(zone: Ztl, vehicle: ZtlVehicle, at: ZtlTime, date: String, clock: String, dataDate: String?, onTrust: (() -> Unit)?) {
    val name = zone.name(Locale.current.language) ?: stringResource(Res.string.ztl_unnamed)
    val verdict = zone.check(vehicle, at)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Warning, contentDescription = null, tint = ZtlColor)
            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text(stringResource(Res.string.ztl_map_title), style = MaterialTheme.typography.labelMedium, color = muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ztlVerdictChip(verdict)?.let { ZtlChip(it, strong = verdict == ZtlVerdict.ACTIVE) }
            ZtlChip(ztlExemptText(zone, vehicle, verdict), strong = false)
        }
        Text(ztlSentence(name, verdict, vehicle, date, clock), style = MaterialTheme.typography.bodyLarge)
        zone.raw.takeIf { it.isNotEmpty() }?.let { Text(stringResource(Res.string.ztl_mapped_rules, it), style = MaterialTheme.typography.bodyMedium, color = muted) }
        ZtlRuleLines(zone)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ZtlDataLine(dataDate, onTrust)
    }
}

/** The line every ZTL surface carries: where the data comes from, how it can be wrong, and the way to the honesty sheet. */
@Composable
internal fun ZtlDataLine(dataDate: String?, onTrust: (() -> Unit)?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            if (dataDate != null) stringResource(Res.string.ztl_data_line, dataDate) else stringResource(Res.string.ztl_data_line_nodate),
            style = MaterialTheme.typography.bodySmall, color = muted,
        )
        if (onTrust != null) TextButton(onClick = onTrust, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ztl_trust_link)) }
    }
}

/** A low-emission zone tapped on the map: information only (#287). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LezSheet(zone: Lez, dataDate: String?, onDismiss: () -> Unit) {
    var trust by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LezSheetContent(zone, dataDate, onTrust = { trust = true })
    }
    if (trust) ZtlTrustSheet { trust = false }
}

@Composable
internal fun LezSheetContent(zone: Lez, dataDate: String?, onTrust: (() -> Unit)?) {
    val name = zone.name(Locale.current.language) ?: stringResource(Res.string.lez_unnamed)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(Res.string.lez_title), style = MaterialTheme.typography.labelMedium, color = muted)
        Text(stringResource(Res.string.lez_info), style = MaterialTheme.typography.bodyLarge)
        zone.raw.takeIf { it.isNotEmpty() }?.let { Text(stringResource(Res.string.closure_osm, it), style = MaterialTheme.typography.bodySmall, color = muted) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ZtlDataLine(dataDate, onTrust)
    }
}

// ---- "How much can you trust this?" -------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ZtlTrustSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        ZtlTrustContent(onClose = onDismiss)
    }
}

/** The one plain sheet that says what the data cannot do. "No warning does not mean no zone" must never be removed. */
@Composable
internal fun ZtlTrustContent(onClose: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.ztl_trust_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(Res.string.ztl_trust_lead), style = MaterialTheme.typography.bodyLarge)
        listOf(Res.string.ztl_trust_1, Res.string.ztl_trust_2, Res.string.ztl_trust_3, Res.string.ztl_trust_4).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("•", style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(line), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Surface(shape = Radius.Control, color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
            Text(
                stringResource(Res.string.ztl_trust_key),
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
        }
        Text(stringResource(Res.string.ztl_trust_data), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        if (onClose != null) {
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                Text(stringResource(Res.string.ztl_trust_ok))
            }
        }
    }
}

// ---- the warning in the ride sheet --------------------------------------------------------------

/**
 * One ZTL on the ride (#287). A zone that is active or unreadable at the departure is the tinted
 * card of the design: which zone and where, what it means for this vehicle, the checked rule and
 * the button that routes around it. A zone that is not (outside its hours, open to the vehicle)
 * is a quiet line, no alert.
 */
@Composable
internal fun ZtlWarningCard(
    z: ZtlOnRide,
    vehicle: ZtlVehicle,
    language: String,
    at: ZtlTime,
    date: String,
    clock: String,
    noWayAround: Boolean,
    onAvoid: (() -> Unit)?,
) {
    val name = z.zone.name(language) ?: stringResource(Res.string.ztl_unnamed)
    val verdict = z.check(vehicle, at)
    if (verdict != ZtlVerdict.ACTIVE && verdict != ZtlVerdict.UNKNOWN) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (verdict == ZtlVerdict.ALLOWED) {
                Text(stringResource(Res.string.ztl_card_quiet, name, ztlVehicleName(vehicle).lowercase()), style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(ztlSentence(name, verdict, vehicle, date, clock), style = MaterialTheme.typography.bodyLarge)
            }
            ZtlRuleLines(z.zone)
        }
        return
    }
    val scheme = MaterialTheme.colorScheme
    Surface(shape = Radius.Card, color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Icon(AppIcons.Warning, contentDescription = null, modifier = Modifier.size(26.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(Res.string.ztl_card_title, name, distanceText(z.fromKm)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val exempt = ztlExemptText(z.zone, vehicle, verdict)
                    Text(
                        stringResource(if (verdict == ZtlVerdict.ACTIVE) Res.string.ztl_card_status_active else Res.string.ztl_card_status_unknown, exempt),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Text(stringResource(Res.string.ztl_card_explain), style = MaterialTheme.typography.bodyMedium)
            z.zone.raw.takeIf { it.isNotEmpty() }?.let { Text(stringResource(Res.string.ztl_mapped_rules, it), style = MaterialTheme.typography.bodySmall) }
            Text(stringResource(Res.string.ztl_card_departure, date, clock), style = MaterialTheme.typography.bodyMedium)
            ZtlRuleLines(z.zone)
            if (noWayAround) Text(stringResource(Res.string.ztl_card_no_way), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            if (onAvoid != null) {
                Button(onClick = onAvoid, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.ztl_avoid))
                }
            }
        }
    }
}

/** "Always avoid zones in new routes", offered once at the first ZTL warning (#287); either answer ends the offer. */
@Composable
internal fun ZtlAvoidOffer(onAnswer: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = { onAnswer(true) }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
            Text(stringResource(Res.string.ztl_offer_always))
        }
        TextButton(onClick = { onAnswer(false) }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.ztl_offer_later)) }
    }
}

/** The disclaimer under the ZTL cards of the ride sheet, with the way to the honesty sheet. */
@Composable
internal fun ZtlFooter(dataDate: String?, onTrust: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(Res.string.ztl_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ZtlDataLine(dataDate, onTrust)
    }
}

// ---- the map -----------------------------------------------------------------------------------

/**
 * Every mapped ZTL as a soft fill and an outline once a town fills the screen, ride or not (#287).
 * The outline says whether the zone applies at the time of looking: solid = active now, dashed =
 * outside the mapped hours (or open to this vehicle: quieter, no fill), dotted = rules that cannot be read.
 */
@Composable
internal fun ZtlZonesLayer(zones: List<Ztl>, vehicle: ZtlVehicle = ZtlVehicle.MOTORCYCLE) {
    if (zones.isEmpty()) return
    val now = remember(zones, vehicle) { ZtlTime.of(today(), localMinutesOfDay()) }
    val lines by produceState(EMPTY_FEATURES, zones, vehicle, now) { value = withContext(Dispatchers.Default) { ZtlMap.lineGeoJson(zones, vehicle, now) } }
    val fill by produceState(EMPTY_FEATURES, zones, vehicle, now) { value = withContext(Dispatchers.Default) { ZtlMap.fillGeoJson(zones, vehicle, now) } }
    val lineSource = rememberGeoJsonSource(GeoJsonData.JsonString(lines))
    val fillSource = rememberGeoJsonSource(GeoJsonData.JsonString(fill))
    FillLayer(id = "map-ztl-fill", source = fillSource, minZoom = ZtlMap.MIN_ZOOM, color = const(ZtlColor), opacity = const(0.16f))
    LineLayer(
        id = "map-ztl-active", source = lineSource, minZoom = ZtlMap.MIN_ZOOM,
        filter = feature["s"] eq const(ZtlMap.Look.ACTIVE.code), color = const(ZtlColor), width = const(3.dp),
    )
    LineLayer(
        id = "map-ztl-outside", source = lineSource, minZoom = ZtlMap.MIN_ZOOM,
        filter = feature["s"] eq const(ZtlMap.Look.OUTSIDE.code), color = const(ZtlColor), width = const(3.dp), dasharray = const(listOf<Number>(3, 2)),
    )
    LineLayer(
        id = "map-ztl-exempt", source = lineSource, minZoom = ZtlMap.MIN_ZOOM,
        filter = feature["s"] eq const(ZtlMap.Look.EXEMPT.code), color = const(ZtlColor), opacity = const(0.6f), width = const(2.dp), dasharray = const(listOf<Number>(3, 2)),
    )
    LineLayer(
        id = "map-ztl-unknown", source = lineSource, minZoom = ZtlMap.MIN_ZOOM,
        filter = feature["s"] eq const(ZtlMap.Look.UNKNOWN.code), color = const(ZtlColor), width = const(3.dp), dasharray = const(listOf<Number>(1, 2)),
    )
}

/** Low-emission zones (ZBE): a grey outline and a faint fill, information only, a layer of their own (#287). */
@Composable
internal fun LezZonesLayer(zones: List<Lez>) {
    if (zones.isEmpty()) return
    val lines by produceState(EMPTY_FEATURES, zones) { value = withContext(Dispatchers.Default) { ZtlMap.lezLineGeoJson(zones) } }
    val fill by produceState(EMPTY_FEATURES, zones) { value = withContext(Dispatchers.Default) { ZtlMap.lezFillGeoJson(zones) } }
    val lineSource = rememberGeoJsonSource(GeoJsonData.JsonString(lines))
    val fillSource = rememberGeoJsonSource(GeoJsonData.JsonString(fill))
    FillLayer(id = "map-lez-fill", source = fillSource, minZoom = ZtlMap.MIN_ZOOM, color = const(LezColor), opacity = const(0.12f))
    LineLayer(id = "map-lez-line", source = lineSource, minZoom = ZtlMap.MIN_ZOOM, color = const(LezColor), width = const(2.dp))
}

/** The grey of low-emission zones: apart from the amber of ZTL, so the two are never mistaken. */
internal val LezColor = Color(0xFF6B7B8C)

/** The key to the zone outlines, under the ZTL switch of the map layers (#287): never colour alone. */
@Composable
internal fun ZtlLegend(showLez: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = modifier, shape = Radius.Card, color = scheme.surfaceContainerHigh) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.ztl_legend_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            LegendLine(ZtlColor, floatArrayOf(), stringResource(Res.string.ztl_legend_active))
            LegendLine(ZtlColor, floatArrayOf(7f, 4f), stringResource(Res.string.ztl_legend_outside))
            LegendLine(ZtlColor, floatArrayOf(1f, 5f), stringResource(Res.string.ztl_legend_unknown))
            if (showLez) LegendLine(LezColor, floatArrayOf(), stringResource(Res.string.ztl_legend_lez))
            if (showLez) Text(stringResource(Res.string.layers_lez_sub), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LegendLine(color: Color, dash: FloatArray, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.foundation.Canvas(Modifier.size(width = 30.dp, height = 6.dp)) {
            drawLine(
                color = color,
                start = androidx.compose.ui.geometry.Offset(0f, size.height / 2),
                end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2),
                strokeWidth = 3.dp.toPx(),
                pathEffect = if (dash.isEmpty()) null else androidx.compose.ui.graphics.PathEffect.dashPathEffect(dash.map { it * density }.toFloatArray()),
            )
        }
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
