package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.stopTags
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.personal.stopRole
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_cold_ice_title
import io.github.nanunic9379.rideplan.resources.nav_cold_line
import io.github.nanunic9379.rideplan.resources.nav_cold_say
import io.github.nanunic9379.rideplan.resources.nav_cold_title
import io.github.nanunic9379.rideplan.ride.ColdAhead
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RoutePointWeather
import io.github.nanunic9379.rideplan.ride.StopWeather
import io.github.nanunic9379.rideplan.ride.WeatherModel
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock

/**
 * What the sunset and cold hints of navigation need (#231). [cold]: the cold warnings are on;
 * [banner]: show the hints on the screen; [voice]: say each once per ride; [forecast]: the stops of
 * the forecast kept with the saved ride (empty when there is none).
 */
data class NavWarningHints(
    val cold: Boolean = true,
    val banner: Boolean = true,
    val voice: Boolean = true,
    val coldC: Int = 5,
    val darkLeadMinutes: Int = 0,
    val forecast: List<StopWeather> = emptyList(),
    /** The weather along the route kept with the forecast (empty for forecasts kept before it). */
    val route: List<RoutePointWeather> = emptyList(),
)

/**
 * "Ice risk ahead: 0 °C on the Passo della Futa, in 12 km" under the turn banner (#231): shown
 * while the rider is within [ColdAhead.AHEAD_KM] of the coldest stop of the saved forecast, said
 * once per ride unless the voice is muted. [enabled] off hides the banner and keeps the voice quiet.
 * No forecast, or no signal and none kept, simply shows nothing: the ride is never blocked.
 */
@Composable
internal fun ColdBanner(
    session: NavigationSession,
    ride: Ride,
    forecast: List<StopWeather>,
    coldC: Double,
    enabled: Boolean,
    route: List<RoutePointWeather> = emptyList(),
) {
    if (!enabled || (forecast.isEmpty() && route.isEmpty())) return
    val along = session.update?.alongM ?: return
    val marks = session.navigator.route.stops
    val model = remember(route) { WeatherModel(route).takeUnless { it.isEmpty } }
    val time = session.navigator.route.time
    val hint = if (model != null && time != null) {
        // Along the route at the time the rider gets there; the forecast hour moves with a late rider.
        val now = Clock.System.now().toEpochMilliseconds()
        ColdAhead.pickRoute(
            model, along,
            etaAt = { a -> now + (time.etaSeconds(along, a) * 1000).toLong() },
            stopAt = { a -> marks.minByOrNull { abs(it.along - a) }?.index },
            coldC = coldC,
        )
    } else {
        ColdAhead.pick(forecast, along / 1000.0, { i -> marks.firstOrNull { it.index == i }?.along?.div(1000.0) }, coldC)
    } ?: return
    val title = stringResource(if (hint.ice) Res.string.nav_cold_ice_title else Res.string.nav_cold_title)
    val line = coldLine(ride, hint)
    val say = stringResource(Res.string.nav_cold_say, title, line)
    // Spoken only while this card is the one on screen; once per ride: the key lives in the session,
    // so adding a fuel stop does not say it again.
    NavWarningSlot(NavWarning.COLD, id = "cold:${hint.stop}", voice = { session.voice.say(say, VoiceKind.COLD, key = "cold") }) { ColdHintCard(title, line, Modifier.padding(top = 6.dp)) }
}

@Composable
private fun coldLine(ride: Ride, hint: ColdAhead.Hint): String {
    val name = ride.stops.getOrNull(hint.stop)?.name?.substringBefore(',')?.takeIf { it.isNotBlank() } ?: stopRole(hint.stop, stopTags(ride.stops))
    return stringResource(Res.string.nav_cold_line, temperatureShort(hint.tempC), name, distanceText(hint.km))
}

/** "0 °C", or "32 °F" for riders in miles. */
@Composable
private fun temperatureShort(c: Double): String =
    if (LocalUnits.current == Units.MILES) "${(c * 9 / 5 + 32).roundToInt()}\u00A0°F" else "${c.roundToInt()}\u00A0°C"

/** The card of the cold hint: a cold-coloured border, a snowflake, a short title and the where. */
@Composable
internal fun ColdHintCard(title: String, line: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.tertiaryContainer,
        contentColor = scheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(2.dp, scheme.tertiary),
        modifier = modifier,
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Snowflake, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.size(32.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(line, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
