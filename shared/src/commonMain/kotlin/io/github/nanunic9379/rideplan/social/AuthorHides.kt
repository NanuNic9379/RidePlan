package io.github.nanunic9379.rideplan.social

/**
 * The author of a ride hides comments under their own ride (#196). They publish a signed NIP-51
 * list (kind 30000, a replaceable "follow set") whose `a` tag is the ride and whose `e` tags are
 * the comments. RidePlan readers hide those comments, with "Show anyway"; other Nostr apps may
 * ignore the list, and the comments stay on the relays. Only the list signed by the ride's own
 * author counts, and only for that ride.
 */
object AuthorHides {
    const val KIND = 30000
    const val MAX_COMMENTS = 200

    /** The `d` tag: one list per ride, so the author can replace it to undo. */
    fun dTag(coordinate: String) = "rideplan-hidden-comments:$coordinate"

    /** The list for [coordinate] with [commentIds] (the full list: publishing it replaces the older one). */
    fun draft(coordinate: String, commentIds: Collection<String>): NostrDraft {
        require(coordinate.isNotBlank()) { "No ride" }
        val ids = commentIds.filter { it.unhex(32) != null }.distinct().take(MAX_COMMENTS)
        val tags = buildList {
            add(listOf("d", dTag(coordinate)))
            add(listOf("a", coordinate))
            add(listOf("title", "RidePlan hidden comments"))
            ids.forEach { add(listOf("e", it)) }
        }
        return NostrDraft(KIND, tags, "")
    }

    /**
     * The comment ids hidden by [event], or null when it is not the list of [author] for
     * [coordinate]. The signature is checked by the caller.
     */
    fun hiddenIds(event: NostrEvent, coordinate: String, author: String): Set<String>? {
        if (event.kind != KIND || event.pubkey != author) return null
        if (event.tags.none { it.size >= 2 && it[0] == "d" && it[1] == dTag(coordinate) }) return null
        return event.tags.asSequence()
            .filter { it.size >= 2 && it[0] == "e" && it[1].unhex(32) != null }
            .map { it[1] }
            .take(MAX_COMMENTS)
            .toSet()
    }

    /** The newest valid list among [events]; empty when there is none. */
    fun latest(events: List<NostrEvent>, coordinate: String, author: String): Set<String> =
        events.filter { hiddenIds(it, coordinate, author) != null }
            .maxByOrNull { it.createdAt }
            ?.let { hiddenIds(it, coordinate, author) }
            .orEmpty()
}

/** What the ride's author hid under [address], read from relays; empty on no answer. */
internal suspend fun NostrService.loadAuthorHidden(address: NostrAddress, relays: List<String>): Set<String> {
    if (!moderation.data.followAuthors || relays.isEmpty()) return emptySet()
    val filter = NostrFilter(kinds = listOf(AuthorHides.KIND), authors = listOf(address.pubkey), tags = mapOf("a" to listOf(address.coordinate)), limit = 5)
    return AuthorHides.latest(fetchVerified(filter, relays, 5).first, address.coordinate, address.pubkey)
}

/**
 * The author hides ([hide] true) or shows again a comment under their own ride [coordinate]. The
 * list is kept on this phone and published whole; readers pick up the newest.
 */
suspend fun NostrService.setCommentHiddenByAuthor(address: NostrAddress, commentId: String, hide: Boolean): FeedbackOutcome {
    val me = data.signer?.pubkey ?: return FeedbackOutcome.Failed(PublishError.NO_SIGNER)
    if (me != address.pubkey) return FeedbackOutcome.Failed(PublishError.NOTHING_TO_SHARE)
    val now = moderation.ownHiddenFor(address.coordinate)
    val next = if (hide) (listOf(commentId) + now).distinct().take(AuthorHides.MAX_COMMENTS) else now - commentId
    val draft = runCatching { AuthorHides.draft(address.coordinate, next) }.getOrElse { return FeedbackOutcome.Failed(PublishError.NOTHING_TO_SHARE) }
    val relays = (data.relays + Relays.forReading(data.relays, address.relays, data.approvedRelayHints)).distinct()
    return when (val sent = signAndPublish(draft, relays)) {
        is SignedPublish.Failed -> FeedbackOutcome.Failed(sent.error)
        is SignedPublish.Done -> {
            moderation.setOwnHidden(address.coordinate, next)
            FeedbackOutcome.Done(sent.event.id, sent.accepted.size, sent.total)
        }
    }
}
