package io.github.nanunic9379.rideplan.social

/** NIP-65 relay lists (kind 10002). */
object Nip65 {
    const val KIND = 10002

    /** Every configured relay for both reading and writing: an unmarked `r` tag means both. */
    fun draft(relays: List<String>): NostrDraft = NostrDraft(
        kind = KIND,
        tags = relays.mapNotNull(Relays::normalize).distinct().map { listOf("r", it) },
        content = "",
    )

    /**
     * Relays the author publishes to (marked `write` or unmarked): where followers look for the
     * author's events (NIP-65 outbox). Null when [event] is not a valid signed relay list.
     */
    fun writeRelays(event: NostrEvent, verifier: SchnorrVerifier = Secp256k1Verifier): List<String>? {
        if (event.kind != KIND || !event.verify(verifier)) return null
        return event.tags.mapNotNull { tag ->
            if (tag.size < 2 || tag[0] != "r") return@mapNotNull null
            if (tag.size >= 3 && tag[2].isNotEmpty() && tag[2] != "write") return@mapNotNull null
            Relays.safeHint(tag[1])
        }.distinct().take(Relays.MAX)
    }
}
