package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.nav.OfflineVoiceActions
import io.github.nanunic9379.rideplan.nav.VoiceEngine
import io.github.nanunic9379.rideplan.nav.VoiceModel
import io.github.nanunic9379.rideplan.nav.VoiceModelError
import io.github.nanunic9379.rideplan.nav.VoiceModelState
import io.github.nanunic9379.rideplan.nav.VoiceModels
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.route_mobile_confirm
import io.github.nanunic9379.rideplan.resources.voice_model_bad_file
import io.github.nanunic9379.rideplan.resources.voice_model_cancel
import io.github.nanunic9379.rideplan.resources.voice_model_delete
import io.github.nanunic9379.rideplan.resources.voice_model_download
import io.github.nanunic9379.rideplan.resources.voice_model_failed
import io.github.nanunic9379.rideplan.resources.voice_model_installing
import io.github.nanunic9379.rideplan.resources.voice_model_mobile_ask
import io.github.nanunic9379.rideplan.resources.voice_model_no_space
import io.github.nanunic9379.rideplan.resources.voice_model_note
import io.github.nanunic9379.rideplan.resources.voice_model_prefer
import io.github.nanunic9379.rideplan.resources.voice_model_prefer_text
import io.github.nanunic9379.rideplan.resources.voice_model_progress
import io.github.nanunic9379.rideplan.resources.voice_models_title
import io.github.nanunic9379.rideplan.resources.voice_recognizer_model
import io.github.nanunic9379.rideplan.resources.voice_recognizer_none
import io.github.nanunic9379.rideplan.resources.voice_recognizer_phone
import io.github.nanunic9379.rideplan.resources.voice_recognizer_title
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * The recognizer behind the voice commands (#227) and the optional offline models: which one the
 * commands of the app language use now, and a row per language to download, cancel or delete its
 * model. Nothing is downloaded until the rider taps Download.
 */
@Composable
internal fun VoiceModelSection(
    voice: OfflineVoiceActions,
    appLanguage: String,
    preferModel: Boolean,
    onPreferModel: (Boolean) -> Unit,
) {
    val states = voice.states.value
    val own = VoiceModels.forLanguage(appLanguage)
    val ownInstalled = states[own.language] is VoiceModelState.Installed
    var askMobile by remember { mutableStateOf<VoiceModel?>(null) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(Res.string.voice_recognizer_title), style = MaterialTheme.typography.titleSmall)
        val ownName = voiceLanguageName(own.language)
        Text(
            when (VoiceModels.choose(voice.phoneRecognizer, ownInstalled, preferModel)) {
                VoiceEngine.PHONE -> stringResource(Res.string.voice_recognizer_phone)
                VoiceEngine.OFFLINE_MODEL -> stringResource(Res.string.voice_recognizer_model, ownName)
                VoiceEngine.NONE -> stringResource(Res.string.voice_recognizer_none, ownName)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (voice.phoneRecognizer && ownInstalled) {
        SwitchRow(null, stringResource(Res.string.voice_model_prefer), stringResource(Res.string.voice_model_prefer_text), preferModel, onChange = onPreferModel)
    }
    Text(
        stringResource(Res.string.voice_models_title),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        style = MaterialTheme.typography.titleSmall,
    )
    // The app language first: the model the rider most likely wants.
    val models = listOf(own) + VoiceModels.all.filter { it != own }
    models.forEach { model ->
        val state = states[model.language] ?: VoiceModelState.Missing
        val name = voiceLanguageName(model.language)
        val line = when (state) {
            is VoiceModelState.Installed -> sizeText(state.bytes)
            is VoiceModelState.Downloading -> stringResource(Res.string.voice_model_progress, sizeText(state.done), sizeText(state.total))
            VoiceModelState.Installing -> stringResource(Res.string.voice_model_installing)
            is VoiceModelState.Failed -> when (state.reason) {
                VoiceModelError.CHECKSUM -> stringResource(Res.string.voice_model_bad_file)
                VoiceModelError.SPACE -> stringResource(Res.string.voice_model_no_space)
                VoiceModelError.NETWORK -> stringResource(Res.string.voice_model_failed)
            }
            VoiceModelState.Missing -> sizeText(model.bytes)
        }
        NavRow(
            AppIcons.Mic,
            name,
            line,
            onClick = null,
            end = {
                when (state) {
                    is VoiceModelState.Installed -> IconButton(onClick = { voice.delete(model) }, modifier = Modifier.size(Touch.Min)) {
                        Icon(AppIcons.Delete, contentDescription = stringResource(Res.string.voice_model_delete, name))
                    }
                    is VoiceModelState.Downloading -> IconButton(onClick = { voice.cancel(model) }, modifier = Modifier.size(Touch.Min)) {
                        Icon(AppIcons.Close, contentDescription = stringResource(Res.string.voice_model_cancel, name))
                    }
                    VoiceModelState.Installing -> {}
                    else -> IconButton(
                        onClick = { if (voice.mustAskForMobile()) askMobile = model else voice.download(model) },
                        modifier = Modifier.size(Touch.Min),
                    ) {
                        Icon(AppIcons.Download, contentDescription = stringResource(Res.string.voice_model_download, name, sizeText(model.bytes)))
                    }
                }
            },
        )
        if (state is VoiceModelState.Downloading && state.total > 0) {
            LinearProgressIndicator(
                progress = { (state.done.toFloat() / state.total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 8.dp),
            )
        }
    }
    Text(
        stringResource(Res.string.voice_model_note),
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    askMobile?.let { model ->
        AlertDialog(
            onDismissRequest = { askMobile = null },
            title = { Text(voiceLanguageName(model.language)) },
            text = { Text(stringResource(Res.string.voice_model_mobile_ask, sizeText(model.bytes))) },
            confirmButton = {
                Button(onClick = { askMobile = null; voice.download(model) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(stringResource(Res.string.route_mobile_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { askMobile = null }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) } },
        )
    }
}

/** Each model's language written in that language, as in the language picker. */
private fun voiceLanguageName(language: String): String = languageName(language) ?: "English"
