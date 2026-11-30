package io.github.nanunic9379.rideplan

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.nav.VoiceInput
import io.github.nanunic9379.rideplan.nav.VoiceResult

/**
 * Voice commands (#227): speech recognition that runs on the phone. Only Android's on-device
 * recognizer is used (Android 12+, with the offline speech pack installed): there is no fallback to
 * the online recognizer, so no audio is ever sent to a server. The microphone opens when the rider
 * taps the button and closes at the first result, error or [cancel].
 *
 * @param askPermission asks for RECORD_AUDIO and reports whether it was granted.
 */
internal class AndroidVoiceInput(
    private val activity: Activity,
    private val askPermission: ((Boolean) -> Unit) -> Unit,
) : VoiceInput {
    private var recognizer: SpeechRecognizer? = null

    override fun listen(language: String, onResult: (VoiceResult) -> Unit) {
        cancel()
        if (!available(activity)) {
            onResult(VoiceResult.LanguageMissing)
            return
        }
        val start = { start(language, onResult) }
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else askPermission { granted -> if (granted) start() else onResult(VoiceResult.PermissionDenied) }
    }

    private fun start(language: String, onResult: (VoiceResult) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val speech = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity)
        recognizer = speech
        var done = false
        fun finish(result: VoiceResult) {
            if (done) return
            done = true
            if (recognizer === speech) recognizer = null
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
        val speech = recognizer ?: return
        recognizer = null
        runCatching { speech.cancel() }
        runCatching { speech.destroy() }
    }

    companion object {
        /** Android 12+ with an on-device recognizer; an online-only recognizer does not count. */
        fun available(context: android.content.Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }
}
