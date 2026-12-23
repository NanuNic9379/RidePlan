package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.resources.ztl_card_status_active
import io.github.nanunic9379.rideplan.resources.ztl_card_status_unknown
import io.github.nanunic9379.rideplan.resources.ztl_rule_checked
import io.github.nanunic9379.rideplan.resources.nav_ztl_ahead
import io.github.nanunic9379.rideplan.resources.nav_ztl_unnamed_ahead
import io.github.nanunic9379.rideplan.resources.nav_ztl_inside_title
import io.github.nanunic9379.rideplan.resources.nav_ztl_inside_text
import io.github.nanunic9379.rideplan.resources.nav_ztl_check
import io.github.nanunic9379.rideplan.resources.nav_ztl_reroute
import io.github.nanunic9379.rideplan.resources.nav_ztl_dismiss
import io.github.nanunic9379.rideplan.ride.ztlExemptText
import io.github.nanunic9379.rideplan.route.AvoidedRoad
import io.github.nanunic9379.rideplan.route.ZtlVerdict
import io.github.nanunic9379.rideplan.ui.Touch
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.localMinutesOfDay
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_say_ztl
import io.github.nanunic9379.rideplan.ride.ZtlColor
import io.github.nanunic9379.rideplan.ride.lineJson
import io.github.nanunic9379.rideplan.route.Ztl
import io.github.nanunic9379.rideplan.route.ZtlNearbyWatch
import io.github.nanunic9379.rideplan.route.ZtlOnRide
import io.github.nanunic9379.rideplan.route.ZtlTime
import io.github.nanunic9379.rideplan.route.ZtlVehicle
import io.github.nanunic9379.rideplan.route.ZtlWatch
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** The ZTL zone boundaries and restricted roads met on the navigated line (#287), drawn under the route. */
@Composable
internal fun ZtlLayer(zones: List<ZtlOnRide>) {
    val json = remember(zones) {
        zones.map { it.zone }.distinctBy { it.id }.mapNotNull { z -> (if (z.isArea) z.ring else z.line).takeIf { it.size >= 2 }?.let(::lineJson) }
            .joinToString(",", """{"type":"FeatureCollection","features":[""", "]}")
    }
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    LineLayer(id = "nav-ztl", source = source, color = const(ZtlColor), width = const(3.dp))
}

/** What the ZTL banner shows: the zone, how far, inside or not, and whether the voice says it now. */
private data class ZtlAlert(
    val id: String,
    val zone: Ztl,
    val distanceM: Double,
    val inside: Boolean,
    val announce: Boolean,
    val verdict: ZtlVerdict,
    /** The area to keep out of a new route; null when the zone is not ahead (inside it) or cannot be avoided. */
    val area: AvoidedRoad?,
)

/** The rider may be asked to tap (#287) only when not [RideMotion.MOVING]: never while riding. */
internal fun ztlTapAllowed(motion: RideMotion): Boolean = motion != RideMotion.MOVING

/**
 * The Ride Display alert for a restricted zone ahead (#287), the family of the pothole and oil
 * warnings: a large distance, the zone, one status line, and "check the signs". It fires only for
 * zones the mapped rules say are active or cannot be read ([ZtlWatch] on the route,
 * [ZtlNearbyWatch] on every zone of the file while off the route or rerouting); a zone open to the
 * bike's class stays silent. The voice says each zone once, unless the rider muted it. [warnM] zero
 * turns the warnings off. "Reroute around" appears only when the bike is [RideMotion.SLOW] or [RideMotion.STOPPED], so
 * nothing needs a tap while riding. The wording never promises that access is allowed or forbidden.
 */
@Composable
internal fun ZtlBanner(
    session: NavigationSession,
    zones: List<ZtlOnRide>,
    allZones: List<Ztl>,
    platform: NavigationPlatform,
    warnM: Int = ZtlWatch.WARN_M.toInt(),
    vehicle: ZtlVehicle = ZtlVehicle.MOTORCYCLE,
) {
    if (warnM <= 0 || (zones.isEmpty() && allZones.isEmpty())) return
    val language = Locale.current.language
    // Zones already named by the voice, on or off the route, also across a new route.
    val announced = remember(allZones) { HashSet<String>() }
    val watch = remember(zones, warnM, vehicle) { ZtlWatch(zones, vehicle, warnM.toDouble()) }
    val nearby = remember(allZones, warnM, vehicle) { ZtlNearbyWatch(allZones, vehicle, warnM.toDouble(), announced) }
    var ahead by remember(watch, nearby) { mutableStateOf<ZtlAlert?>(null) }
    val dismissed = remember(watch, nearby) { mutableStateListOf<String>() }
    val u = session.update
    LaunchedEffect(watch, nearby, u) {
        val now = ZtlTime.now(Clock.System.now().toEpochMilliseconds(), localMinutesOfDay())
        ahead = when {
            u == null -> null
            // Off the planned line (a detour, a wrong turn, a new route being computed): look around the rider.
            u.offRoute || session.rerouting -> withContext(Dispatchers.Default) { nearby.update(u.position, u.bearing, now) }
                ?.let {
                    val area = it.entry?.takeIf { _ -> !it.inside }?.let { p -> ZtlOnRide(it.zone, 0.0, 0.0, p, emptyList(), p).avoided(language) }
                    ZtlAlert(it.zone.id, it.zone, it.distanceM, it.inside, it.announce, it.verdict, area)
                }
            else -> watch.update(u.alongM, now)?.let {
                ZtlAlert(
                    it.zone.zone.id, it.zone.zone, it.distanceM, it.inside, it.announce && announced.add(it.zone.zone.id), it.verdict,
                    it.zone.takeIf { z -> !it.inside && z.avoidable }?.avoided(language),
                )
            }
        }
    }
    val a = ahead ?: return
    val say = stringResource(Res.string.nav_say_ztl)
    LaunchedEffect(a.id, a.announce) {
        if (a.announce && !session.muted) platform.speak(say)
    }
    if (a.id in dismissed) return
    val slow = u != null && ztlTapAllowed(session.rideMotion)
    val area = a.area
    val onReroute = if (slow && area != null && session.navigator.route.canReroute && !session.rerouting) ({ session.rerouteAround(area); dismissed += a.id }) else null
    NavWarningSlot(NavWarning.ZTL) {
        ZtlAlertCard(
            a.zone.name(language), a.zone, vehicle, a.verdict, a.inside, distanceText(a.distanceM / 1000),
            onReroute = onReroute, onDismiss = { dismissed += a.id },
        )
    }
}

/**
 * The alert itself, without any state (also drawn by the screenshots): [distance] large, the
 * zone, "Active now · Motorcycles: not exempt", and the one reminder. [onReroute] null = no buttons.
 */
@Composable
internal fun ZtlAlertCard(
    name: String?,
    zone: Ztl,
    vehicle: ZtlVehicle,
    verdict: ZtlVerdict,
    inside: Boolean,
    distance: String,
    onReroute: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer, shape = MaterialTheme.shapes.large) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(AppIcons.Warning, contentDescription = null, modifier = Modifier.size(36.dp))
                Column {
                    if (inside) {
                        Text(stringResource(Res.string.nav_ztl_inside_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(Res.string.nav_ztl_inside_text), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(distance, fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            if (name != null) stringResource(Res.string.nav_ztl_ahead, name) else stringResource(Res.string.nav_ztl_unnamed_ahead),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(
                                if (verdict == ZtlVerdict.UNKNOWN) Res.string.ztl_card_status_unknown else Res.string.ztl_card_status_active,
                                ztlExemptText(zone, vehicle, verdict),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
        if (!inside) {
            Surface(color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer, shape = MaterialTheme.shapes.medium) {
                Text(
                    zone.ruleChecked?.let { stringResource(Res.string.ztl_rule_checked, it) + ". " }.orEmpty() + stringResource(Res.string.nav_ztl_check),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        if (onReroute != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onReroute, modifier = Modifier.weight(1f).heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.nav_ztl_reroute)) }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.nav_ztl_dismiss)) }
            }
        }
    }
}
