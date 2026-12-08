package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.BackupNotice
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.backup_password
import io.github.nanunic9379.rideplan.resources.backup_password_mismatch
import io.github.nanunic9379.rideplan.resources.backup_password_repeat
import io.github.nanunic9379.rideplan.resources.backup_password_warning
import io.github.nanunic9379.rideplan.resources.backup_protect
import io.github.nanunic9379.rideplan.resources.backup_protect_text
import io.github.nanunic9379.rideplan.resources.backup_save
import io.github.nanunic9379.rideplan.resources.backup_unlock_action
import io.github.nanunic9379.rideplan.resources.backup_unlock_text
import io.github.nanunic9379.rideplan.resources.backup_unlock_title
import io.github.nanunic9379.rideplan.resources.backup_wrong_password
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The shortest password for a backup (#174). */
internal const val MIN_BACKUP_PASSWORD = 8

/**
 * Before saving a backup (#174): with the switch off (the default) the copy is plain, as before;
 * on, it asks for a password twice and says that a lost password means a lost backup.
 */
@Composable
fun BackupSaveDialog(onDismiss: () -> Unit, onSave: (password: String?) -> Unit) {
    var protect by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val mismatch = repeat.isNotEmpty() && repeat != password
    val ready = !protect || (password.length >= MIN_BACKUP_PASSWORD && repeat == password)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.backup_save)) },
        text = {
            Column {
                SwitchRow(null, stringResource(Res.string.backup_protect), stringResource(Res.string.backup_protect_text), protect) { protect = it }
                if (protect) {
                    Text(
                        stringResource(Res.string.backup_password_warning),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(Res.string.backup_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = repeat,
                        onValueChange = { repeat = it },
                        label = { Text(stringResource(Res.string.backup_password_repeat)) },
                        singleLine = true,
                        isError = mismatch,
                        supportingText = if (mismatch) ({ Text(stringResource(Res.string.backup_password_mismatch)) }) else null,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(password.takeIf { protect }) },
                enabled = ready,
                modifier = Modifier.heightIn(min = Touch.Min),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.backup_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) } },
    )
}

/** An encrypted backup was picked (#174): asks for its password; a wrong one is said and can be retyped. */
@Composable
fun BackupPasswordDialog(store: ProfileStore) {
    val text = store.passwordNeeded ?: return
    var password by remember(text) { mutableStateOf("") }
    var wrong by remember(text) { mutableStateOf(false) }
    var busy by remember(text) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) store.passwordNeeded = null },
        title = { Text(stringResource(Res.string.backup_unlock_title)) },
        text = {
            Column {
                Text(stringResource(Res.string.backup_unlock_text), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; wrong = false },
                    label = { Text(stringResource(Res.string.backup_password)) },
                    singleLine = true,
                    isError = wrong,
                    supportingText = if (wrong) ({ Text(stringResource(Res.string.backup_wrong_password)) }) else null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    scope.launch {
                        // Deriving the key takes a moment on purpose: off the main thread.
                        val notice = withContext(Dispatchers.Default) { store.restoreFile(text, password) }
                        busy = false
                        if (notice == BackupNotice.WrongPassword) wrong = true else store.backupNotice = notice
                    }
                },
                enabled = password.isNotEmpty() && !busy,
                modifier = Modifier.heightIn(min = Touch.Min),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.backup_unlock_action)) }
        },
        dismissButton = {
            TextButton(onClick = { store.passwordNeeded = null }, enabled = !busy, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.route_cancel))
            }
        },
    )
}
