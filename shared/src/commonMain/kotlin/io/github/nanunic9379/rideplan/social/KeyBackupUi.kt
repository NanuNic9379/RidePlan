package io.github.nanunic9379.rideplan.social

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import io.github.nanunic9379.rideplan.personal.GroupDivider
import io.github.nanunic9379.rideplan.personal.NavRow
import io.github.nanunic9379.rideplan.personal.NoteCard
import io.github.nanunic9379.rideplan.personal.RowGroup
import io.github.nanunic9379.rideplan.personal.SectionLabel
import io.github.nanunic9379.rideplan.personal.SubPage
import io.github.nanunic9379.rideplan.personal.SwitchRow
import io.github.nanunic9379.rideplan.resources.*
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The clipboard keeps the encrypted code this long, then it is cleared (#96). */
private const val CODE_CLIPBOARD_SECONDS = 60

/** The plain key stays on the clipboard for less time (#96). */
private const val PLAIN_CLIPBOARD_SECONDS = 30

/** What only the platform can do for the key backup (#96). */
class KeyBackupActions(
    /** Copies [text] as sensitive content and clears the clipboard after the given seconds if it still holds it. */
    val copy: (text: String, clearAfterSeconds: Int) -> Unit,
    /** The text on the clipboard, or null. */
    val paste: () -> String?,
    /** Opens the share sheet with [text]. */
    val share: (String) -> Unit,
    /** Hides the screen from screenshots and the recent-apps view while true. */
    val secureScreen: (Boolean) -> Unit,
)

/** Keeps the screen out of screenshots while a page with a key or code is open. */
@Composable
private fun SecureScreen(actions: KeyBackupActions?) {
    DisposableEffect(actions) {
        actions?.secureScreen?.invoke(true)
        onDispose { actions?.secureScreen?.invoke(false) }
    }
}

/** The "Save and move your identity" part of the Nostr settings (#96): the switch and the entries. */
@Composable
fun KeyBackupSection(nostr: NostrService, rides: RideScreenState) {
    if (!nostr.canCreateLocalKey) return
    val data = nostr.data
    SectionLabel(stringResource(Res.string.key_backup_section))
    RowGroup {
        SwitchRow(AppIcons.Shield, stringResource(Res.string.key_backup_switch), stringResource(Res.string.key_backup_switch_text), data.keyBackup) { nostr.setKeyBackup(it) }
        if (data.keyBackup) {
            if (nostr.hasLocalKey) {
                GroupDivider()
                NavRow(AppIcons.Upload, stringResource(Res.string.key_backup_save), stringResource(Res.string.key_backup_save_text), onClick = { rides.open(Dest.KeySave) })
            }
            GroupDivider()
            NavRow(AppIcons.Download, stringResource(Res.string.key_backup_restore), stringResource(Res.string.key_backup_restore_text), onClick = { rides.open(Dest.KeyRestore) })
            if (nostr.hasLocalKey) {
                GroupDivider()
                NavRow(AppIcons.Warning, stringResource(Res.string.key_backup_advanced), stringResource(Res.string.key_backup_advanced_text), onClick = { rides.open(Dest.KeyAdvanced) })
            }
        }
    }
    if (nostr.hasLocalKey) {
        Text(stringResource(Res.string.key_backup_loss), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StepLabel(step: Int, of: Int) {
    Text(stringResource(Res.string.key_step_of, step, of), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TechnicalDetails(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled && !busy, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min), shape = Radius.Control) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        else Text(text)
    }
}

@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit, danger: Boolean = false) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min),
        shape = Radius.Control,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
    ) { Text(text) }
}

@Composable
private fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    isError: Boolean = false,
    supporting: String? = null,
) {
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        supportingText = supporting?.let { { Text(it) } },
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            TextButton(onClick = { shown = !shown }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(if (shown) Res.string.key_hide else Res.string.key_show))
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConfirmBox(checked: Boolean, text: String, onChange: (Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Min).clickable(role = Role.Checkbox) { onChange(!checked) }.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

/** The monospace box that holds a code or key. */
@Composable
private fun CodeBox(text: String, error: Boolean = false) {
    val line = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, Radius.Control)
            .border(1.dp, line, Radius.Control)
            .padding(12.dp),
    ) {
        Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}

/** Four bars and a sentence: how good the password is. Never blocks, the length does. */
@Composable
private fun StrengthHint(password: String) {
    val score = PasswordStrength.score(password)
    val filled = score
    val color = when (score) {
        1 -> MaterialTheme.colorScheme.error
        2 -> Color(0xFFC77700)
        else -> MaterialTheme.colorScheme.primary
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 1..4) {
            Box(
                Modifier.weight(1f).height(5.dp)
                    .background(if (i <= filled) color else MaterialTheme.colorScheme.surfaceContainerHighest, Radius.Tag),
            )
        }
    }
    val text = when (score) {
        0 -> Res.string.key_strength_0
        1 -> Res.string.key_strength_1
        2 -> Res.string.key_strength_2
        3 -> Res.string.key_strength_3
        else -> Res.string.key_strength_4
    }
    Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Export (#96): choose a password, then the encrypted code as text to copy or share. */
@Composable
fun KeySavePage(nostr: NostrService, rides: RideScreenState, actions: KeyBackupActions?) {
    var code by remember { mutableStateOf<String?>(null) }
    SecureScreen(if (code != null) actions else null)
    if (code == null) {
        var password by remember { mutableStateOf("") }
        var repeat by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val mismatch = repeat.isNotEmpty() && repeat != password
        val ready = password.length >= PasswordStrength.MIN_LENGTH && repeat == password
        SubPage(stringResource(Res.string.key_save_title), onBack = { rides.back() }) {
            StepLabel(1, 2)
            Text(stringResource(Res.string.key_save_intro), style = MaterialTheme.typography.bodyMedium)
            PasswordField(password, { password = it; failed = false }, stringResource(Res.string.key_password))
            StrengthHint(password)
            PasswordField(
                repeat,
                { repeat = it },
                stringResource(Res.string.key_password_repeat),
                isError = mismatch,
                supporting = if (mismatch) stringResource(Res.string.key_password_mismatch) else null,
            )
            NoteCard(
                AppIcons.Warning,
                stringResource(Res.string.key_password_warn),
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer,
                title = stringResource(Res.string.key_password_warn_title),
            )
            TechnicalDetails(stringResource(Res.string.key_save_details))
            if (failed) Text(stringResource(Res.string.key_save_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            if (busy) Text(stringResource(Res.string.key_save_working), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PrimaryButton(stringResource(Res.string.key_save_create), enabled = ready, busy = busy) {
                busy = true
                failed = false
                scope.launch {
                    val made = nostr.exportEncryptedKey(password)
                    busy = false
                    if (made == null) failed = true else code = made
                    password = ""
                    repeat = ""
                }
            }
        }
    } else {
        val text = code.orEmpty()
        var copied by remember { mutableStateOf(false) }
        SubPage(stringResource(Res.string.key_code_title), onBack = { rides.back() }) {
            StepLabel(2, 2)
            CodeBox(text)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (actions != null) {
                    Button(
                        onClick = {
                            actions.copy(text, CODE_CLIPBOARD_SECONDS)
                            copied = true
                        },
                        modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                        shape = Radius.Control,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    ) { Text(stringResource(if (copied) Res.string.key_code_copied else Res.string.key_code_copy)) }
                    Button(
                        onClick = { actions.share(text) },
                        modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                        shape = Radius.Control,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    ) { Text(stringResource(Res.string.key_code_share)) }
                }
            }
            NoteCard(
                AppIcons.Lock,
                stringResource(Res.string.key_code_safe),
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
                title = stringResource(Res.string.key_code_safe_title),
            )
            Text(stringResource(Res.string.key_code_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TechnicalDetails(stringResource(Res.string.key_code_details))
            PrimaryButton(stringResource(Res.string.key_code_done)) { rides.back() }
        }
    }
}

/** The key without protection (#96): a red warning, a box to tick, hold to show. No Share, no QR. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeyAdvancedPage(nostr: NostrService, rides: RideScreenState, actions: KeyBackupActions?) {
    SecureScreen(actions)
    var understood by remember { mutableStateOf(false) }
    var plain by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { plain = null } }
    SubPage(stringResource(Res.string.key_backup_advanced), onBack = { rides.back() }) {
        NoteCard(
            AppIcons.Warning,
            stringResource(Res.string.key_adv_danger),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            title = stringResource(Res.string.key_adv_danger_title),
        )
        Text(stringResource(Res.string.key_adv_why), style = MaterialTheme.typography.bodyMedium)
        ConfirmBox(understood, stringResource(Res.string.key_adv_check)) {
            understood = it
            if (!it) plain = null
        }
        CodeBox(plain ?: "nsec1" + "•".repeat(40), error = true)
        val shown = plain
        if (shown == null) {
            // Hold to show: a tap alone does nothing, so a stray touch cannot reveal the key.
            val holdLabel = stringResource(Res.string.key_adv_hold)
            Box(
                Modifier.fillMaxWidth().heightIn(min = Touch.Min)
                    .border(1.dp, if (understood) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant, Radius.Control)
                    .combinedClickable(
                        enabled = understood,
                        role = Role.Button,
                        onClickLabel = null,
                        onLongClickLabel = holdLabel,
                        onLongClick = { plain = nostr.exportPlainKey() },
                        onClick = {},
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(holdLabel, color = if (understood) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (actions != null) {
                    Button(
                        onClick = {
                            actions.copy(shown, PLAIN_CLIPBOARD_SECONDS)
                            copied = true
                        },
                        modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                        shape = Radius.Control,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    ) { Text(stringResource(if (copied) Res.string.key_code_copied else Res.string.key_code_copy)) }
                }
                OutlinedButton(
                    onClick = { plain = null; copied = false },
                    modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.key_adv_hide)) }
            }
        }
        Text(stringResource(Res.string.key_adv_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TechnicalDetails(stringResource(Res.string.key_adv_details))
        SecondaryButton(stringResource(Res.string.key_adv_back), onClick = { rides.back() })
    }
}

/** Import (#96): paste the code, enter the password, check which identity it is, then replace. */
@Composable
fun KeyRestorePage(nostr: NostrService, rides: RideScreenState, actions: KeyBackupActions?) {
    SecureScreen(actions)
    var step by remember { mutableStateOf(1) }
    var text by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var heavy by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<NostrService.PendingRestore?>(null) }
    var understood by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { pending?.discard() } }
    val valid = Nip49.looksValid(text)
    // Shown once the text is long enough to be a whole code, not while it is being typed.
    val damaged = text.isNotBlank() && !valid && text.length > 25
    val isNsec = Nip49.looksLikeNsec(text)

    SubPage(stringResource(Res.string.key_restore_title), onBack = { if (step == 1 || busy) rides.back() else step -= 1 }) {
        StepLabel(step, 3)
        when (step) {
            1 -> {
                Text(stringResource(Res.string.key_restore_intro), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(if (damaged) Res.string.key_restore_invalid_label else Res.string.key_restore_code)) },
                    isError = damaged,
                    minLines = 4,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (actions != null) {
                    TextButton(onClick = { actions.paste()?.let { text = it } }, modifier = Modifier.heightIn(min = Touch.Min)) {
                        Text(stringResource(Res.string.key_restore_paste))
                    }
                }
                if (damaged) {
                    NoteCard(
                        AppIcons.Warning,
                        stringResource(Res.string.key_restore_invalid),
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer,
                        title = stringResource(Res.string.key_restore_invalid_title),
                    )
                    Text(stringResource(Res.string.key_restore_invalid_hint), style = MaterialTheme.typography.bodyMedium)
                    if (isNsec) Text(stringResource(Res.string.key_restore_nsec), style = MaterialTheme.typography.bodyMedium)
                } else {
                    NoteCard(
                        AppIcons.Person,
                        stringResource(Res.string.key_restore_nocode),
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer,
                        title = stringResource(Res.string.key_restore_nocode_title),
                    )
                }
                TechnicalDetails(stringResource(Res.string.key_restore_details))
                PrimaryButton(stringResource(Res.string.key_restore_continue), enabled = valid) {
                    wrong = false
                    heavy = false
                    password = ""
                    step = 2
                }
            }
            2 -> {
                Text(stringResource(Res.string.key_restore_valid), style = MaterialTheme.typography.bodyMedium)
                PasswordField(
                    password,
                    { password = it; wrong = false },
                    stringResource(if (wrong) Res.string.key_restore_wrong else Res.string.key_password),
                    isError = wrong,
                    supporting = if (wrong) stringResource(Res.string.key_restore_wrong_hint) else null,
                )
                if (busy) Text(stringResource(Res.string.key_restore_opening), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (heavy) Text(stringResource(Res.string.key_restore_heavy), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (wrong) {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(Res.string.key_restore_lost), style = MaterialTheme.typography.bodyMedium)
                            if (!nostr.hasLocalKey && nostr.data.signer == null) {
                                var failed by remember { mutableStateOf(false) }
                                SecondaryButton(stringResource(Res.string.key_restore_new_key), onClick = {
                                    scope.launch { if (nostr.createLocalKey()) rides.back() else failed = true }
                                })
                                if (failed) Text(stringResource(Res.string.nostr_local_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                PrimaryButton(stringResource(if (wrong) Res.string.key_restore_retry else Res.string.key_restore_open), enabled = password.isNotEmpty(), busy = busy) {
                    busy = true
                    wrong = false
                    heavy = false
                    scope.launch {
                        when (val out = nostr.openKeyBackup(text, password)) {
                            is NostrService.RestoreOutcome.Ready -> {
                                pending = out.pending
                                understood = false
                                step = 3
                            }
                            NostrService.RestoreOutcome.WrongPassword -> wrong = true
                            NostrService.RestoreOutcome.Invalid -> step = 1
                            NostrService.RestoreOutcome.TooHeavy -> heavy = true
                        }
                        busy = false
                        password = ""
                    }
                }
            }
            else -> {
                val found = pending ?: return@SubPage
                var name by remember(found) { mutableStateOf<String?>(null) }
                var looking by remember(found) { mutableStateOf(true) }
                LaunchedEffect(found) {
                    name = nostr.profileNameOf(found.pubkey)
                    looking = false
                }
                val current = nostr.data.signer
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val nickname = name
                        if (nickname != null) Text(nickname, style = MaterialTheme.typography.titleMedium)
                        Text(shortKey(found.npub), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(if (looking) Res.string.key_confirm_looking else if (nickname != null) Res.string.key_confirm_note else Res.string.key_confirm_note_no_name),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (current != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(stringResource(Res.string.key_confirm_now), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(shortKey(current.npub), style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        Card(
                            Modifier.weight(1f).border(1.dp, MaterialTheme.colorScheme.primary, Radius.Card),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(stringResource(Res.string.key_confirm_after), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(shortKey(found.npub), style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                    NoteCard(
                        AppIcons.Warning,
                        stringResource(if (current.isLocal) Res.string.key_confirm_replace else Res.string.key_confirm_replace_signer),
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.onSecondaryContainer,
                        title = stringResource(Res.string.key_confirm_replace_title),
                    )
                    ConfirmBox(understood, stringResource(Res.string.key_confirm_check)) { understood = it }
                }
                PrimaryButton(stringResource(Res.string.key_confirm_go), enabled = current == null || understood) {
                    if (nostr.restoreKey(found)) {
                        pending = null
                        nostr.restoredNotice = found.npub
                        rides.back()
                    }
                }
                SecondaryButton(stringResource(Res.string.route_cancel), onClick = { found.discard(); pending = null; rides.back() })
            }
        }
    }
}

/** The confirmation shown on the Nostr settings after a restore (#96). */
@Composable
fun KeyRestoredNotice(nostr: NostrService) {
    val npub = nostr.restoredNotice ?: return
    DisposableEffect(Unit) { onDispose { nostr.restoredNotice = null } }
    NoteCard(
        AppIcons.Check,
        stringResource(Res.string.key_restored_old),
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer,
        title = stringResource(Res.string.key_restored, shortKey(npub)),
    )
}
