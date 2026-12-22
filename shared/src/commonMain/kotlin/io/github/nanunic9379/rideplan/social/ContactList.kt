package io.github.nanunic9379.rideplan.social

/** NIP-02 contact lists (kind 3): the people a rider follows, used only to show their words first. */
object ContactList {
    const val KIND = 3
    private const val MAX_CONTACTS = 5000

    /** The public keys followed in [event], or null when it is not [pubkey]'s own contact list. */
    fun follows(event: NostrEvent, pubkey: String): Set<String>? {
        if (event.kind != KIND || event.pubkey != pubkey) return null
        return event.tags.asSequence()
            .filter { it.size >= 2 && it[0] == "p" }
            .map { it[1].lowercase() }
            .filter { it.unhex(32) != null }
            .take(MAX_CONTACTS)
            .toSet()
    }
}
