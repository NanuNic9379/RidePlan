package io.github.nanunic9379.rideplan

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.explore_offline_notice
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.stringResource

/**
 * The Explore and planning map without signal (#99). The map is the same one as online: the
 * areas already seen or fetched for a ride (#521) are drawn from the phone, anywhere else it is
 * blank. This only decides when to say so.
 */
object OfflineMapNotice {
    /**
     * Show the notice only when the rider left it on and the phone is known to be offline;
     * an unknown state ([online] null, no platform support) never shows it.
     */
    fun shows(online: Boolean?, enabled: Boolean): Boolean = enabled && online == false
}

/** The one-line explanation shown over the map while the phone has no signal. */
@Composable
fun OfflineMapNoticeChip(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Info, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                stringResource(Res.string.explore_offline_notice),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
