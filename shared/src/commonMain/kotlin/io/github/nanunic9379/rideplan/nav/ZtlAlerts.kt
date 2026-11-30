package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import io.github.nanunic9379.rideplan.resources.nav_ztl
import io.github.nanunic9379.rideplan.resources.nav_ztl_inside
import io.github.nanunic9379.rideplan.ride.ZtlColor
import io.github.nanunic9379.rideplan.ride.lineJson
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

/**
 * "Possible ZTL in 300 m: check the signs" under the turn banner while a zone the map data says
 * is restricted (or whose rules cannot be read) is within 500 m ahead; the voice says it once,
 * unless the rider muted it. The wording never promises that access is allowed or forbidden.
 */
@Composable
internal fun ZtlBanner(session: NavigationSession, zones: List<ZtlOnRide>, platform: NavigationPlatform) {
    if (zones.isEmpty()) return
    val watch = remember(zones) { ZtlWatch(zones, ZtlVehicle.MOTORCYCLE) }
    var ahead by remember(watch) { mutableStateOf<ZtlWatch.Ahead?>(null) }
    val u = session.update
    LaunchedEffect(watch, u) {
        ahead = if (u == null || u.offRoute || session.rerouting) {
            null
        } else {
            watch.update(u.alongM, ZtlTime.now(Clock.System.now().toEpochMilliseconds(), localMinutesOfDay()))
        }
    }
    val a = ahead ?: return
    val say = stringResource(Res.string.nav_say_ztl)
    LaunchedEffect(a.zone, a.announce) {
        if (a.announce && !session.muted) platform.speak(say)
    }
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(top = 6.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                if (a.inside) stringResource(Res.string.nav_ztl_inside) else stringResource(Res.string.nav_ztl, distanceText(a.distanceM / 1000)),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}
