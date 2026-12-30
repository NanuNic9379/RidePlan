package io.github.nanunic9379.rideplan

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import io.github.nanunic9379.rideplan.nav.VoiceModel
import io.github.nanunic9379.rideplan.nav.VoiceModelError
import io.github.nanunic9379.rideplan.nav.VoiceModelState
import io.github.nanunic9379.rideplan.nav.VoiceModels
import io.github.nanunic9379.rideplan.route.StorageFull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

/**
 * The offline Vosk speech models (#227) in the app's private storage: `voice-models/<name>/`, with
 * `<name>.zip.part` while downloading. A model is fetched only when the rider taps Download; an
 * interrupted download goes on from the bytes already on the phone (HTTP Range). The zip is used
 * only when its SHA-256 is the pinned one, then unpacked and the part deleted. Nothing but the
 * request for the file itself goes to the server.
 */
object VoskModels {
    private const val FOLDER = "voice-models"
    /** Written last: a folder without it is a half-unpacked model and does not count. */
    private const val READY = ".ready"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()
    private val stateMap = mutableStateOf<Map<String, VoiceModelState>>(emptyMap())
    @Volatile private var root: File? = null
    private var userAgent = "RidePlan"

    val states: State<Map<String, VoiceModelState>> get() = stateMap

    fun init(context: Context) {
        if (root != null) return
        root = File(context.applicationContext.filesDir, FOLDER)
        userAgent = "RidePlan/${BuildConfig.VERSION_NAME}"
        scope.launch { refresh() }
    }

    /** The unpacked model for an app language, when it is on the phone. */
    fun installedDir(language: String): File? = modelDir(VoiceModels.forLanguage(language))?.takeIf { File(it, READY).isFile }

    fun anyInstalled(): Boolean = VoiceModels.all.any { m -> modelDir(m)?.let { File(it, READY).isFile } == true }

    @Synchronized
    fun download(model: VoiceModel) {
        if (jobs[model.language]?.isActive == true) return
        jobs[model.language] = scope.launch { fetchAndInstall(model) }
    }

    @Synchronized
    fun cancel(model: VoiceModel) {
        jobs.remove(model.language)?.cancel()
    }

    fun delete(model: VoiceModel) {
        val job = synchronized(this) { jobs.remove(model.language) }
        scope.launch {
            job?.cancel()
            job?.join()
            modelDir(model)?.deleteRecursively()
            partFile(model)?.delete()
            set(model, VoiceModelState.Missing)
        }
    }

    /** "Delete all data": every model and part. */
    fun wipe() {
        val running = synchronized(this) { jobs.values.toList().also { jobs.clear() } }
        scope.launch {
            running.forEach { it.cancel(); it.join() }
            root?.deleteRecursively()
            refresh()
        }
    }

    private fun refresh() {
        stateMap.value = VoiceModels.all.associate { m ->
            val dir = modelDir(m)
            m.language to if (dir != null && File(dir, READY).isFile) VoiceModelState.Installed(sizeOf(dir)) else VoiceModelState.Missing
        }
    }

    /** Two models may download at once: neither may write over what the other just said. */
    @Synchronized
    private fun set(model: VoiceModel, state: VoiceModelState) {
        stateMap.value = stateMap.value + (model.language to state)
    }

    private fun modelDir(model: VoiceModel): File? = root?.let { File(it, model.name) }
    private fun partFile(model: VoiceModel): File? = root?.let { File(it, model.name + ".zip.part") }

    private suspend fun fetchAndInstall(model: VoiceModel) {
        val dir = modelDir(model) ?: return
        val part = partFile(model) ?: return
        dir.parentFile?.mkdirs()
        try {
            // The zip and the unpacked model are on the phone together for a moment.
            val needed = model.bytes - part.length().coerceAtMost(model.bytes) + model.bytes * 2
            if ((dir.parentFile?.usableSpace ?: 0L) < needed) {
                set(model, VoiceModelState.Failed(VoiceModelError.SPACE))
                return
            }
            fetch(model, part)
            set(model, VoiceModelState.Installing)
            if (!VoiceModels.checksumMatches(model, sha256(part))) {
                part.delete()
                set(model, VoiceModelState.Failed(VoiceModelError.CHECKSUM))
                return
            }
            unpack(model, part, dir)
            part.delete()
            set(model, VoiceModelState.Installed(sizeOf(dir)))
        } catch (e: CancellationException) {
            // The part stays: the next Download goes on from it.
            set(model, VoiceModelState.Missing)
            throw e
        } catch (e: IOException) {
            // A full phone (ENOSPC, #111) says so, not "network".
            val full = StorageFull.isNoSpace(e, dir.parentFile?.usableSpace ?: -1L)
            set(model, VoiceModelState.Failed(if (full) VoiceModelError.SPACE else VoiceModelError.NETWORK))
        } finally {
            synchronized(this) { if (jobs[model.language] == coroutineContext[Job]) jobs.remove(model.language) }
        }
    }

    private suspend fun fetch(model: VoiceModel, part: File) {
        var from = VoiceModels.resumeFrom(model, if (part.isFile) part.length() else 0L)
        if (part.isFile && part.length() >= model.bytes) {
            // Complete already (cancelled while checking): the checksum decides.
            return
        }
        val conn = (URL(model.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            if (from > 0) setRequestProperty("Range", "bytes=$from-")
        }
        try {
            when (conn.responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> {}
                HttpURLConnection.HTTP_OK -> from = 0L // the server ignored the range: start over
                416 -> { part.delete(); throw IOException("range not satisfiable") }
                else -> throw IOException("HTTP ${conn.responseCode}")
            }
            var done = from
            set(model, VoiceModelState.Downloading(done, model.bytes))
            conn.inputStream.use { input ->
                FileOutputStream(part, from > 0).use { out ->
                    val buf = ByteArray(1 shl 16)
                    var reported = done
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done > model.bytes) throw IOException("file too big")
                        if (done - reported >= 512 * 1024) {
                            reported = done
                            set(model, VoiceModelState.Downloading(done, model.bytes))
                        }
                    }
                }
            }
            if (done != model.bytes) throw IOException("file incomplete")
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                coroutineContext.ensureActive()
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Unpacks into a temporary folder and swaps it in, so a model is never half there. */
    private suspend fun unpack(model: VoiceModel, zip: File, dir: File) {
        val tmp = File(dir.parentFile, dir.name + ".tmp")
        tmp.deleteRecursively()
        tmp.mkdirs()
        try {
            ZipInputStream(zip.inputStream().buffered()).use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val entry = input.nextEntry ?: break
                    val path = VoiceModels.entryPath(model, entry.name) ?: continue
                    val target = File(tmp, path)
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { input.copyTo(it) }
                    }
                }
            }
        } catch (e: Throwable) {
            // A half-unpacked model (a full phone, #111) must not keep taking the space.
            tmp.deleteRecursively()
            throw e
        }
        if (!File(tmp, "am/final.mdl").isFile) {
            tmp.deleteRecursively()
            throw IOException("not a Vosk model")
        }
        File(tmp, READY).writeText(model.sha256)
        dir.deleteRecursively()
        if (!tmp.renameTo(dir)) {
            tmp.deleteRecursively()
            throw IOException("cannot move the model")
        }
    }

    private fun sizeOf(dir: File): Long = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
}
