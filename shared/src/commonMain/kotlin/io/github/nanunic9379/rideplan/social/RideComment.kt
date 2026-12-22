package io.github.nanunic9379.rideplan.social

/** A comment on a shared ride. */
data class RideComment(val id: String, val pubkey: String, val createdAt: Long, val text: String)

/**
 * A comment on a shared ride as a NIP-22 event (kind 1111, #195). The ride is the root: `A`/`K`/`P`
 * name its address, kind and author, and since the list is flat the parent tags `a`/`k`/`p` say
 * the same. Plain text only.
 */
object CommentEvent {
    const val KIND = 1111
    const val MAX_CHARS = 500
    const val MAX_BYTES = 4 * 1024

    /** Text as it will be sent: control characters out, spaces trimmed. */
    fun clean(text: String): String = NostrDraft.clean(text).trim()

    fun draft(address: NostrAddress, text: String): NostrDraft {
        val body = clean(text)
        require(body.isNotEmpty()) { "Empty comment" }
        require(body.length <= MAX_CHARS) { "Comment too long" }
        require(address.d.isNotBlank()) { "Bad ride address" }
        val tags = listOf(
            listOf("A", address.coordinate),
            listOf("K", address.kind.toString()),
            listOf("P", address.pubkey),
            listOf("a", address.coordinate),
            listOf("k", address.kind.toString()),
            listOf("p", address.pubkey),
            listOf("t", "rideplan"),
        )
        return NostrDraft(KIND, tags, body)
    }

    /**
     * The comment inside [event] for the ride at [address], or null: another kind or ride, empty,
     * too big, or a reply to another comment (an `e` tag): the list is flat. The signature is
     * checked by the caller.
     */
    fun parse(event: NostrEvent, address: NostrAddress): RideComment? {
        if (event.kind != KIND) return null
        if (event.draft.toUnsignedJson(0).encodeToByteArray().size > MAX_BYTES) return null
        if (event.tag("A") != address.coordinate || event.tag("K") != address.kind.toString()) return null
        if (event.tag("e") != null || event.tag("E") != null) return null
        val text = clean(event.content).take(MAX_CHARS)
        if (text.isEmpty()) return null
        return RideComment(event.id, event.pubkey, event.createdAt, text)
    }

    /**
     * Comments the way the page shows them: people you follow first, then everyone else, newest
     * first inside each group. [hidden] holds events deleted on this phone.
     */
    fun order(comments: List<RideComment>, follows: Set<String>, hidden: Set<String> = emptySet()): List<RideComment> =
        comments.distinctBy { it.id }
            .filter { it.id !in hidden }
            .sortedWith(compareByDescending<RideComment> { it.pubkey in follows }.thenByDescending { it.createdAt }.thenBy { it.id })
}
