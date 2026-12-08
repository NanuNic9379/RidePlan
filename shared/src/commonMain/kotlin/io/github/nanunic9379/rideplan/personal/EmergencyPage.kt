package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.EmergencyContact
import io.github.nanunic9379.rideplan.profile.EmergencyMode
import io.github.nanunic9379.rideplan.profile.EmergencySettings
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.normalizePhone
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.detect_crash_consent_text
import io.github.nanunic9379.rideplan.resources.detect_crash_consent_title
import io.github.nanunic9379.rideplan.resources.detect_crash_needs_alert
import io.github.nanunic9379.rideplan.resources.detect_crash_start
import io.github.nanunic9379.rideplan.resources.detect_crash_text
import io.github.nanunic9379.rideplan.resources.detect_crash_title
import io.github.nanunic9379.rideplan.resources.emergency_action
import io.github.nanunic9379.rideplan.resources.emergency_add
import io.github.nanunic9379.rideplan.resources.emergency_add_by_hand
import io.github.nanunic9379.rideplan.resources.emergency_add_from_contacts
import io.github.nanunic9379.rideplan.resources.emergency_cancel
import io.github.nanunic9379.rideplan.resources.emergency_contacts
import io.github.nanunic9379.rideplan.resources.emergency_countdown
import io.github.nanunic9379.rideplan.resources.emergency_disclaimer
import io.github.nanunic9379.rideplan.resources.emergency_intro
import io.github.nanunic9379.rideplan.resources.emergency_mode_both
import io.github.nanunic9379.rideplan.resources.emergency_mode_call
import io.github.nanunic9379.rideplan.resources.emergency_mode_sms
import io.github.nanunic9379.rideplan.resources.emergency_move_up
import io.github.nanunic9379.rideplan.resources.emergency_name
import io.github.nanunic9379.rideplan.resources.emergency_no_contacts
import io.github.nanunic9379.rideplan.resources.emergency_note
import io.github.nanunic9379.rideplan.resources.emergency_note_hint
import io.github.nanunic9379.rideplan.resources.emergency_note_text
import io.github.nanunic9379.rideplan.resources.emergency_permissions_denied
import io.github.nanunic9379.rideplan.resources.emergency_phone
import io.github.nanunic9379.rideplan.resources.emergency_phone_invalid
import io.github.nanunic9379.rideplan.resources.emergency_privacy
import io.github.nanunic9379.rideplan.resources.emergency_remove
import io.github.nanunic9379.rideplan.resources.emergency_seconds
import io.github.nanunic9379.rideplan.resources.emergency_title
import io.github.nanunic9379.rideplan.resources.emergency_toggle
import io.github.nanunic9379.rideplan.resources.emergency_toggle_text
import io.github.nanunic9379.rideplan.resources.emergency_unavailable
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Crash alert (#229, #310): the contacts to warn, what to do and how long to wait. Off until the
 * rider turns it on; the permissions are asked only then.
 */
@Composable
fun EmergencyPage(store: ProfileStore, rides: RideScreenState, access: EmergencyAccess?, detection: RideDetectionActions? = null) {
    val e = store.data.settings.emergency
    fun update(f: (EmergencySettings) -> EmergencySettings) =
        store.update { it.copy(settings = it.settings.copy(emergency = f(it.settings.emergency))) }
    val scope = rememberCoroutineScope()
    var denied by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var crashConsentOpen by remember { mutableStateOf(false) }
    // The background crash watch (#391) follows the alert: off with it, back with it.
    LaunchedEffect(e.active) { detection?.settingsChanged() }
    SubPage(stringResource(Res.string.emergency_title), onBack = { rides.back() }) {
        if (access == null) {
            NoteCard(AppIcons.Info, stringResource(Res.string.emergency_unavailable), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
            return@SubPage
        }
        Text(stringResource(Res.string.emergency_intro), style = MaterialTheme.typography.bodyLarge)
        RowGroup {
            SwitchRow(
                AppIcons.Phone,
                stringResource(Res.string.emergency_toggle),
                stringResource(Res.string.emergency_toggle_text),
                checked = e.enabled && e.contacts.isNotEmpty(),
                enabled = e.contacts.isNotEmpty(),
            ) { on ->
                if (!on) update { it.copy(enabled = false) }
                else scope.launch {
                    val ok = access.request()
                    denied = !ok
                    if (ok) update { it.copy(enabled = true) }
                }
            }
        }
        if (e.contacts.isEmpty()) Hint(stringResource(Res.string.emergency_no_contacts))
        if (denied) Hint(stringResource(Res.string.emergency_permissions_denied))
        if (detection != null) {
            // Its own setting (#391): always on in the background when enabled, not tied to navigation.
            RowGroup {
                SwitchRow(
                    AppIcons.Shield,
                    stringResource(Res.string.detect_crash_title),
                    stringResource(if (e.active) Res.string.detect_crash_text else Res.string.detect_crash_needs_alert),
                    checked = detection.crashActive && e.active,
                    enabled = e.active,
                ) { on -> if (on) crashConsentOpen = true else detection.setCrashDetection(false) }
            }
            if (detection.crashActive && e.active) DetectionNoticeCard(detection)
        }
        NoteCard(AppIcons.Warning, stringResource(Res.string.emergency_disclaimer), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)

        SectionLabel(stringResource(Res.string.emergency_contacts))
        if (e.contacts.isNotEmpty()) RowGroup {
            e.contacts.forEachIndexed { i, c ->
                if (i > 0) GroupDivider()
                NavRow(AppIcons.Person, c.name.ifBlank { c.phone }, c.phone.takeIf { c.name.isNotBlank() }, onClick = null, end = {
                    Row {
                        if (i > 0) IconButton(onClick = { update { it.copy(contacts = it.contacts.moved(i, i - 1)) } }, Modifier.size(Touch.Min)) {
                            Icon(AppIcons.Chevron, stringResource(Res.string.emergency_move_up, c.name.ifBlank { c.phone }), Modifier.rotate(-90f))
                        }
                        IconButton(onClick = { update { it.copy(contacts = it.contacts.filterIndexed { j, _ -> j != i }) } }, Modifier.size(Touch.Min)) {
                            Icon(AppIcons.Close, stringResource(Res.string.emergency_remove, c.name.ifBlank { c.phone }))
                        }
                    }
                })
            }
        }
        if (e.contacts.size < EmergencySettings.MAX_CONTACTS) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            val c = access.pickContact() ?: return@launch
                            val phone = normalizePhone(c.phone) ?: return@launch
                            update { s -> if (s.contacts.any { it.phone == phone }) s else s.copy(contacts = (s.contacts + c.copy(phone = phone)).take(EmergencySettings.MAX_CONTACTS)) }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.emergency_add_from_contacts)) }
                FilledTonalButton(onClick = { typing = true }, Modifier.weight(1f).heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.emergency_add_by_hand))
                }
            }
        }

        SectionLabel(stringResource(Res.string.emergency_action))
        val modes = listOf(EmergencyMode.SMS_AND_CALL, EmergencyMode.SMS, EmergencyMode.CALL)
        ChoiceGrid(
            listOf(stringResource(Res.string.emergency_mode_both), stringResource(Res.string.emergency_mode_sms), stringResource(Res.string.emergency_mode_call)),
            modes.indexOf(e.mode),
        ) { i -> update { it.copy(mode = modes[i]) } }

        SectionLabel(stringResource(Res.string.emergency_countdown))
        ChoiceGrid(
            EmergencySettings.COUNTDOWNS.map { stringResource(Res.string.emergency_seconds, it) },
            EmergencySettings.COUNTDOWNS.indexOf(e.countdownS).takeIf { it >= 0 } ?: 1,
        ) { i -> update { it.copy(countdownS = EmergencySettings.COUNTDOWNS[i]) } }

        SectionLabel(stringResource(Res.string.emergency_note))
        OutlinedTextField(
            value = e.medicalNote,
            onValueChange = { v -> update { it.copy(medicalNote = v.take(EmergencySettings.MAX_NOTE)) } },
            placeholder = { Text(stringResource(Res.string.emergency_note_hint)) },
            supportingText = { Text(stringResource(Res.string.emergency_note_text)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Hint(stringResource(Res.string.emergency_privacy))
    }
    if (crashConsentOpen && detection != null) AlertDialog(
        onDismissRequest = { crashConsentOpen = false },
        title = { Text(stringResource(Res.string.detect_crash_consent_title)) },
        text = { Text(stringResource(Res.string.detect_crash_consent_text)) },
        confirmButton = {
            TextButton(onClick = { crashConsentOpen = false; detection.setCrashDetection(true) }, Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.detect_crash_start))
            }
        },
        dismissButton = {
            TextButton(onClick = { crashConsentOpen = false }, Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.emergency_cancel)) }
        },
    )
    if (typing) TypeContactDialog(
        onAdd = { c -> update { s -> if (s.contacts.any { it.phone == c.phone }) s else s.copy(contacts = (s.contacts + c).take(EmergencySettings.MAX_CONTACTS)) }; typing = false },
        onDismiss = { typing = false },
    )
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().also { it.add(to, it.removeAt(from)) }

@Composable
private fun TypeContactDialog(onAdd: (EmergencyContact) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val normalized = normalizePhone(phone)
    val invalid = phone.isNotBlank() && normalized == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.emergency_add_by_hand)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(Res.string.emergency_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    phone, { phone = it.take(24) },
                    label = { Text(stringResource(Res.string.emergency_phone)) },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) ({ Text(stringResource(Res.string.emergency_phone_invalid)) }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { normalized?.let { onAdd(EmergencyContact(name.trim(), it)) } },
                enabled = normalized != null,
                modifier = Modifier.heightIn(min = Touch.Min),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.emergency_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.emergency_cancel)) }
        },
    )
}
