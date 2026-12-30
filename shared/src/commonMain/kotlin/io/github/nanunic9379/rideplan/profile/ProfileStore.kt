package io.github.nanunic9379.rideplan.profile

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * The profile on the phone (#41): a JSON file read and written by the platform.
 * If the file is empty or damaged the app is not lost: [fallbacks] (the unfinished write and the
 * previous copy) are tried first, the bad file is always set aside with [backup] before anything
 * is written over it, and [recovery] tells what happened so the app can say it.
 *
 * Fields this version does not know (written by a newer version, for example a setting added
 * later) are kept when the file is written again: a rider who goes back to an older build and
 * then updates does not lose them.
 *
 * Updates are serialized by a lock, so two threads never lose each other's change. With an
 * [executor] the file is written on its own thread and several quick updates are coalesced into
 * one write (the last state wins); [flush] writes what is waiting, on the calling thread, for the
 * places where the process may die (onDestroy, onStop). Without one, every update writes at once.
 */
@Stable
class ProfileStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val backup: (String) -> Unit = {},
    private val now: () -> Long,
    private val fallbacks: () -> List<String> = { emptyList() },
    private val executor: ((() -> Unit) -> Unit)? = null,
    /** Runs at the end of [wipe], after the fresh profile is written: removes the old copies kept next to the file. */
    private val afterWipe: () -> Unit = {},
    /**
     * What a wipe removes outside the profile (preferences, small files, scheduled work). Runs in [wipe] itself, and at
     * the next start through [finishInterruptedWipe] when the process died first; never from the deferred cleanup of a
     * write that failed, because by then the rider may have created new state that must stay. Always off the caller's
     * thread when there is an [executor]. Its own marker ([extrasMarked], [markExtras]) is cleared only once it has run.
     */
    private val wipeExtras: () -> Unit = {},
    /**
     * Whether a wipe was started and not finished (the process died first). The marker is written
     * before the wiped profile and cleared after [afterWipe], so a wipe is always completed at the
     * next start.
     */
    private val wipePending: () -> Boolean = { false },
    private val markWipe: (Boolean) -> Unit = {},
    /** Whether [wipeExtras] still has to run (the process died first): a marker of its own, apart from the profile one. */
    private val extrasMarked: () -> Boolean = { false },
    private val markExtras: (Boolean) -> Unit = {},
) {
    /** The file as last read or written, to carry over the fields this version does not know. */
    private var raw: JsonObject? = null

    private val lock = StoreLock()
    private val ioLock = StoreLock()
    private var pending: ProfileData? = null
    private var scheduled = false

    /** Set by [wipe] until the wiped profile is on the disk and [afterWipe] has removed the old copies. */
    private var copiesDirty = false

    /** Set when the copy cleanup of the last wipe failed: the marker stays for the next start. */
    private var copiesFailed = false

    /** Set until [wipeExtras] has run for the last wipe; its marker stays until then. */
    @kotlin.concurrent.Volatile
    private var extrasPending = false

    /** Counts wipes: extras queued for an older wipe never run over the state of a newer one. */
    @kotlin.concurrent.Volatile
    private var wipeGeneration = 0

    /** Set when the file on the phone was empty or damaged when it was opened; null = it was fine. */
    var recovery: ProfileRecovery? = null
        private set

    /** True when the last write to the file failed (disk full, storage gone). */
    var writeFailed: Boolean = false
        private set

    var data by mutableStateOf(load())
        private set

    init {
        // Extras left over from an interrupted wipe run now, off the thread that opened the store (#909).
        if (extrasPending) runExtrasLater(wipeGeneration)
    }

    /**
     * Applies [change]. With [durable] the file is written before this returns, for what must not
     * be lost if the process is killed right after (a saved ride): never left waiting in the queue.
     */
    fun update(durable: Boolean = false, change: (ProfileData) -> ProfileData) {
        val changed = lock.withLock {
            val fresh = change(data)
            if (fresh == data) false else { data = fresh; pending = fresh; true }
        }
        if (changed) persist()
        if (durable) flush()
    }

    private fun persist() {
        val run = executor
        if (run == null) { drain(rethrow = true); return }
        val start = lock.withLock { if (scheduled) false else { scheduled = true; true } }
        if (start) run { drain(rethrow = false) }
    }

    /** Writes what is waiting now, on this thread. */
    fun flush() = drain(rethrow = false)

    private fun drain(rethrow: Boolean) = ioLock.withLock {
        while (true) {
            var data: ProfileData? = null
            var afterWipeWrite = false
            val text = lock.withLock {
                val next = pending
                pending = null
                if (next == null) scheduled = false
                data = next
                afterWipeWrite = copiesDirty
                next?.let { encodeKeeping(it) }
            } ?: return@withLock
            try {
                write(text)
                writeFailed = false
                // This write carries the wiped profile (or a newer one): the old copies it pushed aside can go.
                if (afterWipeWrite) removeOldCopies()
            } catch (e: Exception) {
                // The change is not lost: it waits again for the next flush or update, unless a newer one arrived.
                lock.withLock {
                    if (pending == null) pending = data
                    scheduled = false
                }
                writeFailed = true
                if (rethrow) throw e
                return@withLock
            }
        }
    }

    /** Runs [afterWipe] once; always called with [ioLock] held, so never while a write moves the file. */
    private fun removeOldCopies() {
        if (!copiesDirty) return
        copiesDirty = false
        // A failed cleanup, or extras still waiting, leaves the marker: the next start tries again.
        copiesFailed = runCatching(afterWipe).isFailure
        clearMarkerIfDone()
    }

    private fun clearMarkerIfDone() {
        if (!copiesDirty && !copiesFailed) runCatching { markWipe(false) }
    }

    /**
     * Runs [wipeExtras] for the wipe numbered [generation]. A newer wipe makes it a no-op and its result is not recorded
     * (that wipe runs its own); a failure keeps the extras marker, so the next start tries again.
     */
    private fun runExtras(generation: Int) {
        if (!extrasPending || generation != wipeGeneration) return
        // Outside every lock: it commits preferences and talks to the Keystore and WorkManager, so a flush on the main
        // thread must never wait for it.
        val done = runCatching(wipeExtras).isSuccess
        // The lock [wipe] holds while it starts a wipe: a newer wipe set the flag and the marker for itself, leave them.
        lock.withLock {
            if (done && generation == wipeGeneration) {
                extrasPending = false
                runCatching { markExtras(false) }
            }
        }
    }

    /** Off the caller's thread when there is an executor (the extras use the keystore, WorkManager and the disk). */
    private fun runExtrasLater(generation: Int) {
        val run = executor
        if (run == null) runExtras(generation) else run { runExtras(generation) }
    }

    /** Runs the extras left over by a wipe that was interrupted; the store also does it by itself when it is opened. */
    fun finishInterruptedWipe() = runExtras(wipeGeneration)

    fun time(): Long = now()

    /**
     * Where the road-condition reports live (#732): their own file, so they are not here, but a
     * backup carries them and a wipe clears them. Set by the app when it opens the reports.
     */
    var roadConditions: RoadConditionBackup? = null

    /** Delete everything (#21): a fresh profile, written over the old file. */
    fun wipe() {
        backupNotice = null
        roadConditions?.clear()
        // Everything goes, also what a newer version wrote.
        var generation = 0
        lock.withLock {
            raw = null
            generation = ++wipeGeneration
            runCatching { markWipe(true) }
            runCatching { markExtras(true) }
            copiesDirty = true
            extrasPending = true
            update { it.wiped(now()) }
        }
        flush()
        // The write above copied the old profile into the backup: nothing of it may stay on the phone.
        // If that write failed the copies are removed after the next successful one (see drain).
        ioLock.withLock { if (!writeFailed) removeOldCopies() }
        // Only here, never in a deferred drain (see [wipeExtras]); a failure keeps the marker.
        runExtrasLater(generation)
    }

    /** Outcome of the last backup or restore, to show in the profile; null = nothing to say. */
    var backupNotice by mutableStateOf<BackupNotice?>(null)

    /** The text to save as a backup (#43): the same format as the file on the phone. */
    fun backupText(password: String? = null): String =
        encode(data.copy(roadConditions = roadConditions?.export().orEmpty())).let { text ->
            if (password.isNullOrEmpty()) text else BackupCrypto.encrypt(text, password)
        }

    /** An encrypted backup just picked, waiting for its password (#174); null = none. */
    var passwordNeeded by mutableStateOf<String?>(null)

    /**
     * Restores a backup file's [text], plain or encrypted (#174). An encrypted file without a
     * [password] is kept in [passwordNeeded] and null is returned; a wrong password gives
     * [BackupNotice.WrongPassword] and the file stays pending so it can be tried again.
     */
    fun restoreFile(text: String, password: String? = null): BackupNotice? {
        var plain = text
        if (BackupCrypto.isEncrypted(text)) {
            if (password == null) {
                passwordNeeded = text
                return null
            }
            plain = try {
                BackupCrypto.decrypt(text, password)
            } catch (e: WrongBackupPasswordException) {
                return BackupNotice.WrongPassword
            } catch (e: IllegalArgumentException) {
                passwordNeeded = null
                return BackupNotice.Failed
            }
        }
        passwordNeeded = null
        return runCatching { BackupNotice.Restored(restore(plain)) }.getOrElse { BackupNotice.Failed }
    }

    /**
     * Merges a previously saved backup (#43) and returns how many new rides arrived.
     * If the file is not a RidePlan backup it throws and touches nothing.
     */
    fun restore(text: String): Int {
        val backup = decode(text)
        var added = 0
        // Merged into what is there at that moment: a ride being recorded may be writing its km (#1006).
        update { now -> now.merge(backup).also { added = it.second }.first }
        roadConditions?.import(backup.roadConditions)
        return added
    }

    private fun load(): ProfileData {
        if (runCatching(wipePending).getOrDefault(false)) {
            // A wipe was interrupted: finish it, nothing of the old profile may come back.
            raw = null
            val fresh = ProfileData.fresh(now())
            // The extras marker first: a kill between the two steps below must never leave both markers gone.
            extrasPending = true
            runCatching { markExtras(true) }
            val written = runCatching { write(encode(fresh)) }.isSuccess
            // The profile copies go now; the extras (marked apart) run off this thread right after the store is built.
            // A failed copy cleanup leaves the profile marker for the next start.
            if (written) { copiesFailed = runCatching(afterWipe).isFailure; clearMarkerIfDone() }
            return fresh
        }
        // A wipe whose extras did not finish (the marker of their own) runs them again, even if the profile part was done.
        if (runCatching(extrasMarked).getOrDefault(false)) extrasPending = true
        val text = read()
        // No file at all: the first launch.
        if (text == null) return ProfileData.fresh(now()).also { write(encode(it)) }
        val data = if (text.isBlank()) null else runCatching { decode(text) }.getOrNull()
        if (data != null) {
            raw = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            // A file from an older version is brought up to date and written back at once, so the
            // migration (e.g. the new bike id) happens only once. A file from a newer version is left
            // as it is: writing it back would add nothing.
            if (data.version > (raw?.get("version")?.toString()?.toIntOrNull() ?: 0)) write(encodeKeeping(data))
            return data
        }
        // Empty or damaged: the bad file is set aside first, then the other copies are tried.
        if (text.isNotBlank()) backup(text)
        for (copy in fallbacks()) {
            val restored = runCatching { decode(copy) }.getOrNull()
            if (restored == null) { backup(copy); continue }
            raw = runCatching { json.parseToJsonElement(copy).jsonObject }.getOrNull()
            recovery = ProfileRecovery.RESTORED_FROM_COPY
            return restored.also { write(encodeKeeping(it)) }
        }
        recovery = ProfileRecovery.STARTED_FRESH
        return ProfileData.fresh(now()).also { write(encode(it)) }
    }

    private fun encodeKeeping(data: ProfileData): String {
        val known = json.encodeToJsonElement(ProfileData.serializer(), data).jsonObject
        val merged = raw?.let { keepUnknown(it, known) } ?: known
        raw = merged
        return json.encodeToString(JsonObject.serializer(), merged)
    }

    companion object {
        /**
         * [known] with the fields of [old] it does not have. Objects are merged field by field;
         * lists and values always come from [known], so nothing deleted comes back.
         */
        internal fun keepUnknown(old: JsonObject, known: JsonObject): JsonObject = JsonObject(
            known.mapValues { (key, value) ->
                val before = old[key]
                if (value is JsonObject && before is JsonObject) keepUnknown(before, value) else value
            } + old.filterKeys { it !in known },
        )

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun encode(data: ProfileData): String = json.encodeToString(ProfileData.serializer(), data)
        fun decode(text: String): ProfileData = json.decodeFromString(ProfileData.serializer(), text).migrated()
    }
}

/** What happened when the profile file was found empty or damaged at start. */
enum class ProfileRecovery {
    /** The last good copy was found and is in use; the rider may have lost the latest changes. */
    RESTORED_FROM_COPY,

    /** Nothing could be read: a new profile started, the old file is kept aside. */
    STARTED_FRESH,
}

/** The road-condition reports kept outside the profile file (#732), as the backup sees them. */
interface RoadConditionBackup {
    fun export(): List<io.github.nanunic9379.rideplan.route.RoadCondition>

    /** Adds the reports the phone does not have yet; the ones it has stay as they are. */
    fun import(items: List<io.github.nanunic9379.rideplan.route.RoadCondition>)
    fun clear()
}

/** How the profile backup went (#43). */
sealed interface BackupNotice {
    data object Saved : BackupNotice
    data class Restored(val added: Int) : BackupNotice
    data object Failed : BackupNotice
    /** The password for an encrypted backup was wrong (#174). */
    data object WrongPassword : BackupNotice
}

/** Saving and restoring the profile backup, on this platform (#43). */
class BackupActions(
    /** Saves a copy; a non-empty password encrypts it (#174), null saves it as plain JSON. */
    val save: (password: String?) -> Unit,
    val restore: () -> Unit,
)
