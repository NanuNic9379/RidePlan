package io.github.nanunic9379.rideplan.social

/** NIP-09 deletion requests (kind 5): a polite request, relays and clients may ignore it. */
object Nip09 {
    const val KIND = 5

    /**
     * Asks relays to delete the ride at [address]: an `a` tag (every version of the addressable
     * event up to the request) and, when known, an `e` tag with the id of the last version sent.
     * The `k` tag names the kind of what is deleted, as NIP-09 recommends. Empty content.
     */
    fun draft(address: NostrAddress, eventId: String? = null): NostrDraft {
        require(address.d.isNotBlank()) { "Bad ride address" }
        val tags = buildList {
            eventId?.takeIf { it.unhex(32) != null }?.let { add(listOf("e", it)) }
            add(listOf("a", address.coordinate))
            add(listOf("k", address.kind.toString()))
        }
        return NostrDraft(KIND, tags, "")
    }

    /** Asks relays to delete one regular event of yours (a comment): an `e` tag and the `k` of its kind. */
    fun forEvent(eventId: String, kind: Int): NostrDraft {
        require(eventId.unhex(32) != null) { "Bad event id" }
        return NostrDraft(KIND, listOf(listOf("e", eventId), listOf("k", kind.toString())), "")
    }
}
