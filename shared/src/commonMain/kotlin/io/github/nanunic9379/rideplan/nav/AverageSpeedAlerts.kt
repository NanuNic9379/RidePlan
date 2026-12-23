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
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_average_speed
import io.github.nanunic9379.rideplan.resources.nav_average_speed_end
import io.github.nanunic9379.rideplan.resources.nav_say_average_speed
import io.github.nanunic9379.rideplan.resources.nav_say_average_speed_end
import io.github.nanunic9379.rideplan.resources.nav_say_average_speed_limit
import io.github.nanunic9379.rideplan.ride.lineJson
import io.github.nanunic9379.rideplan.route.AverageSpeedOnRide
import io.github.nanunic9379.rideplan.route.AverageSpeedWatch
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource

/** The average-speed (Tutor) sections on the navigated line (#155), drawn over the route in the warning colour. */
@Composable
internal fun AverageSpeedLayer(sections: List<AverageSpeedOnRide>) {
    val json = remember(sections) {
        sections.mapNotNull { s -> s.stretch.takeIf { it.size >= 2 }?.let(::lineJson) }
            .joinToString(",", """{"type":"FeatureCollection","features":[""", "]}")
    }
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    LineLayer(id = "nav-average-speed", source = source, color = const(MaterialTheme.colorScheme.error), width = const(5.dp))
}

/**
 * "Average-speed section in 300 m" (with the limit when it is mapped) under the turn banner, then
 * "Average-speed section ends in 2.1 km" while inside it; the voice says the start and the end once
 * each, unless the rider muted it. [enabled] false (the setting) shows and says nothing.
 */
@Composable
internal fun AverageSpeedBanner(session: NavigationSession, sections: List<AverageSpeedOnRide>, enabled: Boolean = true) {
    if (!enabled || sections.isEmpty()) return
    val watch = remember(sections) { AverageSpeedWatch(sections) }
    var ahead by remember(watch) { mutableStateOf<AverageSpeedWatch.Ahead?>(null) }
    val u = session.update
    LaunchedEffect(watch, u) {
        ahead = if (u == null || u.offRoute || session.rerouting) null else watch.update(u.alongM)
    }
    val a = ahead ?: return
    val limit = a.section.limit
    val say = when {
        a.inside -> stringResource(Res.string.nav_say_average_speed_end)
        limit != null -> stringResource(Res.string.nav_say_average_speed_limit, limit)
        else -> stringResource(Res.string.nav_say_average_speed)
    }
    LaunchedEffect(a.section, a.inside, a.announce) {
        if (a.announce) session.voice.say(say, VoiceKind.AVERAGE_SPEED, validUntilAlongM = a.section.toKm * 1000)
    }
    val scheme = MaterialTheme.colorScheme
    NavWarningSlot(NavWarning.AVERAGE_SPEED) {
        Surface(color = scheme.errorContainer, contentColor = scheme.onErrorContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(top = 6.dp)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
                val distance = distanceText(a.distanceM / 1000)
                Text(
                    stringResource(if (a.inside) Res.string.nav_average_speed_end else Res.string.nav_average_speed, distance),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (limit != null) Text("$limit", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
