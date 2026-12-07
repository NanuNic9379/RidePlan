package io.github.nanunic9379.rideplan

import android.annotation.SuppressLint
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import io.github.nanunic9379.rideplan.nav.VoiceCommands
import io.github.nanunic9379.rideplan.nav.VoiceResult
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * One voice command heard by the offline Vosk model (#227), on its own thread. The microphone is
 * read with [AudioRecord] from the voice-recognition source, on [device] when the intercom is the
 * communication device, and the recognizer only knows the command phrases of the language (its
 * grammar), so it is quick and does not guess free text. It stops at the end of the first phrase,
 * after [SILENCE_MS] without speech or after [MAX_MS]; [onDone] runs on that thread, never after
 * [cancel].
 */
internal class VoskListening(
    private val modelDir: File,
    private val grammarJson: String,
    private val device: AudioDeviceInfo?,
    private val onDone: (VoiceResult) -> Unit,
) {
    @Volatile private var stopped = false

    fun start() {
        Thread(::run, "rideplan-vosk").start()
    }

    fun cancel() {
        stopped = true
    }

    private fun run() {
        val result = runCatching { recognize() }.getOrElse { VoiceResult.NoSpeech }
        if (!stopped) onDone(result)
    }

    // RECORD_AUDIO is checked by AndroidVoiceInput before listening starts.
    @SuppressLint("MissingPermission")
    private fun recognize(): VoiceResult {
        val model = VoskModelCache.get(modelDir)
        Recognizer(model, RATE.toFloat(), grammarJson).use { recognizer ->
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE),
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                return VoiceResult.NoSpeech
            }
            if (device != null) runCatching { record.preferredDevice = device }
            try {
                record.startRecording()
                val buffer = ShortArray(RATE / 10)
                val started = SystemClock.elapsedRealtime()
                var speech = false
                while (!stopped) {
                    val elapsed = SystemClock.elapsedRealtime() - started
                    if (elapsed > MAX_MS || (!speech && elapsed > SILENCE_MS)) break
                    val n = record.read(buffer, 0, buffer.size)
                    if (n < 0) break
                    if (n == 0) continue
                    if (recognizer.acceptWaveForm(buffer, n)) {
                        heard(recognizer.result, "text")?.let { return VoiceResult.Heard(it) }
                    } else if (!speech) {
                        speech = heard(recognizer.partialResult, "partial") != null
                    }
                }
                return heard(recognizer.finalResult, "text")?.let { VoiceResult.Heard(it) } ?: VoiceResult.NoSpeech
            } finally {
                runCatching { record.stop() }
                record.release()
            }
        }
    }

    companion object {
        /** The small Vosk models are trained on 16 kHz audio. */
        private const val RATE = 16_000
        /** No word at all by then: nothing was said. */
        private const val SILENCE_MS = 6_000L
        /** A command is a few words; the microphone never stays open longer than this. */
        private const val MAX_MS = 10_000L

        /**
         * The words in a Vosk JSON result, without the "[unk]" marker; null when nothing was said.
         * Only unknown words gives "" (heard, but not a command).
         */
        fun heard(json: String, key: String): String? {
            val text = runCatching { JSONObject(json).optString(key) }.getOrNull()?.trim().orEmpty()
            if (text.isEmpty()) return null
            return text.replace(VoiceCommands.UNKNOWN, " ").trim().replace(Regex(" +"), " ")
        }
    }
}

/**
 * The loaded model, kept between commands: loading a small model takes a second or two. One at a
 * time; [close] frees it when navigation ends.
 */
internal object VoskModelCache {
    private var path: String? = null
    private var model: Model? = null

    @Synchronized
    fun get(dir: File): Model {
        val current = model
        if (current != null && path == dir.path) return current
        close()
        return Model(dir.path).also {
            model = it
            path = dir.path
        }
    }

    @Synchronized
    fun close() {
        runCatching { model?.close() }
        model = null
        path = null
    }
}
