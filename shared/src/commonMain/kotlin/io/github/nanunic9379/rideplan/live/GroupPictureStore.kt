package io.github.nanunic9379.rideplan.live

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
    internal fun load(groupId: String): List<ReceivedPicture> {
        val text = read(groupId) ?: return emptyList()
        val saved = runCatching { json.decodeFromString(Saved.serializer(), text) }.getOrNull() ?: return emptyList()
        return saved.pictures.mapNotNull { e ->
            val picture = if (e.image == null) null else RiderPicture.decode(e.image) ?: return@mapNotNull null
            ReceivedPicture(e.rider, e.sequence, e.sentAt, picture)
        }.take(MAX_RIDERS)
    }

    internal fun save(groupId: String, pictures: List<ReceivedPicture>) {
        val entries = pictures.takeLast(MAX_RIDERS).map { Entry(it.rider, it.sequence, it.sentAt, it.picture?.encode()) }
        write(groupId, json.encodeToString(Saved.serializer(), Saved(1, entries)))
    }

    /** Forgets everything kept for [groupId]. */
    fun delete(groupId: String) = write(groupId, null)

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
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    }
}
