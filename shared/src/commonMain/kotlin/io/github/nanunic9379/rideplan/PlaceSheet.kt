package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.resources.open_link_label
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.place.PlaceCache
import io.github.nanunic9379.rideplan.place.PlaceFetch
import io.github.nanunic9379.rideplan.place.PlaceInfo
import io.github.nanunic9379.rideplan.place.PlacePhoto
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.photo_spots_open_link
import io.github.nanunic9379.rideplan.resources.pin_distance_away
import io.github.nanunic9379.rideplan.resources.pin_take_me_there
import io.github.nanunic9379.rideplan.resources.place_add_stop
import io.github.nanunic9379.rideplan.resources.place_direction
import io.github.nanunic9379.rideplan.resources.place_elevation
import io.github.nanunic9379.rideplan.resources.place_from_route
import io.github.nanunic9379.rideplan.resources.place_hours
import io.github.nanunic9379.rideplan.resources.place_loading
import io.github.nanunic9379.rideplan.resources.place_no_more
import io.github.nanunic9379.rideplan.resources.place_unreachable
import io.github.nanunic9379.rideplan.resources.place_online_off
import io.github.nanunic9379.rideplan.resources.place_osm_credit
import io.github.nanunic9379.rideplan.resources.place_photo_credit
import io.github.nanunic9379.rideplan.resources.place_photo_open
import io.github.nanunic9379.rideplan.resources.place_website
import io.github.nanunic9379.rideplan.resources.place_wikipedia
import io.github.nanunic9379.rideplan.resources.stop_edit_done
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

private const val LOOKUP_TIMEOUT_MS = 35_000L

/**
 * The sheet of a tapped viewpoint (#589): what the tile says (name, distance), then what OpenStreetMap
 * knows (description, elevation, direction, hours, links) and, when the element names a Wikimedia
 * Commons file or a Wikidata image, a preview with its author and licence. Everything online is
 * asked only now, never for every pin; with [onlineOn] off (the switch is in Settings), or no [fetch], the sheet shows only
 * what the map holds. A second opening comes from [PlaceCache].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaceSheet(
    pin: MapPin,
    kindName: String,
    away: String?,
    fromRoute: String?,
    fetch: PlaceFetch?,
    onlineOn: Boolean,
    onAddStop: (() -> Unit)?,
    onTakeMeThere: (() -> Unit)?,
    onDismiss: () -> Unit,
    /** The rider's own notes on a saved photo spot, shown before what OpenStreetMap adds. */
    note: String? = null,
    /** The photo link of a saved photo spot, when it has one. */
    onOpenLink: (() -> Unit)? = null,
) {
    var info by remember(pin) { mutableStateOf<PlaceInfo?>(null) }
    var photo by remember(pin) { mutableStateOf<PlacePhoto?>(null) }
    var image by remember(pin) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var loading by remember(pin) { mutableStateOf(false) }
    // The "not available" line waits for the lookup to end: not before it starts, not while it runs.
    var finished by remember(pin) { mutableStateOf(false) }
    var unreachable by remember(pin) { mutableStateOf(false) }
    val asks = fetch != null && onlineOn
    LaunchedEffect(pin, asks) {
        info = null
        photo = null
        image = null
        finished = false
        unreachable = false
        if (!asks || fetch == null) return@LaunchedEffect
        loading = true
        // The pin's own info is on screen already; the online part arrives piece by piece, and
        // gives up after a while: no spinner forever (Overpass is often slow).
        try {
            val done = kotlinx.coroutines.withTimeoutOrNull(LOOKUP_TIMEOUT_MS) {
                val outcome = PlaceCache.load(pin.point, fetch)
                val got = (outcome as? PlaceCache.Outcome.Found)?.info
                unreachable = outcome is PlaceCache.Outcome.Unreachable
                info = got
                loading = false
                if (got != null) {
                    // The photo only after the text is there: the sheet is useful before the image arrives.
                    val p = PlaceCache.photo(got, fetch)
                    photo = p
                    if (p != null) image = PlaceCache.image(p, fetch)?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
                }
            }
            if (done == null) unreachable = true
        } finally {
            loading = false
            finished = true
        }
    }
    val uri = LocalUriHandler.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val shot = image
            val credit = photo
            if (shot != null && credit != null) {
                Image(
                    bitmap = shot,
                    contentDescription = stringResource(Res.string.place_photo_open),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(16.dp))
                        .clickable { runCatching { uri.openUri(credit.pageUrl) } },
                )
                val by = listOfNotNull(credit.author, credit.license).joinToString(" · ")
                if (by.isNotEmpty()) Text(stringResource(Res.string.place_photo_credit, by), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.heightIn(min = Touch.Min).wrapContentHeight(Alignment.CenterVertically).clickable(role = Role.Button, onClickLabel = stringResource(Res.string.open_link_label)) { runCatching { uri.openUri(credit.pageUrl) } })
            }
            val title = pin.title ?: info?.name
            Text(title ?: kindName, style = MaterialTheme.typography.titleLarge)
            if (title != null) Text(kindName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (away != null) Text(stringResource(Res.string.pin_distance_away, away), style = MaterialTheme.typography.bodyLarge)
            if (fromRoute != null) Text(stringResource(Res.string.place_from_route, fromRoute), style = MaterialTheme.typography.bodyLarge)
            note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            if (onOpenLink != null) {
                TextButton(onClick = onOpenLink, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.photo_spots_open_link)) }
            }
            info?.let { i ->
                i.description?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                i.elevationM?.let { Text(stringResource(Res.string.place_elevation, it.toInt().toString()), style = MaterialTheme.typography.bodyLarge) }
                i.direction?.let { d ->
                    val shown = if (d.all { c -> c.isDigit() || c == '.' }) "$d°" else d
                    Text(stringResource(Res.string.place_direction, shown), style = MaterialTheme.typography.bodyLarge)
                }
                i.openingHours?.let { Text(stringResource(Res.string.place_hours, it), style = MaterialTheme.typography.bodyLarge) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    i.website?.let { url -> TextButton(onClick = { runCatching { uri.openUri(url) } }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.place_website)) } }
                    i.wikipediaUrl?.let { url -> TextButton(onClick = { runCatching { uri.openUri(url) } }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.place_wikipedia)) } }
                }
            }
            if (loading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Text(stringResource(Res.string.place_loading), style = MaterialTheme.typography.bodyMedium)
                }
            } else if (asks && finished && (info?.isEmpty ?: true)) {
                Text(stringResource(if (unreachable) Res.string.place_unreachable else Res.string.place_no_more), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onAddStop != null) {
                Button(onClick = onAddStop, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.place_add_stop)) }
            }
            if (onTakeMeThere != null) {
                OutlinedButton(onClick = onTakeMeThere, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) {
                    Text(stringResource(Res.string.pin_take_me_there))
                }
            }
            if (fetch != null && !onlineOn) {
                Text(stringResource(Res.string.place_online_off), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                stringResource(Res.string.place_osm_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.heightIn(min = Touch.Min).wrapContentHeight(Alignment.CenterVertically)
                    .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.open_link_label)) { runCatching { uri.openUri("https://www.openstreetmap.org/copyright") } },
            )
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).heightIn(min = Touch.Min)) { Text(stringResource(Res.string.stop_edit_done)) }
        }
    }
}
