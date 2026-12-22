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
 * If the file is corrupted the app is not lost: it starts again from a new profile and
 * [backup] sets the old file aside.
 *
 * Fields this version does not know (written by a newer version, for example a setting added
 * later) are kept when the file is written again: a rider who goes back to an older build and
 * then updates does not lose them.
 */
@Stable
class ProfileStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val backup: (String) -> Unit = {},
    private val now: () -> Long,
) {
    /** The file as last read or written, to carry over the fields this version does not know. */
    private var raw: JsonObject? = null

    var data by mutableStateOf(load())
        private set

    fun update(change: (ProfileData) -> ProfileData) {
        val fresh = change(data)
        if (fresh == data) return
        data = fresh
        write(encodeKeeping(fresh))
    }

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
        raw = null
        update { it.wiped(now()) }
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
        val (merged, added) = data.merge(backup)
        update { merged }
        roadConditions?.import(backup.roadConditions)
        return added
    }

    private fun load(): ProfileData {
        val text = read()
        if (text.isNullOrBlank()) return ProfileData.fresh(now()).also { write(encode(it)) }
        val data = runCatching { decode(text) }.getOrElse {
            backup(text)
            return ProfileData.fresh(now()).also { write(encode(it)) }
        }
        raw = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        // A file from an older version is brought up to date and written back at once, so the
        // migration (e.g. the new bike id) happens only once. A file from a newer version is left
        // as it is: writing it back would add nothing.
        if (data.version > (raw?.get("version")?.toString()?.toIntOrNull() ?: 0)) write(encodeKeeping(data))
        return data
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
