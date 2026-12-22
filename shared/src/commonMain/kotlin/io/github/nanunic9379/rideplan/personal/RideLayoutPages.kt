package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.cockpit.RideDisplayItem
import io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile
import io.github.nanunic9379.rideplan.cockpit.RideEditLock
import io.github.nanunic9379.rideplan.cockpit.RideLayoutBook
import io.github.nanunic9379.rideplan.cockpit.RideLayouts
import io.github.nanunic9379.rideplan.cockpit.RideScreenLayout
import io.github.nanunic9379.rideplan.cockpit.RideSize
import io.github.nanunic9379.rideplan.cockpit.RideSlot
import io.github.nanunic9379.rideplan.cockpit.RideStopDetector
import io.github.nanunic9379.rideplan.cockpit.rideEditLock
import io.github.nanunic9379.rideplan.nav.rideDisplayProfileName
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

private val ItemOrder = listOf(
    RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL, RideDisplayItem.NEXT_STOP,
    RideDisplayItem.RANGE, RideDisplayItem.SPEED_LIMIT, RideDisplayItem.GROUP,
)

private fun RideDisplayItem.nameRes(): StringResource = when (this) {
    RideDisplayItem.SPEED -> Res.string.ride_display_chip_speed
    RideDisplayItem.ARRIVAL -> Res.string.ride_display_chip_arrival
    RideDisplayItem.NEXT_STOP -> Res.string.ride_display_chip_next_stop
    RideDisplayItem.RANGE -> Res.string.ride_display_chip_range
    RideDisplayItem.GROUP -> Res.string.ride_display_chip_group
    RideDisplayItem.SPEED_LIMIT -> Res.string.ride_layout_item_limit_name
}

private fun RideDisplayItem.noteRes(): StringResource = when (this) {
    RideDisplayItem.SPEED -> Res.string.ride_layout_item_speed
    RideDisplayItem.ARRIVAL -> Res.string.ride_layout_item_arrival
    RideDisplayItem.NEXT_STOP -> Res.string.ride_layout_item_next_stop
    RideDisplayItem.RANGE -> Res.string.ride_layout_item_range
    RideDisplayItem.GROUP -> Res.string.ride_layout_item_group
    RideDisplayItem.SPEED_LIMIT -> Res.string.ride_layout_item_limit
}

private fun RideSlot.nameRes(): StringResource = when (this) {
    RideSlot.TOP_START -> Res.string.ride_layout_slot_top_start
    RideSlot.TOP_END -> Res.string.ride_layout_slot_top_end
    RideSlot.BOTTOM_START -> Res.string.ride_layout_slot_bottom_start
    RideSlot.BOTTOM_END -> Res.string.ride_layout_slot_bottom_end
}

private fun RideSize.nameRes(): StringResource = when (this) {
    RideSize.COMPACT -> Res.string.ride_layout_size_compact
    RideSize.STANDARD -> Res.string.ride_layout_size_standard
    RideSize.EXTENDED -> Res.string.ride_layout_size_extended
}

private fun RideLayoutsPresetName(preset: RideLayouts.Preset): StringResource = when (preset) {
    RideLayouts.Preset.ESSENTIAL -> Res.string.ride_display_profile_essential
    RideLayouts.Preset.TOURING -> Res.string.ride_display_profile_touring
    RideLayouts.Preset.SPORT -> Res.string.ride_display_profile_sport
    RideLayouts.Preset.GROUP -> Res.string.ride_display_profile_group
    RideLayouts.Preset.CITY -> Res.string.ride_layout_preset_city
}

/**
 * Whether the screens can be edited now (#641): never during navigation, and never while the
 * bike moves (a speed of 5 km/h or more in the last few seconds, from the ride detection). With no
 * speed reading nothing says it moves, so it is open.
 */
@Composable
fun rememberRideEditLock(rides: RideScreenState, detection: RideDetectionActions?): RideEditLock {
    val detector = remember { RideStopDetector() }
    var stopped by remember { mutableStateOf(true) }
    LaunchedEffect(detection) {
        while (true) {
            val speed = detection?.takeIf { it.active }?.speedKmh
            stopped = detector.update(Clock.System.now().toEpochMilliseconds(), speed)
            delay(1_000L)
        }
    }
    return rideEditLock(rides.navigating, stopped)
}

/** A card that says why the editing is locked. */
@Composable
private fun LockNote(lock: RideEditLock) {
    if (lock == RideEditLock.NONE) return
    NoteCard(
        AppIcons.Lock,
        stringResource(if (lock == RideEditLock.NAVIGATING) Res.string.ride_layout_locked_nav else Res.string.ride_layout_locked_moving),
        MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer,
    )
}

private fun ProfileStore.layoutBook(): RideLayoutBook = RideLayoutBook.decode(data.settings.rideDisplayLayouts)

private fun ProfileStore.saveLayouts(change: (RideLayoutBook) -> RideLayoutBook) {
    editSettings { copy(rideDisplayLayouts = change(RideLayoutBook.decode(rideDisplayLayouts)).encode()) }
}

/** Settings, Ride screens: the screens with what each one shows, and a way back to the defaults. */
@Composable
fun RideLayoutsPage(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val book = store.layoutBook()
    val lock = rememberRideEditLock(rides, platform?.rideDetection)
    var resetAll by remember { mutableStateOf(false) }
    SubPage(stringResource(Res.string.ride_layout_title), onBack = { rides.back() }) {
        Text(stringResource(Res.string.ride_layout_intro), style = MaterialTheme.typography.bodyMedium)
        LockNote(lock)
        SectionLabel(stringResource(Res.string.ride_layout_screens))
        RowGroup {
            val profiles = RideDisplayProfile.entries
            profiles.forEachIndexed { i, profile ->
                if (i > 0) GroupDivider()
                val damaged = profile in book.damaged
                val name = rideDisplayProfileName(profile)
                val layout = book.layoutFor(profile)
                val custom = book.isCustom(profile)
                val editDescription = stringResource(Res.string.ride_layout_edit_desc, name)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                layout.items.map { stringResource(it.nameRes()) }.joinToString(" · ").ifEmpty { stringResource(Res.string.ride_layout_slot_empty) },
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val state = when {
                                custom -> stringResource(Res.string.ride_layout_custom)
                                profile == RideDisplayProfile.GROUP -> stringResource(Res.string.ride_layout_group_only)
                                else -> stringResource(Res.string.ride_layout_default)
                            }
                            Text(state, style = MaterialTheme.typography.labelMedium, color = if (custom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = { rides.open(Dest.RideLayoutEdit(profile)) },
                            enabled = lock == RideEditLock.NONE && !damaged,
                            modifier = Modifier.heightIn(min = Touch.Glove).semantics { contentDescription = editDescription },
                        ) { Text(stringResource(Res.string.ride_layout_edit)) }
                    }
                    if (damaged) DamagedNote(
                        onReset = { store.saveLayouts { it.reset(profile) } },
                        onRedo = { store.saveLayouts { it.reset(profile) }; rides.open(Dest.RideLayoutEdit(profile)) },
                        redoEnabled = lock == RideEditLock.NONE,
                    )
                }
            }
        }
        OutlinedButton(
            onClick = { resetAll = true },
            enabled = book.entries.isNotEmpty() || book.damaged.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
        ) { Text(stringResource(Res.string.ride_layout_reset_all)) }
        Text(stringResource(Res.string.ride_layout_rule), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (resetAll) ConfirmReset(
        title = stringResource(Res.string.ride_layout_reset_all_title),
        text = stringResource(Res.string.ride_layout_reset_all_text),
        onConfirm = { store.saveLayouts { it.resetAll() }; resetAll = false },
        onDismiss = { resetAll = false },
    )
}

/** What shows for a screen whose saved copy cannot be read: one tap to go back, no dialog. */
@Composable
private fun DamagedNote(onReset: () -> Unit, onRedo: () -> Unit, redoEnabled: Boolean) {
    NoteCard(
        AppIcons.Info, stringResource(Res.string.ride_layout_damaged),
        MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onReset, modifier = Modifier.heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.ride_layout_reset)) }
        OutlinedButton(onClick = onRedo, enabled = redoEnabled, modifier = Modifier.heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.ride_layout_redo)) }
    }
}

@Composable
private fun ConfirmReset(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(Res.string.ride_layout_reset)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.ride_layout_cancel)) } },
    )
}

/** The editor of one screen: switch to the default, live preview, presets, the four slots. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideLayoutEditPage(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?, profile: RideDisplayProfile) {
    val book = store.layoutBook()
    val lock = rememberRideEditLock(rides, platform?.rideDetection)
    val editable = lock == RideEditLock.NONE
    val name = rideDisplayProfileName(profile)
    val layout = book.editable(profile)
    val useDefault = book.entries[profile]?.useDefault ?: true
    var picking by remember { mutableStateOf<RideSlot?>(null) }
    var reset by remember { mutableStateOf(false) }
    val shown = if (useDefault) RideLayouts.default(profile) else layout
    SubPage(
        stringResource(Res.string.ride_layout_edit_title, name), onBack = { rides.back() },
        actions = {
            TextButton(onClick = { reset = true }, enabled = editable && book.entries[profile] != null) { Text(stringResource(Res.string.ride_layout_reset)) }
        },
    ) {
        LockNote(lock)
        RowGroup {
            SwitchRow(
                AppIcons.Tune,
                stringResource(Res.string.ride_layout_use_default),
                stringResource(if (useDefault) Res.string.ride_layout_use_default_on else Res.string.ride_layout_use_default_off),
                checked = useDefault, enabled = editable,
            ) { on -> store.saveLayouts { it.withUseDefault(profile, on) } }
        }
        SectionLabel(stringResource(Res.string.ride_layout_preview))
        RideLayoutPreview(shown)
        Text(stringResource(Res.string.ride_layout_turn_fixed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val editing = editable && !useDefault
        SectionLabel(stringResource(Res.string.ride_layout_start_from))
        PresetChips(enabled = editing) { preset -> store.saveLayouts { it.withLayout(profile, RideLayouts.preset(preset)) } }
        SectionLabel(stringResource(Res.string.ride_layout_slots))
        RowGroup {
            val covered = RideLayouts.covered(shown)
            RideSlot.entries.forEachIndexed { i, slot ->
                if (i > 0) GroupDivider()
                val config = shown[slot]
                val isCovered = slot in covered
                val item = config.item?.let { stringResource(it.nameRes()) } ?: stringResource(Res.string.ride_layout_slot_empty)
                val size = stringResource(config.size.nameRes())
                val slotName = stringResource(slot.nameRes())
                val spoken = stringResource(Res.string.ride_layout_slot_desc, slotName, if (isCovered) stringResource(Res.string.ride_layout_slot_covered) else item, size)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .clickable(enabled = editing && !isCovered, role = Role.Button) { picking = slot }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .alpha(if (editing && !isCovered) 1f else 0.6f)
                        .semantics(mergeDescendants = true) { contentDescription = spoken },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(slotName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (isCovered) stringResource(Res.string.ride_layout_slot_covered) else item, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (!isCovered && config.item != null) Text(size, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Button(onClick = { rides.back() }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.ride_layout_done)) }
    }
    picking?.let { slot ->
        if (!editable) picking = null
        RideSlotPicker(
            slot = slot, layout = shown,
            onItem = { item -> store.saveLayouts { it.withLayout(profile, RideLayouts.place(it.editable(profile), slot, item)) } },
            onSize = { size -> store.saveLayouts { it.withLayout(profile, RideLayouts.resize(it.editable(profile), slot, size)) } },
            onDismiss = { picking = null },
        )
    }
    if (reset) ConfirmReset(
        title = stringResource(Res.string.ride_layout_reset_title, name),
        text = stringResource(Res.string.ride_layout_reset_text, name),
        onConfirm = { store.saveLayouts { it.reset(profile) }; reset = false },
        onDismiss = { reset = false },
    )
}

@Composable
private fun PresetChips(enabled: Boolean, onPick: (RideLayouts.Preset) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RideLayouts.Preset.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { preset ->
                    FilterChip(
                        selected = false, onClick = { onPick(preset) }, enabled = enabled,
                        label = { Text(stringResource(RideLayoutsPresetName(preset)), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.heightIn(min = Touch.Min),
                    )
                }
            }
        }
    }
}

/** Picks the item of a slot and its size; the choice applies at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RideSlotPicker(
    slot: RideSlot,
    layout: RideScreenLayout,
    onItem: (RideDisplayItem?) -> Unit,
    onSize: (RideSize) -> Unit,
    onDismiss: () -> Unit,
) {
    val config = layout[slot]
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(slot.nameRes()), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(Res.string.ride_layout_pick_hint), style = MaterialTheme.typography.bodyMedium)
            for (item in ItemOrder) PickRow(stringResource(item.nameRes()), stringResource(item.noteRes()), null, config.item == item, true) { onItem(item) }
            // No live source for the lean angle yet: shown, but it cannot be chosen, and it says why.
            PickRow(stringResource(Res.string.ride_layout_item_lean), stringResource(Res.string.ride_layout_item_lean_why), stringResource(Res.string.ride_layout_unavailable), false, false) {}
            PickRow(stringResource(Res.string.ride_layout_slot_empty), null, null, config.item == null, true) { onItem(null) }
            Text(stringResource(Res.string.ride_layout_size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (size in RideSize.entries) FilterChip(
                    selected = config.size == size, onClick = { onSize(size) }, enabled = config.item != null,
                    label = { Text(stringResource(size.nameRes()), maxLines = 1) },
                    modifier = Modifier.heightIn(min = Touch.Glove),
                )
            }
            Text(stringResource(Res.string.ride_layout_size_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove).padding(top = 8.dp)) { Text(stringResource(Res.string.ride_layout_done)) }
        }
    }
}

@Composable
private fun PickRow(title: String, note: String?, tag: String?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .alpha(if (enabled) 1f else 0.6f)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { this.selected = selected },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (tag != null) Text(tag, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A small phone with the turn banner on top and the slots as they will sit on the map, drawn with
 * the app colours. Sample values only: it shows where things go, not live data.
 */
@Composable
private fun RideLayoutPreview(layout: RideScreenLayout) {
    val covered = RideLayouts.covered(layout)
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().heightIn(min = 280.dp)
            .background(scheme.surfaceContainerHighest, RoundedCornerShape(20.dp))
            .border(BorderStroke(1.dp, scheme.outlineVariant), RoundedCornerShape(20.dp))
            .padding(10.dp),
    ) {
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().background(scheme.inverseSurface, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.Route, contentDescription = null, tint = scheme.inverseOnSurface, modifier = Modifier.size(20.dp))
            Text("300 m", color = scheme.inverseOnSurface, fontWeight = FontWeight.Bold)
        }
        fun place(slot: RideSlot): Modifier = Modifier.align(
            when (slot) {
                RideSlot.TOP_START -> Alignment.TopStart
                RideSlot.TOP_END -> Alignment.TopEnd
                RideSlot.BOTTOM_START -> Alignment.BottomStart
                RideSlot.BOTTOM_END -> Alignment.BottomEnd
            },
        )
        for (slot in RideSlot.entries) {
            val config = layout[slot]
            val item = config.item ?: continue
            if (slot in covered) continue
            val top = slot == RideSlot.TOP_START || slot == RideSlot.TOP_END
            val m = place(slot).padding(top = if (top) 56.dp else 0.dp).let { if (config.size == RideSize.EXTENDED) it.fillMaxWidth() else it }
            PreviewChip(item, config.size, m)
        }
    }
}

@Composable
private fun PreviewChip(item: RideDisplayItem, size: RideSize, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val value = when (item) {
        RideDisplayItem.SPEED -> "62"
        RideDisplayItem.ARRIVAL -> "18:42"
        RideDisplayItem.NEXT_STOP -> "Bar Lago"
        RideDisplayItem.RANGE -> "~140 km"
        RideDisplayItem.SPEED_LIMIT -> "50"
        RideDisplayItem.GROUP -> "4"
    }
    Column(
        modifier.background(scheme.surface, RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        if (size != RideSize.COMPACT) Text(stringResource(item.nameRes()), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            value, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.ExtraBold,
            style = if (size == RideSize.EXTENDED) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
        )
    }
}
