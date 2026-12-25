package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.ride_to_you_chip_more
import io.github.nanunic9379.rideplan.resources.ride_to_you_chip_one
import io.github.nanunic9379.rideplan.resources.ride_to_you_eta
import io.github.nanunic9379.rideplan.resources.ride_to_you_hide
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Brand
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import kotlin.time.Clock

/**
 * The riders coming to this phone's rider (#967), kept up to date while [enabled]: [snapshot] feeds the chip, and the
 * notices go to [actions] (removed again when this leaves the screen). [members]: every group member heard now.
 */
@Stable
class RidingToYouState internal constructor(private val tracker: RidingToYouTracker) {
    var snapshot by mutableStateOf(RidingSnapshot.NONE)
        internal set

    /** Where the riders are, by key: for the line to the rider and the camera. */
    var points by mutableStateOf<Map<String, LatLon>>(emptyMap())
        internal set

    fun hideChip() {
        tracker.hideChip()
        snapshot = snapshot.copy(chip = null)
    }
}

@Composable
fun rememberRidingToYou(members: List<GroupMember>, enabled: Boolean, actions: RidingNoticeActions?): RidingToYouState {
    val tracker = remember { RidingToYouTracker() }
    val state = remember { RidingToYouState(tracker) }
    val current = rememberUpdatedState(members)
    LaunchedEffect(enabled) {
        if (!enabled) { state.snapshot = RidingSnapshot.NONE; state.points = emptyMap(); actions?.post(emptyList()); return@LaunchedEffect }
        while (true) {
            val coming = current.value.filter { it.view.ridingToMe != null }
            val riders = coming.map {
                val r = it.view.ridingToMe!!
                RidingRider(it.view.id, it.view.nickname, r.etaSeconds, r.distanceM, it.view.stale)
            }
            RidingToYouBus.muted.value.forEach(tracker::mute)
            val snap = tracker.update(riders, Clock.System.now().toEpochMilliseconds())
            // A mute is forgotten with its rider, so a later ride to you from the same rider is announced again.
            val live = riders.filter { !it.stale }.mapTo(HashSet()) { it.key }
            RidingToYouBus.muted.value = RidingToYouBus.muted.value.filterTo(HashSet()) { it in live }
            state.points = coming.associate { it.view.id to it.view.point }
            if (snap != state.snapshot) state.snapshot = snap
            actions?.post(snap.notices)
            delay(TICK_MS)
        }
    }
    DisposableEffect(actions) { onDispose { actions?.post(emptyList()) } }
    return state
}

private const val TICK_MS = 2_000L

/** "<name> is riding to you" with the time in orange; tap shows both riders, × hides it for this ride. */
@Composable
fun RidingToYouChip(chip: RidingChip, onTap: () -> Unit, onHide: () -> Unit, modifier: Modifier = Modifier) {
    val text = if (chip.others > 0) stringResource(Res.string.ride_to_you_chip_more, chip.name, chip.others)
    else stringResource(Res.string.ride_to_you_chip_one, chip.name)
    val eta = RidingToYou.etaMinutes(chip.etaSeconds)?.let { stringResource(Res.string.ride_to_you_eta, it) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        shadowElevation = 3.dp,
        modifier = modifier,
    ) {
        Row(Modifier.heightIn(min = 48.dp).clickable(onClick = onTap).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RiderBadge(chip.name, null, 32.dp)
            Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (eta != null) Text(eta, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Brand.Orange)
            IconButton(onClick = onHide, Modifier.size(48.dp)) {
                Icon(AppIcons.Close, contentDescription = stringResource(Res.string.ride_to_you_hide))
            }
        }
    }
}

/** The dotted line from [rider] to [me] while the map shows both. */
@Composable
fun RidingToYouLine(rider: LatLon, me: LatLon) {
    val json = """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[[${rider.lon},${rider.lat}],[${me.lon},${me.lat}]]}}"""
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    LineLayer(
        id = "riding-to-you-line",
        source = source,
        color = const(Brand.Orange),
        width = const(3.dp),
        dasharray = const(listOf<Number>(1, 2)),
    )
}
