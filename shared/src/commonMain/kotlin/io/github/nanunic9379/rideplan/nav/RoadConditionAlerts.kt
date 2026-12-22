package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_condition
import io.github.nanunic9379.rideplan.resources.nav_condition_detail
import io.github.nanunic9379.rideplan.resources.nav_say_condition
import io.github.nanunic9379.rideplan.route.ConditionOnRide
import io.github.nanunic9379.rideplan.route.ConditionWatch
import io.github.nanunic9379.rideplan.route.RoadCondition
import org.jetbrains.compose.resources.stringResource

/**
 * "Pothole in 300 m" under the turn banner while a reported road condition is ahead on the route
 * (#735): shown from about 300 m, earlier at speed ([ConditionWatch.warnDistanceM]). Visual only
 * unless the rider turned the voice on ([voice]); never changes the route.
 */
@Composable
internal fun RoadConditionBanner(session: NavigationSession, conditions: List<ConditionOnRide>, platform: NavigationPlatform, voice: Boolean) {
    if (conditions.isEmpty()) return
    val watch = remember(conditions) { ConditionWatch(conditions) }
    var ahead by remember(watch) { mutableStateOf<ConditionWatch.Ahead?>(null) }
    val u = session.update
    LaunchedEffect(watch, u) {
        ahead = if (u == null || u.offRoute || session.rerouting) null else watch.update(u.alongM, u.speedMps)
    }
    val a = ahead ?: return
    val say = stringResource(Res.string.nav_say_condition, a.condition.condition.category.reportLabel())
    LaunchedEffect(a.condition, a.announce) {
        if (voice && a.announce && !session.muted) platform.speak(say)
    }
    NavWarningSlot(NavWarning.ROAD_CONDITION) {
        RoadConditionCard(a.condition.condition, a.distanceM, nowMs(), Modifier.padding(top = 6.dp))
    }
}

/** The warning card: category and distance, then severity and when it was reported. */
@Composable
internal fun RoadConditionCard(condition: RoadCondition, distanceM: Double, now: Long, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer, shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(condition.category.reportIcon(), contentDescription = null, modifier = Modifier.size(34.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.nav_condition, condition.category.reportLabel(), Measures.shortDistance(distanceM, LocalUnits.current, decimalComma())),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(Res.string.nav_condition_detail, condition.severity.reportLabel(), reportAgeText(now - condition.createdAt)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
