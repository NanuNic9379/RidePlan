package io.github.nanunic9379.rideplan.live

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The pictures received from the members of each group, kept on this phone only (#892) so that a
 * picture once fetched is not fetched again after the connection closes. One text per group,
 * written through [write] (null = delete everything of that group, backups included), and deleted when the rider leaves the group. Never
 * leaves the phone and is not part of any backup the app makes.
 */
class GroupPictureStore(
    private val read: (groupId: String) -> String?,
    private val write: (groupId: String, text: String?) -> Unit,
    /** Deletes the stored text of every group not in the given set (the groups the rider still holds). */
    private val prune: (held: Set<String>) -> Unit = {},
) {
    private val allowed = MutableStateFlow<Set<String>>(emptySet())

    /** [groupId] has a live connection that may write: after [delete] or [forgetAll] its pending saves are refused. */
    internal fun allow(groupId: String) = allowed.update { it + groupId }

    /** The single writer: every load and save of every group runs under it, one at a time. */
    private val lock = Mutex()

    private fun stored(groupId: String): List<ReceivedPicture> {
        val text = read(groupId) ?: return emptyList()
        val saved = runCatching { json.decodeFromString(Saved.serializer(), text) }.getOrNull() ?: return emptyList()
        return saved.pictures.mapNotNull { e ->
            val picture = if (e.image == null) null else RiderPicture.decode(e.image) ?: return@mapNotNull null
            ReceivedPicture(e.rider, e.sequence, e.sentAt, picture)
        }
    }

    /** Saves scheduled or running, by group: a load waits for them, so a quick reopen never misses the last picture of the connection that closed. */
    private val pending = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Stored pictures of [groupId], without those older than [MAX_AGE_SECONDS] at [now] (a removal missed while away must not keep a picture for ever). Waits for saves in progress. */
    internal suspend fun load(groupId: String, now: Long): List<ReceivedPicture> {
        withTimeoutOrNull(LOAD_WAIT_MS) { pending.first { (it[groupId] ?: 0) == 0 } }
        return lock.withLock { stored(groupId).filter { it.sentAt >= now - MAX_AGE_SECONDS }.take(MAX_RIDERS) }
    }

    /** Counts a save before it runs, so [load] sees it even while it only waits to start. */
    private fun reserve(groupId: String) = pending.update { it + (groupId to ((it[groupId] ?: 0) + 1)) }

    /** Schedules [save] in [scope] with the reservation made now, on the caller's thread. */
    internal fun saveLater(scope: CoroutineScope, groupId: String, pictures: List<ReceivedPicture>, now: Long) {
        reserve(groupId)
        scope.launch(Dispatchers.Default, start = CoroutineStart.ATOMIC) { saveReserved(groupId, pictures, now) }
    }

    internal suspend fun save(groupId: String, pictures: List<ReceivedPicture>, now: Long) {
        reserve(groupId)
        saveReserved(groupId, pictures, now)
    }

    /**
     * Merges [pictures] into what is stored, by the sequence rule, drops what is older than [MAX_AGE_SECONDS] at [now]
     * and writes it, all under the lock: two connections of the same group never write at once, and an older
     * snapshot never wins over a newer one.
     */
    private suspend fun saveReserved(groupId: String, pictures: List<ReceivedPicture>, now: Long) {
        try {
            lock.withLock {
                if (groupId !in allowed.value) return@withLock
                val merged = pictures.fold(stored(groupId).fold(PictureCache(MAX_RIDERS)) { c, r -> c.with(r) }) { c, r -> c.with(r) }
                val entries = merged.all().filter { it.sentAt >= now - MAX_AGE_SECONDS }.map { Entry(it.rider, it.sequence, it.sentAt, it.picture?.encode()) }
                // A failed write (disk full, file removed under us) must not crash the app: the next save retries.
                try {
                    write(groupId, json.encodeToString(Saved.serializer(), Saved(1, entries)))
                    // Left or wiped while writing: take it back, so a late save never brings the group's pictures back.
                    if (groupId !in allowed.value) write(groupId, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // ignored on purpose
                }
            }
        } finally {
            pending.update { m -> val n = (m[groupId] ?: 1) - 1; if (n <= 0) m - groupId else m + (groupId to n) }
        }
    }

    /**
     * Keeps only what belongs to [held], the groups the rider is still in: the rest is deleted and its pending saves are
     * refused. Called after groups were left, not at the moment of leaving, so an Undo finds everything as it was.
     */
    fun retain(held: Set<String>) {
        allowed.update { it.filterTo(HashSet()) { id -> id in held } }
        prune(held)
    }

    /** "Delete all data": every pending or later save of the connections open now is refused; the caller removes what is stored. */
    fun forgetAll() = allowed.update { emptySet() }

    @Serializable
    private data class Saved(@SerialName("v") val version: Int, @SerialName("p") val pictures: List<Entry>)

    @Serializable
    private data class Entry(
        @SerialName("r") val rider: String,
        @SerialName("q") val sequence: Long,
        @SerialName("t") val sentAt: Long,
        @SerialName("i") val image: String? = null,
    )

    companion object {
        /** Same bound as the in-memory cache: pictures are at most 12 KB each. */
        const val MAX_RIDERS = 64

        /** At most this long a load waits for saves of its group. */
        private const val LOAD_WAIT_MS = 5_000L

        /** A kept picture older than this (by its sender's clock) is dropped when loaded; a new picture event refreshes it. */
        const val MAX_AGE_SECONDS = 7 * 24 * 3600L
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    }
}
