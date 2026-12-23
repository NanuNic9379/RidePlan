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
import io.github.nanunic9379.rideplan.personal.is24HourClock
import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_sunset
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.SunsetWatch
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * "At this pace you arrive after sunset (18:42)" under the turn banner (#231): while the sun is
 * still up but the arrival at [finish] (riding time left plus the pauses still to take) falls
 * after sunset there. The voice says it once per ride, unless the rider muted it. [enabled] off
 * hides the banner and keeps the voice quiet.
 */
@Composable
internal fun SunsetBanner(session: NavigationSession, finish: LatLon?, platform: NavigationPlatform, enabled: Boolean, leadMinutes: Int = 0, voice: Boolean = true) {
    if (!enabled || finish == null) return
    // On a multi-day ride the day ends at the next overnight stop, not at the end of the trip.
    val tonight = session.navigator.dayEnd(session.update?.alongM ?: 0.0)?.stop
    val destination = tonight?.stop?.point ?: finish
    var sunset by remember(destination) { mutableStateOf<Long?>(null) }
    // The voice speaks once, whatever the ETA does around the sunset afterwards.
    var announced by remember(destination) { mutableStateOf(false) }
    val u = session.update
    LaunchedEffect(u) {
        val dayEnd = u?.let { session.navigator.dayEnd(it.alongM) }
        val seconds = dayEnd?.seconds ?: u?.remainingSeconds
        val pauses = dayEnd?.pauseMinutes ?: NavEta.pauseMinutes(session.navigator.upcomingStops)
        sunset = if (u == null || seconds == null) null else {
            val now = Clock.System.now().toEpochMilliseconds()
            val eta = now + ((seconds + pauses * 60.0) * 1000).toLong()
            SunsetWatch.forNavigation(now, eta, u.position, destination, shown = sunset != null, leadMinutes = leadMinutes)
        }
    }
    val at = sunset ?: return
    val offset = localUtcOffsetMinutes(at)
    val text = stringResource(Res.string.nav_sunset, StopPlan.timeText(SunsetWatch.clockMinutes(at, offset), is24HourClock()))
    LaunchedEffect(Unit) {
        if (!announced) {
            announced = true
            if (voice && !session.muted) platform.speak(text)
        }
    }
    val scheme = MaterialTheme.colorScheme
    NavWarningSlot(NavWarning.SUNSET) {
        Surface(color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(top = 6.dp)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Moon, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(text, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
