package io.github.nanunic9379.rideplan.nav

import androidx.compose.runtime.Stable
import androidx.compose.runtime.State

/**
 * An offline speech model for the voice commands (#227): a small Vosk model (Apache-2.0) for phones
 * without Android's on-device recognizer, such as de-Googled ones. Downloaded only when the rider
 * taps Download, from [VoiceModels.BASE_URL], and used only when its SHA-256 is [sha256].
 */
data class VoiceModel(
    /** App language code: "en", "it", "de", "es", "fr". */
    val language: String,
    /** Name of the zip and of its single top folder, e.g. "vosk-model-small-it-0.22". */
    val name: String,
    /** Size of the zip. */
    val bytes: Long,
    /** SHA-256 of the zip, lower-case hex. */
    val sha256: String,
) {
    val url: String get() = VoiceModels.BASE_URL + name + ".zip"
}

/** The pinned models and the pure rules around them: checksum, unzip paths, resume, which recognizer. */
object VoiceModels {
    /** The Vosk project's own server (Alpha Cephei); the zips are verified against [VoiceModel.sha256]. */
    const val BASE_URL = "https://alphacephei.com/vosk/models/"

    /**
     * Sizes and SHA-256 measured on the published zips (2026-12). The MD5 in the project's own
     * model-list.json matched each of them. A new model version means a new entry here.
     */
    val all: List<VoiceModel> = listOf(
        VoiceModel("en", "vosk-model-small-en-us-0.15", 41_205_931, "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"),
        VoiceModel("it", "vosk-model-small-it-0.22", 49_665_141, "9ec65e75861d1c6c2e457cccd932705340dcdf233f5b239f00733b4de0bf3267"),
        VoiceModel("de", "vosk-model-small-de-0.15", 46_499_967, "b7e53c90b1f0a38456f4cd62b366ecd58803cd97cd42b06438e2c131713d5e43"),
        VoiceModel("es", "vosk-model-small-es-0.42", 39_817_833, "09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f"),
        VoiceModel("fr", "vosk-model-small-fr-0.22", 42_233_323, "cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad"),
    )

    /** The model that understands the commands of an app language (English for a language the app lacks). */
    fun forLanguage(language: String): VoiceModel {
        val lang = VoiceCommands.modelLanguage(language)
        return all.first { it.language == lang }
    }

    /** The digest of the downloaded file is the pinned one (hex, any case). */
    fun checksumMatches(model: VoiceModel, actualHex: String): Boolean =
        actualHex.length == 64 && actualHex.equals(model.sha256, ignoreCase = true)

    /**
     * Where a zip entry goes inside the model folder: the path without the model's top folder, or
     * null when it must be skipped (the top folder itself, another folder, an absolute path or a
     * `..` that would write outside the folder).
     */
    fun entryPath(model: VoiceModel, entry: String): String? {
        val clean = entry.replace('\\', '/')
        val prefix = model.name + "/"
        if (!clean.startsWith(prefix)) return null
        val rest = clean.removePrefix(prefix).trimEnd('/')
        if (rest.isEmpty() || rest.startsWith("/")) return null
        if (rest.split('/').any { it.isEmpty() || it == "." || it == ".." }) return null
        return rest
    }

    /** Byte to ask the server from, after an interrupted download left [partBytes] on the phone. */
    fun resumeFrom(model: VoiceModel, partBytes: Long): Long =
        if (partBytes in 1 until model.bytes) partBytes else 0L

    /**
     * Which recognizer a command uses: the phone's own when there is one (unless the rider chose the
     * model and it is installed), the offline model of the app language otherwise, else none.
     */
    fun choose(phoneAvailable: Boolean, modelInstalled: Boolean, preferModel: Boolean): VoiceEngine = when {
        modelInstalled && (preferModel || !phoneAvailable) -> VoiceEngine.OFFLINE_MODEL
        phoneAvailable -> VoiceEngine.PHONE
        else -> VoiceEngine.NONE
    }
}

enum class VoiceEngine { PHONE, OFFLINE_MODEL, NONE }

/** Where one model is on this phone. */
sealed interface VoiceModelState {
    data object Missing : VoiceModelState
    /** [done] of [total] bytes on the phone; a cancelled download resumes from there. */
    data class Downloading(val done: Long, val total: Long) : VoiceModelState
    /** Checking the SHA-256 and unpacking. */
    data object Installing : VoiceModelState
    data class Installed(val bytes: Long) : VoiceModelState
    data class Failed(val reason: VoiceModelError) : VoiceModelState
}

enum class VoiceModelError { NETWORK, CHECKSUM, SPACE }

/** The offline speech models in Settings (#227); null where the platform has none. */
@Stable
class OfflineVoiceActions(
    /** The phone has Android's on-device recognizer. */
    val phoneRecognizer: Boolean,
    /** State of every model, by language. */
    val states: State<Map<String, VoiceModelState>>,
    /** Starts or resumes a download; only on the rider's tap. */
    val download: (VoiceModel) -> Unit,
    /** Stops a download and keeps the part for later. */
    val cancel: (VoiceModel) -> Unit,
    /** Removes the model and any part of it. */
    val delete: (VoiceModel) -> Unit,
    /** "Download only on Wi-Fi" is on and the phone is on a metered network: ask first. */
    val mustAskForMobile: () -> Boolean = { false },
)
