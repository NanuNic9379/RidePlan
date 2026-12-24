package io.github.nanunic9379.rideplan.live

import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The pictures received from the members of each group, kept on this phone only (#892) so that a
 * picture once fetched is not fetched again after the connection closes. One text per group,
 * written through [write] ("" = delete), and deleted when the rider leaves the group. Never
 * leaves the phone and is not part of any backup the app makes.
 */
class GroupPictureStore(
    private val read: (groupId: String) -> String?,
    private val write: (groupId: String, text: String?) -> Unit,
) {
    private val allowed = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())

    /** [groupId] has a live connection that may write: after [delete] or [forgetAll] its pending saves are refused. */
    internal fun allow(groupId: String) = allowed.update { it + groupId }

    /** Stored pictures of [groupId], without those older than [MAX_AGE_SECONDS] at [now] (a removal missed while away must not keep a picture for ever). */
    internal fun load(groupId: String, now: Long): List<ReceivedPicture> {
        val text = read(groupId) ?: return emptyList()
        val saved = runCatching { json.decodeFromString(Saved.serializer(), text) }.getOrNull() ?: return emptyList()
        return saved.pictures.mapNotNull { e ->
            val picture = if (e.image == null) null else RiderPicture.decode(e.image) ?: return@mapNotNull null
            ReceivedPicture(e.rider, e.sequence, e.sentAt, picture)
        }.filter { it.sentAt >= now - MAX_AGE_SECONDS }.take(MAX_RIDERS)
    }

    internal fun save(groupId: String, pictures: List<ReceivedPicture>) {
        if (groupId !in allowed.value) return
        val entries = pictures.takeLast(MAX_RIDERS).map { Entry(it.rider, it.sequence, it.sentAt, it.picture?.encode()) }
        write(groupId, json.encodeToString(Saved.serializer(), Saved(1, entries)))
        // Left or wiped while writing: take it back, so a late save never brings the group's pictures back.
        if (groupId !in allowed.value) write(groupId, null)
    }

    /** Forgets everything kept for [groupId]. */
    fun delete(groupId: String) {
        allowed.update { it - groupId }
        write(groupId, null)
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

        /** A kept picture older than this (by its sender's clock) is dropped when loaded; a new picture event refreshes it. */
        const val MAX_AGE_SECONDS = 7 * 24 * 3600L
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    }
}
