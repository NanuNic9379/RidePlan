package io.github.nanunic9379.rideplan

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.nav.VoiceCommands
import io.github.nanunic9379.rideplan.nav.VoiceEngine
import io.github.nanunic9379.rideplan.nav.VoiceInput
import io.github.nanunic9379.rideplan.nav.VoiceModels
import io.github.nanunic9379.rideplan.nav.VoiceResult

/**
 * Voice commands (#227): speech recognition that runs on the phone. Android's on-device recognizer
 * (Android 12+, with the offline speech pack installed) when there is one; otherwise, or when the
 * rider chose it, the offline Vosk model of the app language downloaded in Settings ([VoskModels]).
 * There is never a fallback to an online recognizer, so no audio is ever sent to a server. The
 * microphone opens when the rider taps the button and closes at the first result, error or [cancel].
 *
 * With a Bluetooth intercom or headset connected, its microphone is used: the phone sits in a
 * pocket or a tank bag and cannot hear the rider inside the helmet. The headset becomes the
 * communication device ([AudioManager.setCommunicationDevice], no permission needed), which opens
 * the Bluetooth voice link (SCO, or LE Audio); Android then takes voice-recognition input from the
 * headset microphone. The choice is cleared at once after the command, so music goes back to
 * normal quality. While listening RidePlan holds exclusive audio focus: music pauses and resumes.
 *
 * @param askPermission asks for RECORD_AUDIO and reports whether it was granted.
 * @param preferModel the rider chose the offline model also where the phone has its own recognizer.
 */
internal class AndroidVoiceInput(
    private val activity: Activity,
    private val preferModel: () -> Boolean = { false },
    private val askPermission: ((Boolean) -> Unit) -> Unit,
) : VoiceInput {
    private var recognizer: SpeechRecognizer? = null
    private var vosk: VoskListening? = null
    private val audio by lazy { activity.getSystemService(AudioManager::class.java) }
    private val main = Handler(Looper.getMainLooper())
    /** Each [listen] gets a number: a late callback of an older one does nothing. */
    private var attempt = 0
    /** RidePlan chose the headset as communication device, and must clear it. */
    private var routed = false
    private var routeListener: Any? = null
    private var routeTimeout: Runnable? = null
    private var focus: AudioFocusRequest? = null

    override fun listen(language: String, onResult: (VoiceResult) -> Unit) {
        cancel()
        val engine = VoiceModels.choose(phoneAvailable(activity), VoskModels.installedDir(language) != null, preferModel())
        if (engine == VoiceEngine.NONE) {
            onResult(VoiceResult.LanguageMissing)
            return
        }
        val id = attempt
        val start = { if (id == attempt) prepare(language, engine, onResult) }
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else askPermission { granted -> if (granted) start() else onResult(VoiceResult.PermissionDenied) }
    }

    /** Pauses the music and, with an intercom connected, waits for its microphone before listening. */
    private fun prepare(language: String, engine: VoiceEngine, onResult: (VoiceResult) -> Unit) {
        holdFocus()
        val id = attempt
        var started = false
        // Called by the route change or by the timeout, whichever comes first.
        val go = {
            if (!started && id == attempt) {
                started = true
                stopWaitingForRoute()
                if (engine == VoiceEngine.OFFLINE_MODEL) startModel(language, onResult) else start(language, onResult)
            }
        }
        // Before Android 12 there is no communication device to choose: the phone's microphone.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !routeToHeadset(go)) go()
    }

    /**
     * Makes the headset the communication device; [ready] runs once its microphone is in use, or
     * after [ROUTE_WAIT_MS] (then the phone's own microphone is used). False when there is no
     * headset, or it is already in use: nothing to wait for.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun routeToHeadset(ready: () -> Unit): Boolean {
        val manager = audio ?: return false
        val headset = runCatching { manager.availableCommunicationDevices }.getOrNull()
            ?.firstOrNull { it.type in HEADSETS } ?: return false
        if (manager.communicationDevice?.id == headset.id) return false
        val listener = AudioManager.OnCommunicationDeviceChangedListener { device ->
            if (device?.id == headset.id) ready()
        }
        runCatching { manager.addOnCommunicationDeviceChangedListener(activity.mainExecutor, listener) }
        routeListener = listener
        if (!runCatching { manager.setCommunicationDevice(headset) }.getOrDefault(false)) {
            stopWaitingForRoute()
            return false
        }
        routed = true
        val timeout = Runnable { ready() }
        routeTimeout = timeout
        main.postDelayed(timeout, ROUTE_WAIT_MS)
        return true
    }

    private fun stopWaitingForRoute() {
        routeTimeout?.let(main::removeCallbacks)
        routeTimeout = null
        val listener = routeListener ?: return
        routeListener = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audio?.removeOnCommunicationDeviceChangedListener(listener as AudioManager.OnCommunicationDeviceChangedListener) }
        }
    }

    private fun holdFocus() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || focus != null) return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .build()
        if (runCatching { audio?.requestAudioFocus(request) }.getOrNull() == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = request
    }

    /** Gives the headset back to the music and the music its focus. */
    private fun releaseAudio() {
        stopWaitingForRoute()
        if (routed) {
            routed = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching { audio?.clearCommunicationDevice() }
        }
        val request = focus ?: return
        focus = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) runCatching { audio?.abandonAudioFocusRequest(request) }
    }

    /** The offline Vosk model: the same microphone routing, the command phrases as its grammar. */
    private fun startModel(language: String, onResult: (VoiceResult) -> Unit) {
        val dir = VoskModels.installedDir(language)
        if (dir == null) {
            releaseAudio()
            onResult(VoiceResult.LanguageMissing)
            return
        }
        val device = if (routed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching { audio?.communicationDevice }.getOrNull() else null
        lateinit var listening: VoskListening
        listening = VoskListening(dir, VoiceCommands.grammarJson(language), device) { result ->
            main.post {
                if (vosk !== listening) return@post
                vosk = null
                // The answer is spoken right after: the music and the headset are free again first.
                releaseAudio()
                onResult(result)
            }
        }
        vosk = listening
        listening.start()
    }

    private fun start(language: String, onResult: (VoiceResult) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val speech = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(activity) }.getOrNull()
        if (speech == null) {
            releaseAudio()
            onResult(VoiceResult.LanguageMissing)
            return
        }
        recognizer = speech
        var done = false
        fun finish(result: VoiceResult) {
            if (done) return
            done = true
            if (recognizer === speech) {
                recognizer = null
                // The answer is spoken right after: the music and the headset are free again first.
                releaseAudio()
            }
            runCatching { speech.destroy() }
            onResult(result)
        }
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                finish(if (heard.isNullOrEmpty()) VoiceResult.NoSpeech else VoiceResult.Heard(heard))
            }

            override fun onError(error: Int) = finish(
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceResult.PermissionDenied
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> VoiceResult.LanguageMissing
                    else -> VoiceResult.NoSpeech
                },
            )

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { speech.startListening(intent) }.onFailure { finish(VoiceResult.NoSpeech) }
    }

    override fun cancel() {
        attempt++
        releaseAudio()
        vosk?.cancel()
        vosk = null
        val speech = recognizer ?: return
        recognizer = null
        runCatching { speech.cancel() }
        runCatching { speech.destroy() }
    }

    companion object {
        /** How long to wait for the intercom microphone; Bluetooth usually needs well under a second. */
        private const val ROUTE_WAIT_MS = 2_500L

        /** Bluetooth headsets and intercoms with a microphone: classic hands-free (SCO) and LE Audio. */
        private val HEADSETS = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET)

        /** Android 12+ with an on-device recognizer; an online-only recognizer does not count. */
        fun phoneAvailable(context: android.content.Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        /** Some recognizer can work: the phone's own, or a downloaded offline model. */
        fun available(context: android.content.Context): Boolean = phoneAvailable(context) || VoskModels.anyInstalled()
    }
}
