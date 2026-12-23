package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.cockpit.MaintenanceInfo
import io.github.nanunic9379.rideplan.personal.kmText
import io.github.nanunic9379.rideplan.personal.maintenanceTaskName
import io.github.nanunic9379.rideplan.profile.ReminderLevel
import io.github.nanunic9379.rideplan.profile.ServiceLimit
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.mnt_days_ago
import io.github.nanunic9379.rideplan.resources.mnt_days_left
import io.github.nanunic9379.rideplan.resources.mnt_in_km
import io.github.nanunic9379.rideplan.resources.mnt_km_ago
import io.github.nanunic9379.rideplan.resources.ride_maint_line
import io.github.nanunic9379.rideplan.resources.ride_maint_overdue
import io.github.nanunic9379.rideplan.resources.ride_maint_today
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.personal.LocalUnits
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Whether the Ride Display says anything about maintenance: only for an item that is overdue or
 * coming up, only while the rider has the switch on. Always null for a plain "on track" item.
 */
fun MaintenanceInfo.forRideDisplay(enabled: Boolean): MaintenanceInfo? =
    takeIf { enabled && limit != null && level != ReminderLevel.OK }

/**
 * The one maintenance line of the Ride Display (before a ride and at arrival), never a tile while
 * riding and never spoken. Overdue says "Overdue" in words and uses a warning icon: colour is never alone.
 */
@Composable
fun RideMaintenanceLine(info: MaintenanceInfo, modifier: Modifier = Modifier) {
    val limit = info.limit ?: return
    val units = LocalUnits.current
    val task = maintenanceTaskName(info.task)
    val overdue = info.level == ReminderLevel.DUE
    val text = when {
        overdue && limit.overdue -> stringResource(
            Res.string.ride_maint_overdue,
            task,
            when (limit) {
                is ServiceLimit.Days -> pluralStringResource(Res.plurals.mnt_days_ago, -limit.left, -limit.left)
                is ServiceLimit.Km -> stringResource(Res.string.mnt_km_ago, kmText(-limit.left, units))
            },
        )
        limit is ServiceLimit.Days && limit.left <= 0 -> stringResource(Res.string.ride_maint_today, task)
        else -> stringResource(
            Res.string.ride_maint_line,
            task,
            when (limit) {
                is ServiceLimit.Days -> pluralStringResource(Res.plurals.mnt_days_left, limit.left, limit.left)
                is ServiceLimit.Km -> stringResource(Res.string.mnt_in_km, kmText(limit.left, units))
            },
        )
    }
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = if (overdue) scheme.errorContainer else scheme.secondaryContainer,
        contentColor = if (overdue) scheme.onErrorContainer else scheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (overdue) AppIcons.Warning else AppIcons.Wrench, contentDescription = null)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
