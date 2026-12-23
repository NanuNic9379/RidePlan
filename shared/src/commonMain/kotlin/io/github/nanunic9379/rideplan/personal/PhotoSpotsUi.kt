package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.profile.savePhotoSpotAndShow
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import io.github.nanunic9379.rideplan.profile.PhotoLinks
import io.github.nanunic9379.rideplan.profile.PhotoSpotKind
import io.github.nanunic9379.rideplan.profile.SpotTime
import kotlin.time.Clock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.PhotoSpot
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.photo_spots_title
import io.github.nanunic9379.rideplan.resources.photographer_spots_title
import io.github.nanunic9379.rideplan.resources.photographer_spots_layer_help
import io.github.nanunic9379.rideplan.resources.photo_spots_layer_help
import io.github.nanunic9379.rideplan.resources.photo_spot_linked_images
import io.github.nanunic9379.rideplan.resources.photo_spot_linked_images_help
import io.github.nanunic9379.rideplan.resources.photo_spots_share_window
import io.github.nanunic9379.rideplan.resources.photographer_gallery_short
import io.github.nanunic9379.rideplan.resources.photographer_name
import io.github.nanunic9379.rideplan.resources.photographer_where
import io.github.nanunic9379.rideplan.resources.photo_spot_when
import io.github.nanunic9379.rideplan.resources.photographer_starts
import io.github.nanunic9379.rideplan.resources.photo_spot_start_now
import io.github.nanunic9379.rideplan.resources.photo_spot_in_hours
import io.github.nanunic9379.rideplan.resources.photographer_duration
import io.github.nanunic9379.rideplan.resources.photo_spot_hours
import io.github.nanunic9379.rideplan.resources.photographer_no_window
import io.github.nanunic9379.rideplan.resources.photographer_gallery
import io.github.nanunic9379.rideplan.resources.photo_spot_place_name
import io.github.nanunic9379.rideplan.resources.photo_spot_photo_label
import io.github.nanunic9379.rideplan.resources.photo_spot_source_phone
import io.github.nanunic9379.rideplan.resources.photo_spot_source_link
import io.github.nanunic9379.rideplan.resources.photo_spot_replace
import io.github.nanunic9379.rideplan.resources.photo_spot_pick
import io.github.nanunic9379.rideplan.resources.photo_spot_link_label
import io.github.nanunic9379.rideplan.resources.photo_spot_link_preview_note
import io.github.nanunic9379.rideplan.resources.photo_spot_checking
import io.github.nanunic9379.rideplan.resources.photo_spot_check_link
import io.github.nanunic9379.rideplan.resources.photo_spot_preview_failed
import io.github.nanunic9379.rideplan.resources.photo_spot_photo_required
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_title
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_help
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_photographer_title
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_photographer_help
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_photo_title
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_photo_help
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_photographer
import io.github.nanunic9379.rideplan.resources.photo_spot_kind_photo
import io.github.nanunic9379.rideplan.resources.photo_spots_help
import io.github.nanunic9379.rideplan.resources.photo_spots_add
import io.github.nanunic9379.rideplan.resources.photo_spots_empty
import io.github.nanunic9379.rideplan.resources.photo_spots_edit
import io.github.nanunic9379.rideplan.resources.photo_spots_open_link
import io.github.nanunic9379.rideplan.resources.photo_spots_publish
import io.github.nanunic9379.rideplan.resources.photo_spots_publish_again
import io.github.nanunic9379.rideplan.resources.photo_spots_publish_help
import io.github.nanunic9379.rideplan.resources.photo_spots_share_address
import io.github.nanunic9379.rideplan.resources.photo_spots_published
import io.github.nanunic9379.rideplan.resources.photo_spots_publish_failed
import io.github.nanunic9379.rideplan.resources.photo_spots_delete
import io.github.nanunic9379.rideplan.resources.photo_spots_delete_confirm
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.photo_spots_public_warning
import io.github.nanunic9379.rideplan.resources.photo_spots_public_location
import io.github.nanunic9379.rideplan.resources.photo_spots_name
import io.github.nanunic9379.rideplan.resources.photo_spots_details
import io.github.nanunic9379.rideplan.resources.photo_spots_url
import io.github.nanunic9379.rideplan.resources.photo_spots_publishing
import io.github.nanunic9379.rideplan.resources.photo_spots_follow_title
import io.github.nanunic9379.rideplan.resources.photo_spots_address
import io.github.nanunic9379.rideplan.resources.photo_spots_import
import io.github.nanunic9379.rideplan.resources.photo_spots_imported
import io.github.nanunic9379.rideplan.resources.nostr_no_answer
import io.github.nanunic9379.rideplan.resources.nostr_not_found
import io.github.nanunic9379.rideplan.resources.nostr_bad_address
import io.github.nanunic9379.rideplan.resources.photo_spots_nostr_disabled
import io.github.nanunic9379.rideplan.resources.photo_spots_editor_title
import io.github.nanunic9379.rideplan.resources.photo_spots_url_help
import io.github.nanunic9379.rideplan.resources.stop_edit_done
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.social.NostrService
import io.github.nanunic9379.rideplan.social.PublishOutcome
import io.github.nanunic9379.rideplan.social.FollowPhotoSpotOutcome
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.launch

@Composable
fun PhotoSpotsPage(store: ProfileStore, rides: RideScreenState, openUrl: ((String) -> Unit)?, nostr: NostrService?, shareText: ((String) -> Unit)?, photos: PhotoSpotPhotos? = null) {
    var editing by remember { mutableStateOf<PhotoSpot?>(null) }
    var confirmDelete by remember { mutableStateOf<PhotoSpot?>(null) }
    var publishingSpot by remember { mutableStateOf<PhotoSpot?>(null) }
    var publishing by remember { mutableStateOf(false) }
    var publishOutcome by remember { mutableStateOf<PublishOutcome?>(null) }
    val scope = rememberCoroutineScope()
    SubPage(stringResource(Res.string.photo_spots_title), onBack = { rides.back() }) {
        if (store.data.photoSpots.isEmpty()) {
            Text(stringResource(Res.string.photo_spots_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        store.data.photoSpots.forEach { spot ->
            RowGroup {
                val photographer = spot.effectiveKind == PhotoSpotKind.PHOTOGRAPHER
                SwitchRow(if (photographer) AppIcons.PhotographerMarker else AppIcons.PhotoSpotMarker, spot.name, spot.details.ifBlank { (spot.photoUrl ?: spot.galleryUrl).orEmpty() }, spot.enabled, preserveIconColors = true) { enabled ->
                    store.update { it.savePhotoSpotAndShow(spot.copy(enabled = enabled)) }
                }
                GroupDivider()
                NavRow(null, stringResource(Res.string.photo_spots_edit), "${spot.lat}, ${spot.lon}", onClick = { editing = spot })
                (spot.photoUrl ?: spot.galleryUrl)?.let { link ->
                    GroupDivider()
                    NavRow(AppIcons.Info, stringResource(Res.string.photo_spots_open_link), link, onClick = { openUrl?.invoke(link) })
                }
                if (spot.sourceAddress == null && nostr != null && nostr.data.enabled) {
                    GroupDivider()
                    val published = nostr.data.publishedPhotoSpotFor(spot.id)
                    NavRow(AppIcons.Share, stringResource(if (published == null) Res.string.photo_spots_publish else Res.string.photo_spots_publish_again),
                        stringResource(Res.string.photo_spots_publish_help), onClick = { publishingSpot = spot })
                    if (published != null && shareText != null) {
                        GroupDivider()
                        val naddr = remember(published) { io.github.nanunic9379.rideplan.social.Nip19.naddr(published.address.copy(relays = published.relays.take(2))) }
                        NavRow(AppIcons.Share, stringResource(Res.string.photo_spots_share_address), naddr, onClick = { shareText("nostr:$naddr") })
                    }
                } else if (spot.sourceAddress != null && shareText != null) {
                    GroupDivider()
                    NavRow(AppIcons.Share, stringResource(Res.string.photo_spots_share_address), onClick = { shareText("nostr:${spot.sourceAddress}") })
                }
                GroupDivider()
                NavRow(AppIcons.Delete, stringResource(Res.string.photo_spots_delete), onClick = { confirmDelete = spot })
            }
        }
        // The two layers and the linked photos have their switch right here (#606, #607).
        RowGroup {
            SwitchRow(AppIcons.PhotographerMarker, stringResource(Res.string.photographer_spots_title), stringResource(Res.string.photographer_spots_layer_help), store.data.settings.photographerSpots, preserveIconColors = true) { v ->
                store.editSettings { copy(photographerSpots = v) }
            }
            GroupDivider()
            SwitchRow(AppIcons.PhotoSpotMarker, stringResource(Res.string.photo_spots_title), stringResource(Res.string.photo_spots_layer_help), store.data.settings.photoSpots, preserveIconColors = true) { v ->
                store.editSettings { copy(photoSpots = v) }
            }
            GroupDivider()
            SwitchRow(null, stringResource(Res.string.photo_spot_linked_images), stringResource(Res.string.photo_spot_linked_images_help), store.data.settings.photoSpotLinkedImages) { v ->
                store.editSettings { copy(photoSpotLinkedImages = v) }
            }
        }
        Button(
            onClick = { rides.stack = emptyList(); rides.page = io.github.nanunic9379.rideplan.ride.Page.MAP; rides.choosingPhotoSpot = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
            shape = Radius.Control,
        ) { Text(stringResource(Res.string.photo_spots_add)) }
        Text(stringResource(Res.string.photo_spots_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        publishOutcome?.let { result ->
            Text(
                stringResource(if (result is PublishOutcome.Done) Res.string.photo_spots_published else Res.string.photo_spots_publish_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (nostr != null && nostr.data.enabled) FollowPhotoSpotBox(nostr)
    }
    editing?.let { spot -> PhotoSpotEditorDialog(
        spot = spot,
        photos = photos,
        onDismiss = { editing = null },
        onSave = { saved ->
            store.update { it.savePhotoSpotAndShow(saved) }
            editing = null
        },
    ) }
    confirmDelete?.let { spot ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(Res.string.photo_spots_delete)) },
            text = { Text(stringResource(Res.string.photo_spots_delete_confirm, spot.name)) },
            confirmButton = { Button(onClick = { photos?.delete?.invoke(spot.id); store.update { it.deletePhotoSpot(spot.id) }; confirmDelete = null }, shape = Radius.Control) { Text(stringResource(Res.string.photo_spots_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(Res.string.route_cancel)) } },
        )
    }
    publishingSpot?.let { spot ->
        PhotoSpotPublishDialog(
            spot = spot,
            busy = publishing,
            onDismiss = { if (!publishing) publishingSpot = null },
            onPublish = { selected ->
                store.update { it.savePhotoSpot(selected) }
                publishing = true
                scope.launch {
                    val result = nostr?.publishPhotoSpot(selected)
                    publishOutcome = result
                    if (result is PublishOutcome.Done && shareText != null) shareText("nostr:${result.naddr}")
                    publishing = false
                    publishingSpot = null
                }
            },
        )
    }
}

@Composable
private fun PhotoSpotPublishDialog(spot: PhotoSpot, busy: Boolean, onDismiss: () -> Unit, onPublish: (PhotoSpot) -> Unit) {
    var name by remember(spot.id) { mutableStateOf(spot.shareName) }
    var details by remember(spot.id) { mutableStateOf(spot.shareDetails) }
    var link by remember(spot.id) { mutableStateOf(spot.sharePhotoUrl) }
    var window by remember(spot.id) { mutableStateOf(spot.shareWindow) }
    var gallery by remember(spot.id) { mutableStateOf(spot.shareGalleryUrl) }
    val photographer = spot.effectiveKind == PhotoSpotKind.PHOTOGRAPHER
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(Res.string.photo_spots_publish)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(Res.string.photo_spots_public_warning), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(Res.string.photo_spots_public_location, spot.lat, spot.lon), style = MaterialTheme.typography.bodySmall)
                PhotoShareChoice(stringResource(Res.string.photo_spots_name), name, spot.name.isNotBlank()) { name = it }
                PhotoShareChoice(stringResource(Res.string.photo_spots_details), details, spot.details.isNotBlank()) { details = it }
                if (photographer) {
                    PhotoShareChoice(stringResource(Res.string.photo_spots_share_window), window, spot.activeFromMs != null || spot.activeUntilMs != null) { window = it }
                    PhotoShareChoice(stringResource(Res.string.photographer_gallery_short), gallery, spot.galleryUrl != null) { gallery = it }
                } else {
                    PhotoShareChoice(stringResource(Res.string.photo_spots_url), link, spot.photoUrl != null) { link = it }
                }
            }
        },
        confirmButton = { Button(onClick = { onPublish(spot.copy(shareName = name, shareDetails = details, sharePhotoUrl = link, shareWindow = window, shareGalleryUrl = gallery)) }, enabled = !busy && (name || details || (link && spot.photoUrl != null) || (window && (spot.activeFromMs != null || spot.activeUntilMs != null)) || (gallery && spot.galleryUrl != null)), shape = Radius.Control) { Text(stringResource(if (busy) Res.string.photo_spots_publishing else Res.string.photo_spots_publish)) } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

@Composable
private fun PhotoShareChoice(label: String, checked: Boolean, enabled: Boolean, onChecked: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked && enabled, onCheckedChange = onChecked, enabled = enabled)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FollowPhotoSpotBox(nostr: NostrService) {
    var address by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<FollowPhotoSpotOutcome?>(null) }
    val scope = rememberCoroutineScope()
    Text(stringResource(Res.string.photo_spots_follow_title), style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(address, { address = it; outcome = null }, label = { Text(stringResource(Res.string.photo_spots_address)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Button(onClick = {
        busy = true
        scope.launch {
            val result = nostr.followPhotoSpot(address)
            outcome = result
            if (result is FollowPhotoSpotOutcome.Imported) address = ""
            busy = false
        }
    }, enabled = !busy && address.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) { Text(stringResource(Res.string.photo_spots_import)) }
    outcome?.let { result ->
        val message = when (result) {
            is FollowPhotoSpotOutcome.Imported -> stringResource(Res.string.photo_spots_imported, result.spot.name)
            FollowPhotoSpotOutcome.NoAnswer -> stringResource(Res.string.nostr_no_answer)
            FollowPhotoSpotOutcome.NotFound -> stringResource(Res.string.nostr_not_found)
            FollowPhotoSpotOutcome.BadAddress -> stringResource(Res.string.nostr_bad_address)
            FollowPhotoSpotOutcome.Disabled -> stringResource(Res.string.photo_spots_nostr_disabled)
        }
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}

/** What the rider is typing for a new or edited spot, kept apart from the saved [PhotoSpot] until "Done". */
@Stable
class SpotDraft(val id: String, initial: PhotoSpot?, kind: PhotoSpotKind?) {
    var kind by mutableStateOf(kind ?: initial?.effectiveKind)
    var name by mutableStateOf(initial?.name.orEmpty())
    var details by mutableStateOf(initial?.details.orEmpty())
    var galleryUrl by mutableStateOf(initial?.galleryUrl.orEmpty())
    var photoUrl by mutableStateOf(initial?.photoUrl.orEmpty())
    var fromMs by mutableStateOf(initial?.activeFromMs)
    var untilMs by mutableStateOf(initial?.activeUntilMs)
    var startInHours by mutableStateOf<Int?>(null)
    var hours by mutableStateOf<Int?>(null)
    var fromPhone by mutableStateOf(initial?.photoOnDevice == true || initial?.photoUrl == null)
    var photoOnDevice by mutableStateOf(initial?.photoOnDevice == true)
    /** The linked picture loaded once in the preview. */
    var linkChecked by mutableStateOf(initial?.photoUrl != null)
    var preview by mutableStateOf<ImageBitmap?>(null)

    val linkValid: Boolean get() = photoUrl.isBlank() || PhotoLinks.isAllowed(photoUrl.trim())
    val galleryValid: Boolean get() = galleryUrl.isBlank() || PhotoLinks.isAllowed(galleryUrl.trim())

    /** A photo place needs a picture: from the phone, or a link that showed up in the preview. */
    fun canSave(photosAvailable: Boolean): Boolean = when (kind) {
        PhotoSpotKind.PHOTOGRAPHER -> name.isNotBlank() && galleryValid
        PhotoSpotKind.PHOTO -> name.isNotBlank() && (if (fromPhone) photoOnDevice else photoUrl.isNotBlank() && linkValid && (linkChecked || !photosAvailable))
        null -> false
    }

    fun setWindow(startIn: Int?, length: Int?, nowMs: Long) {
        startInHours = startIn ?: startInHours ?: 0
        hours = length ?: hours ?: 2
        val (from, until) = SpotTime.window(nowMs, startInHours ?: 0, hours ?: 2)
        fromMs = from
        untilMs = until
    }

    fun clearWindow() { fromMs = null; untilMs = null; startInHours = null; hours = null }

    fun toSpot(base: PhotoSpot?, point: LatLon): PhotoSpot {
        val k = kind ?: PhotoSpotKind.PHOTO
        val photographer = k == PhotoSpotKind.PHOTOGRAPHER
        val link = photoUrl.trim().takeIf { !photographer && !fromPhone && it.isNotEmpty() }
        return (base ?: PhotoSpot(id, name, lat = point.lat, lon = point.lon)).copy(
            name = name.trim(), details = details.trim(), kind = k,
            photographer = if (photographer) name.trim() else "",
            photoUrl = link,
            photoOnDevice = !photographer && fromPhone && photoOnDevice,
            galleryUrl = galleryUrl.trim().takeIf { photographer && it.isNotEmpty() },
            activeFromMs = fromMs.takeIf { photographer }, activeUntilMs = untilMs.takeIf { photographer },
        )
    }
}

/** The questions of a spot: different for a photographer and for a place with a photo (#606, #607). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpotFormFields(draft: SpotDraft, photos: PhotoSpotPhotos?) {
    val scope = rememberCoroutineScope()
    val is24h = is24HourClock()
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    when (draft.kind) {
        PhotoSpotKind.PHOTOGRAPHER -> {
            OutlinedTextField(draft.name, { draft.name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.photographer_name)) }, singleLine = true)
            OutlinedTextField(draft.details, { draft.details = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.photographer_where)) }, minLines = 2, maxLines = 2)
            Text(stringResource(Res.string.photo_spot_when), style = MaterialTheme.typography.labelLarge)
            val from = draft.fromMs
            val until = draft.untilMs
            if (from != null || until != null) {
                fun at(ms: Long) = SpotTime.clock(ms, localUtcOffsetMinutes(ms), is24h)
                Text(listOfNotNull(from?.let(::at), until?.let(::at)).joinToString(" – "), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(Res.string.photographer_starts), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 2, 4).forEach { h ->
                    FilterChip(draft.startInHours == h, { draft.setWindow(h, null, now) },
                        label = { Text(if (h == 0) stringResource(Res.string.photo_spot_start_now) else stringResource(Res.string.photo_spot_in_hours, h)) },
                        modifier = Modifier.heightIn(min = Touch.Min))
                }
            }
            Text(stringResource(Res.string.photographer_duration), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 4, 8).forEach { h ->
                    FilterChip(draft.hours == h, { draft.setWindow(null, h, now) }, label = { Text(stringResource(Res.string.photo_spot_hours, h)) }, modifier = Modifier.heightIn(min = Touch.Min))
                }
                if (draft.fromMs != null || draft.untilMs != null) {
                    FilterChip(false, { draft.clearWindow() }, label = { Text(stringResource(Res.string.photographer_no_window)) }, modifier = Modifier.heightIn(min = Touch.Min))
                }
            }
            OutlinedTextField(draft.galleryUrl, { draft.galleryUrl = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.photographer_gallery)) }, singleLine = true, isError = !draft.galleryValid)
        }
        PhotoSpotKind.PHOTO -> {
            OutlinedTextField(draft.name, { draft.name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.photo_spot_place_name)) }, singleLine = true)
            OutlinedTextField(draft.details, { draft.details = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.photo_spots_details)) }, minLines = 2, maxLines = 2)
            Text(stringResource(Res.string.photo_spot_photo_label), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(draft.fromPhone, { draft.fromPhone = true; draft.preview = null }, label = { Text(stringResource(Res.string.photo_spot_source_phone)) }, modifier = Modifier.heightIn(min = Touch.Min))
                FilterChip(!draft.fromPhone, { draft.fromPhone = false; draft.preview = null }, label = { Text(stringResource(Res.string.photo_spot_source_link)) }, modifier = Modifier.heightIn(min = Touch.Min))
            }
            var busy by remember { mutableStateOf(false) }
            var failed by remember { mutableStateOf(false) }
            if (draft.fromPhone) {
                if (photos != null) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                busy = true
                                if (photos.pick(draft.id)) {
                                    draft.photoOnDevice = true
                                    draft.preview = decodeSpotImage(photos.load(draft.id))
                                }
                                busy = false
                            }
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
                    ) { Text(stringResource(if (draft.photoOnDevice) Res.string.photo_spot_replace else Res.string.photo_spot_pick)) }
                }
            } else {
                OutlinedTextField(
                    draft.photoUrl, { draft.photoUrl = it; draft.linkChecked = false; draft.preview = null; failed = false },
                    Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.photo_spot_link_label)) }, singleLine = true, isError = !draft.linkValid,
                )
                Text(stringResource(Res.string.photo_spot_link_preview_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (photos != null) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                busy = true
                                failed = false
                                val url = draft.photoUrl.trim()
                                val bitmap = decodeSpotImage(SpotImageCache.get(url) ?: photos.download(url)?.also { SpotImageCache.put(url, it) })
                                draft.preview = bitmap
                                draft.linkChecked = bitmap != null
                                failed = bitmap == null
                                busy = false
                            }
                        },
                        enabled = !busy && draft.photoUrl.isNotBlank() && draft.linkValid, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
                    ) { Text(stringResource(if (busy) Res.string.photo_spot_checking else Res.string.photo_spot_check_link)) }
                }
                if (failed) Text(stringResource(Res.string.photo_spot_preview_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            // The photo in the form: loaded once for the preview, then kept in the draft.
            LaunchedEffect(draft.photoOnDevice, draft.fromPhone) {
                if (draft.fromPhone && draft.photoOnDevice && draft.preview == null && photos != null) draft.preview = decodeSpotImage(photos.load(draft.id))
            }
            draft.preview?.let { bitmap ->
                Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).clip(Radius.Card))
            }
            if (!draft.canSave(photos != null)) Text(stringResource(Res.string.photo_spot_photo_required), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        null -> Unit
    }
}

@Composable
fun PhotoSpotEditorDialog(spot: PhotoSpot, photos: PhotoSpotPhotos?, onDismiss: () -> Unit, onSave: (PhotoSpot) -> Unit) {
    val draft = remember(spot.id) { SpotDraft(spot.id, spot, null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.photo_spots_editor_title)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { SpotFormFields(draft, photos) } },
        confirmButton = { Button(onClick = {
            if (draft.kind == PhotoSpotKind.PHOTO && !draft.fromPhone && spot.photoOnDevice) photos?.delete?.invoke(spot.id)
            onSave(draft.toSpot(spot, spot.point))
        }, enabled = draft.canSave(photos != null), shape = Radius.Control) { Text(stringResource(Res.string.stop_edit_done)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

/**
 * Editor for a point just chosen on the map (#300). It is a card at the bottom, not a dialog:
 * the map stays visible above it and the caller keeps the chosen point in view. First the rider
 * chooses what the point is (#607), then the questions of that kind come.
 */
@Composable
fun NewPhotoSpotSheet(point: LatLon, photos: PhotoSpotPhotos?, onDismiss: () -> Unit, onSave: (PhotoSpot) -> Unit, modifier: Modifier = Modifier) {
    val draft = remember { SpotDraft(ProfileData.newId(), null, null) }
    val cancel = { if (draft.photoOnDevice) photos?.delete?.invoke(draft.id); onDismiss() }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth().padding(12.dp).navigationBarsPadding().imePadding(),
    ) {
        Column(Modifier.padding(16.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (draft.kind == null) {
                Text(stringResource(Res.string.photo_spot_kind_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(Res.string.photo_spot_kind_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                KindChoice(AppIcons.PhotographerMarker, stringResource(Res.string.photo_spot_kind_photographer_title), stringResource(Res.string.photo_spot_kind_photographer_help)) { draft.kind = PhotoSpotKind.PHOTOGRAPHER }
                KindChoice(AppIcons.PhotoSpotMarker, stringResource(Res.string.photo_spot_kind_photo_title), stringResource(Res.string.photo_spot_kind_photo_help)) { draft.kind = PhotoSpotKind.PHOTO }
                TextButton(onClick = cancel, modifier = Modifier.align(Alignment.End)) { Text(stringResource(Res.string.route_cancel)) }
            } else {
                Text(stringResource(if (draft.kind == PhotoSpotKind.PHOTOGRAPHER) Res.string.photo_spot_kind_photographer else Res.string.photo_spot_kind_photo), style = MaterialTheme.typography.titleLarge)
                SpotFormFields(draft, photos)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = cancel) { Text(stringResource(Res.string.route_cancel)) }
                    Button(onClick = { onSave(draft.toSpot(null, point)) }, enabled = draft.canSave(photos != null), shape = Radius.Control) { Text(stringResource(Res.string.stop_edit_done)) }
                }
            }
        }
    }
}

@Composable
private fun KindChoice(icon: ImageVector, title: String, help: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = Radius.Card, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = androidx.compose.ui.graphics.Color.Unspecified, modifier = Modifier.size(36.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
