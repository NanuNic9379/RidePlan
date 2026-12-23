package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.PhotoLinks
import io.github.nanunic9379.rideplan.profile.PhotoSpot
import io.github.nanunic9379.rideplan.profile.PhotoSpotKind
import io.github.nanunic9379.rideplan.profile.SpotTime
import io.github.nanunic9379.rideplan.profile.SpotWindow
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.photo_spot_active_now
import io.github.nanunic9379.rideplan.resources.photo_spot_add_stop
import io.github.nanunic9379.rideplan.resources.photo_spot_contacts_host
import io.github.nanunic9379.rideplan.resources.photo_spot_ended
import io.github.nanunic9379.rideplan.resources.photo_spot_ends_in
import io.github.nanunic9379.rideplan.resources.photo_spot_from_link
import io.github.nanunic9379.rideplan.resources.photo_spot_from_phone
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_photo
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_photographer
import io.github.nanunic9379.rideplan.resources.photo_spot_link_imported
import io.github.nanunic9379.rideplan.resources.photo_spot_link_off
import io.github.nanunic9379.rideplan.resources.photo_spot_not_active
import io.github.nanunic9379.rideplan.resources.photo_spot_open_gallery
import io.github.nanunic9379.rideplan.resources.photo_spot_open_original
import io.github.nanunic9379.rideplan.resources.photo_spot_photo_loading
import io.github.nanunic9379.rideplan.resources.photo_spot_photo_unavailable
import io.github.nanunic9379.rideplan.resources.photo_spot_photo_unavailable_help
import io.github.nanunic9379.rideplan.resources.photo_spot_starts_in
import io.github.nanunic9379.rideplan.resources.photo_spot_take_me_there
import io.github.nanunic9379.rideplan.resources.photo_spot_when
import io.github.nanunic9379.rideplan.resources.photo_spot_where_photos
import io.github.nanunic9379.rideplan.resources.pin_distance_away
import io.github.nanunic9379.rideplan.resources.place_from_route
import io.github.nanunic9379.rideplan.resources.stop_edit_done
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** What a photo place shows where its picture goes (#606). */
sealed interface SpotImage {
    data object Loading : SpotImage
    class Ready(val bitmap: ImageBitmap) : SpotImage
    /** The link is slow, broken, too big or not a picture. */
    data object Unavailable : SpotImage
    /** The rider turned linked photos off: nothing was downloaded. */
    data object LinkOff : SpotImage
    /** A place received from someone else (#3): its link is the sender's, so nothing is fetched on its own. */
    data object Imported : SpotImage
}

/** Pictures of links seen in this session, so a place opened twice does not download again. */
internal object SpotImageCache {
    private const val MAX = 12
    private val bytes = LinkedHashMap<String, ByteArray>()
    fun get(url: String): ByteArray? = bytes[url]
    fun put(url: String, data: ByteArray) {
        bytes.remove(url)
        bytes[url] = data
        while (bytes.size > MAX) bytes.remove(bytes.keys.first())
    }
}

internal fun decodeSpotImage(bytes: ByteArray?): ImageBitmap? = bytes?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }

/** Loads the picture of [spot]: the private file of a gallery picture, or the linked one when allowed. */
@Composable
fun rememberSpotImage(spot: PhotoSpot, photos: PhotoSpotPhotos?, linkedImages: Boolean): SpotImage {
    var state by remember(spot.id, spot.photoUrl, spot.photoOnDevice, linkedImages) { mutableStateOf<SpotImage>(SpotImage.Loading) }
    LaunchedEffect(spot.id, spot.photoUrl, spot.photoOnDevice, linkedImages, photos) {
        val url = spot.photoUrl
        state = when {
            photos == null -> SpotImage.Unavailable
            spot.photoOnDevice -> decodeSpotImage(photos.load(spot.id))?.let { SpotImage.Ready(it) } ?: SpotImage.Unavailable
            url == null -> SpotImage.Unavailable
            // A spot from someone else's event would make this phone contact their chosen server just by opening it.
            spot.sourceAddress != null -> SpotImage.Imported
            !linkedImages -> SpotImage.LinkOff
            !PhotoLinks.isAllowed(url) -> SpotImage.Unavailable
            else -> {
                val data = SpotImageCache.get(url) ?: photos.download(url)?.also { SpotImageCache.put(url, it) }
                decodeSpotImage(data)?.let { SpotImage.Ready(it) } ?: SpotImage.Unavailable
            }
        }
    }
    return state
}

/** The picture, or a calm placeholder that says why there is none. Never blocks the sheet. */
@Composable
fun SpotPhoto(image: SpotImage, fromLinkHost: String?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 120.dp, max = 240.dp).clip(Radius.Card), contentAlignment = Alignment.Center) {
        when (image) {
            is SpotImage.Ready -> {
                Image(image.bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 240.dp))
                Text(
                    if (fromLinkHost != null) stringResource(Res.string.photo_spot_from_link, fromLinkHost) else stringResource(Res.string.photo_spot_from_phone),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).clip(Radius.Control)
                        .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f)).padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            SpotImage.Loading -> Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(stringResource(Res.string.photo_spot_photo_loading), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
            SpotImage.Unavailable, SpotImage.LinkOff, SpotImage.Imported -> Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(Res.string.photo_spot_photo_unavailable), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(when (image) { SpotImage.LinkOff -> Res.string.photo_spot_link_off; SpotImage.Imported -> Res.string.photo_spot_link_imported; else -> Res.string.photo_spot_photo_unavailable_help }),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun KindLabel(kind: PhotoSpotKind) {
    Text(
        stringResource(if (kind == PhotoSpotKind.PHOTOGRAPHER) Res.string.photo_spot_kind_photographer else Res.string.photo_spot_kind_photo),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * The sheet of a tapped photographer spot or photo place (#606, #607). The two kinds look different:
 * a photographer says who, where and when (no picture); a photo place always shows its picture,
 * from the phone or from a link, with the original link under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSpotSheet(
    spot: PhotoSpot,
    away: String?,
    fromRoute: String?,
    photos: PhotoSpotPhotos?,
    linkedImages: Boolean,
    onOpenUrl: ((String) -> Unit)?,
    onAddStop: (() -> Unit)?,
    onTakeMeThere: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val kind = spot.effectiveKind
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (kind == PhotoSpotKind.PHOTO) {
                val image = rememberSpotImage(spot, photos, linkedImages)
                SpotPhoto(image, spot.photoUrl?.takeIf { !spot.photoOnDevice }?.let { PhotoLinks.host(it) })
            }
            KindLabel(kind)
            Text(spot.name, style = MaterialTheme.typography.titleLarge)
            away?.let { Text(stringResource(Res.string.pin_distance_away, it), style = MaterialTheme.typography.bodyLarge) }
            fromRoute?.let { Text(stringResource(Res.string.place_from_route, it), style = MaterialTheme.typography.bodyLarge) }
            if (kind == PhotoSpotKind.PHOTOGRAPHER) PhotographerFacts(spot)
            spot.details.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            if (kind == PhotoSpotKind.PHOTO) {
                val link = spot.photoUrl?.takeIf { !spot.photoOnDevice }
                if (link != null && onOpenUrl != null) {
                    OutlinedButton(onClick = { onOpenUrl(link) }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.photo_spot_open_original)) }
                    PhotoLinks.host(link)?.let { Text(stringResource(Res.string.photo_spot_contacts_host, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            } else {
                val gallery = spot.galleryUrl
                if (gallery != null && onOpenUrl != null) {
                    Text(stringResource(Res.string.photo_spot_where_photos), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = { onOpenUrl(gallery) }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.photo_spot_open_gallery)) }
                }
            }
            if (onAddStop != null) Button(onClick = onAddStop, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.photo_spot_add_stop)) }
            if (onTakeMeThere != null) OutlinedButton(onClick = onTakeMeThere, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.photo_spot_take_me_there)) }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).heightIn(min = Touch.Min)) { Text(stringResource(Res.string.stop_edit_done)) }
        }
    }
}

/** When the photographer is there: the clock times and what that means right now. */
@Composable
private fun PhotographerFacts(spot: PhotoSpot) {
    val now = remember(spot.id) { Clock.System.now().toEpochMilliseconds() }
    val is24h = is24HourClock()
    val state = spot.windowAt(now)
    if (state == SpotWindow.ALWAYS) return
    val from = spot.activeFromMs
    val until = spot.activeUntilMs
    fun at(ms: Long) = SpotTime.clock(ms, localUtcOffsetMinutes(ms), is24h)
    Text(stringResource(Res.string.photo_spot_when), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val times = listOfNotNull(from?.let(::at), until?.let(::at)).joinToString(" – ")
    Text(times, style = MaterialTheme.typography.titleMedium)
    val status = when (state) {
        SpotWindow.ACTIVE -> stringResource(Res.string.photo_spot_active_now) + (until?.let { " · " + stringResource(Res.string.photo_spot_ends_in, SpotTime.span(it - now)) } ?: "")
        SpotWindow.UPCOMING -> stringResource(Res.string.photo_spot_starts_in, SpotTime.span((from ?: now) - now))
        SpotWindow.ENDED -> stringResource(Res.string.photo_spot_ended)
        SpotWindow.ALWAYS -> stringResource(Res.string.photo_spot_not_active)
    }
    Text(status, style = MaterialTheme.typography.bodyLarge, color = if (state == SpotWindow.ACTIVE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
}
