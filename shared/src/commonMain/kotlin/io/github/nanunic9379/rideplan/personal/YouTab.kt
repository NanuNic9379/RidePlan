package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.resources.profile_color_option
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.live.RiderPicture
import io.github.nanunic9379.rideplan.profile.Period
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RideStats
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.garage_add
import io.github.nanunic9379.rideplan.resources.garage_count
import io.github.nanunic9379.rideplan.resources.garage_title
import io.github.nanunic9379.rideplan.resources.log_title
import io.github.nanunic9379.rideplan.resources.nav_you
import io.github.nanunic9379.rideplan.resources.outings_count
import io.github.nanunic9379.rideplan.resources.profile_color
import io.github.nanunic9379.rideplan.resources.profile_color_help
import io.github.nanunic9379.rideplan.resources.profile_edit
import io.github.nanunic9379.rideplan.resources.profile_local
import io.github.nanunic9379.rideplan.resources.profile_name
import io.github.nanunic9379.rideplan.resources.profile_picture_change
import io.github.nanunic9379.rideplan.resources.profile_picture_choose
import io.github.nanunic9379.rideplan.resources.profile_picture_remove
import io.github.nanunic9379.rideplan.resources.profile_picture_share
import io.github.nanunic9379.rideplan.resources.profile_picture_share_sub
import io.github.nanunic9379.rideplan.resources.profile_picture_title
import io.github.nanunic9379.rideplan.resources.profile_your_bike
import io.github.nanunic9379.rideplan.resources.settings_title
import io.github.nanunic9379.rideplan.resources.stat_km
import io.github.nanunic9379.rideplan.resources.stat_longest
import io.github.nanunic9379.rideplan.resources.stat_outings
import io.github.nanunic9379.rideplan.resources.you_anon
import io.github.nanunic9379.rideplan.resources.you_privacy
import io.github.nanunic9379.rideplan.live.leftText
import io.github.nanunic9379.rideplan.live.ticking
import io.github.nanunic9379.rideplan.resources.groups_row_empty
import io.github.nanunic9379.rideplan.resources.groups_title
import io.github.nanunic9379.rideplan.resources.groups_count
import io.github.nanunic9379.rideplan.resources.groups_row_sharing
import io.github.nanunic9379.rideplan.resources.you_since
import io.github.nanunic9379.rideplan.resources.you_things
import io.github.nanunic9379.rideplan.resources.track_sessions_title
import io.github.nanunic9379.rideplan.resources.track_session_running
import io.github.nanunic9379.rideplan.resources.track_circuits_count
import io.github.nanunic9379.rideplan.resources.detect_notice_fix
import io.github.nanunic9379.rideplan.resources.detect_notice_location
import io.github.nanunic9379.rideplan.resources.detect_notice_notifications
import io.github.nanunic9379.rideplan.resources.detect_notice_restart
import io.github.nanunic9379.rideplan.resources.places_count
import io.github.nanunic9379.rideplan.resources.places_title
import io.github.nanunic9379.rideplan.resources.zones_count
import io.github.nanunic9379.rideplan.resources.zones_title
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.launch

/**
 * The You tab (#21): who you are, three numbers, then everything that is yours. Nothing here
 * goes online: the "coming soon" card only says what will come.
 */
@Composable
fun YouTab(store: ProfileStore, rides: RideScreenState, platform: PlatformActions?, padding: PaddingValues) {
    val data = store.data
    val p = data.profile
    val all = RideStats.of(data, Period.ALL, store.time())
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.nav_you), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(p.name, p.color, 64.dp, picture = p.picture)
            Column(Modifier.weight(1f)) {
                Text(
                    p.name.trim().ifEmpty { stringResource(Res.string.you_anon) },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val (_, m, y) = civilDate(p.createdAt)
                val since = stringResource(Res.string.you_since, monthLong(m), y)
                Text(
                    listOfNotNull(data.defaultBike?.name, since).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalIconButton(onClick = { rides.open(Dest.EditProfile) }, modifier = Modifier.size(Touch.Glove)) {
                Icon(AppIcons.Edit, contentDescription = stringResource(Res.string.profile_edit))
            }
            // Settings (#522): one button up here instead of a row down there; the statistics are the three tiles below.
            FilledTonalIconButton(onClick = { rides.open(Dest.Settings) }, modifier = Modifier.size(Touch.Glove)) {
                Icon(AppIcons.Settings, contentDescription = stringResource(Res.string.settings_title))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val open = { rides.open(Dest.Stats) }
            StatTile("${all.outings}", stringResource(Res.string.stat_outings), Modifier.weight(1f), onClick = open)
            StatTile(distanceNumber(all.km), stringResource(Res.string.stat_km), Modifier.weight(1f), unit = distanceUnit(), onClick = open)
            val longest = all.longestKm
            StatTile(
                longest?.let { distanceNumber(it) } ?: "–",
                stringResource(Res.string.stat_longest),
                Modifier.weight(1f),
                unit = longest?.let { distanceUnit() },
                onClick = open,
            )
        }

        SectionLabel(stringResource(Res.string.you_things))
        RowGroup {
            Box(Modifier.tourTarget(TourTarget.GARAGE)) {
                NavRow(
                    AppIcons.Moto,
                    stringResource(Res.string.garage_title),
                    if (data.bikes.isEmpty()) stringResource(Res.string.garage_add) else pluralStringResource(Res.plurals.garage_count, data.bikes.size, data.bikes.size),
                    onClick = { rides.open(Dest.Garage) },
                )
            }
            GroupDivider()
            NavRow(AppIcons.History, stringResource(Res.string.log_title), pluralStringResource(Res.plurals.outings_count, all.outings, all.outings), onClick = { rides.open(Dest.Log) })
            // Track mode (#476) is switched in Settings, Riding (#517); its sessions are here while it is on.
            if (data.settings.trackMode) {
                GroupDivider()
                val running = rides.circuitSession?.active == true
                NavRow(
                    AppIcons.Timer,
                    stringResource(Res.string.track_sessions_title),
                    if (running) stringResource(Res.string.track_session_running)
                    else pluralStringResource(Res.plurals.track_circuits_count, data.circuits.size, data.circuits.size),
                    onClick = { rides.open(Dest.TrackMode) },
                )
            }
        }

        // Groups on their own (#835): only with their switch on, and where the phone can share.
        val groups = platform?.nostr?.groups?.takeIf { data.settings.groupsOn && platform.roomShare != null }
        val hub = platform?.roomShare?.hub
        if (groups != null) ticking()
        val sharing = hub?.status?.takeIf { it.room }
        PrivacySection(
            groups = groups?.let { GroupsRow(it.all().size, sharing?.let { hub?.roomRemainingMs() ?: 0L }) },
            places = data.places.size,
            zones = data.privateZones.size,
            onOpen = { rides.open(it) },
        )
    }
}

/** What the Groups row of [PrivacySection] says: how many groups, and for how long the rider is still sharing with one. */
internal data class GroupsRow(val count: Int, val sharingLeftMs: Long? = null)

/**
 * "Privacy and data": the groups (with their switch on), the saved places and the private zones,
 * then the line that nothing leaves the phone. Only the counts come in, so it can be drawn alone.
 */
@Composable
internal fun PrivacySection(groups: GroupsRow?, places: Int, zones: Int, onOpen: (Dest) -> Unit) {
    SectionLabel(stringResource(Res.string.you_privacy))
    RowGroup {
        if (groups != null) {
            val count = pluralStringResource(Res.plurals.groups_count, groups.count, groups.count)
            // A count like the rows next to it; while sharing, the same line the group list uses.
            NavRow(
                AppIcons.Group,
                stringResource(Res.string.groups_title),
                when {
                    groups.count == 0 -> stringResource(Res.string.groups_row_empty)
                    groups.sharingLeftMs != null -> stringResource(Res.string.groups_row_sharing, count, leftText(groups.sharingLeftMs))
                    else -> count
                },
                onClick = { onOpen(Dest.Groups) },
            )
            GroupDivider()
        }
        NavRow(AppIcons.Pin, stringResource(Res.string.places_title), pluralStringResource(Res.plurals.places_count, places, places), onClick = { onOpen(Dest.Places) })
        GroupDivider()
        NavRow(AppIcons.Pin, stringResource(Res.string.zones_title), pluralStringResource(Res.plurals.zones_count, zones, zones), onClick = { onOpen(Dest.Zones) })
    }
    Row(
        Modifier.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.profile_local), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The optional picture for group rides: chosen from the gallery, removed, and a switch, off by
 * default, that lets it go to the ride group. It is shown only to the riders of the group,
 * encrypted with the group key like the positions, and only while sharing the position.
 */
@Composable
private fun ProfilePictureSection(store: ProfileStore, pickPicture: (suspend () -> RiderPicture?)?) {
    val p = store.data.profile
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    if (pickPicture == null && p.picture == null) return
    SectionLabel(stringResource(Res.string.profile_picture_title))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pickPicture != null) {
            FilledTonalButton(
                onClick = {
                    picking = true
                    scope.launch {
                        try {
                            val picked = pickPicture()
                            if (picked != null) store.update { it.copy(profile = it.profile.copy(picture = picked.encode())) }
                        } finally {
                            picking = false
                        }
                    }
                },
                enabled = !picking,
                modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
            ) {
                Text(stringResource(if (p.picture == null) Res.string.profile_picture_choose else Res.string.profile_picture_change))
            }
        }
        if (p.picture != null) {
            OutlinedButton(
                // Removed also from the group: the switch goes off and the next position says so.
                onClick = { store.update { it.copy(profile = it.profile.copy(picture = null, showPicture = false)) } },
                modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
            ) {
                Text(stringResource(Res.string.profile_picture_remove))
            }
        }
    }
    RowGroup {
        SwitchRow(
            AppIcons.Group,
            stringResource(Res.string.profile_picture_share),
            stringResource(Res.string.profile_picture_share_sub),
            checked = p.showPicture && p.picture != null,
            enabled = p.picture != null,
        ) { on -> store.update { it.copy(profile = it.profile.copy(showPicture = on)) } }
    }
}

/**
 * What keeps the always-on detection (#391) from working fully, next to its switch, with the one
 * tap that fixes it. Nothing fails in silence.
 */
@Composable
internal fun DetectionNoticeCard(detection: RideDetectionActions) {
    val notice = detection.notice ?: return
    val text = when (notice) {
        DetectionNotice.LOCATION -> stringResource(Res.string.detect_notice_location)
        DetectionNotice.NOTIFICATIONS -> stringResource(Res.string.detect_notice_notifications)
        DetectionNotice.RESTART_NEEDS_TAP -> stringResource(Res.string.detect_notice_restart)
    }
    val warning = notice != DetectionNotice.RESTART_NEEDS_TAP
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NoteCard(
            if (warning) AppIcons.Warning else AppIcons.Info,
            text,
            if (warning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            if (warning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        )
        TextButton(onClick = { detection.fix(notice) }, modifier = Modifier.heightIn(min = Touch.Min)) {
            Text(stringResource(Res.string.detect_notice_fix))
        }
    }
}

/**
 * Your name and colour (#21): saved as you type. [pickPicture]: the platform's photo picker for
 * the optional picture for group rides; null hides "Choose picture".
 */
@Composable
fun EditProfilePage(store: ProfileStore, rides: RideScreenState, pickPicture: (suspend () -> RiderPicture?)? = null) {
    val p = store.data.profile
    SubPage(stringResource(Res.string.profile_edit), onBack = { rides.back() }) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            Avatar(p.name, p.color, 104.dp, picture = p.picture)
        }
        ProfilePictureSection(store, pickPicture)
        SectionLabel(stringResource(Res.string.profile_color))
        Text(
            stringResource(Res.string.profile_color_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            AvatarColors.forEachIndexed { i, c ->
                val selected = p.color == i
                val colorLabel = stringResource(Res.string.profile_color_option, i + 1, AvatarColors.size)
                Box(
                    Modifier
                        .size(Touch.Min)
                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        .padding(4.dp)
                        .background(c, CircleShape)
                        .semantics { contentDescription = colorLabel }
                        .selectable(selected = selected, role = Role.RadioButton) {
                            store.update { it.copy(profile = it.profile.copy(color = i)) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Icon(AppIcons.Check, contentDescription = null, tint = Color.White)
                }
            }
        }
        OutlinedTextField(
            value = p.name,
            onValueChange = { v -> store.update { it.copy(profile = it.profile.copy(name = v.take(40))) } },
            label = { Text(stringResource(Res.string.profile_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        RowGroup {
            NavRow(
                AppIcons.Moto,
                stringResource(Res.string.profile_your_bike),
                store.data.defaultBike?.name ?: stringResource(Res.string.garage_add),
                onClick = { rides.open(Dest.Garage) },
            )
        }
        Row(
            Modifier.padding(vertical = 8.dp).heightIn(min = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Text(stringResource(Res.string.profile_local), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
