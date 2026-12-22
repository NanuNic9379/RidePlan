package io.github.nanunic9379.rideplan.social

/**
 * The one hook where moderation (reports, muted people, #196) plugs into what other riders wrote:
 * a comment or a rating is asked about by its event id and author. The default shows everything.
 * Set [NostrService.contentFilter] to hide an author or an event. A hidden rating is left out of the
 * counts; a hidden comment stays in the list so the screen can show a placeholder with "Show anyway".
 */
fun interface FeedbackFilter {
    /** Why the comment or rating [eventId] written by [author] is hidden, or null when it shows. */
    fun reasonFor(eventId: String, author: String): HiddenReason?

    /** False hides [event] (a comment or a rating). */
    fun allow(event: NostrEvent): Boolean = reasonFor(event.id, event.pubkey) == null

    companion object {
        /** No moderation: everything shows. */
        val AllowAll = FeedbackFilter { _, _ -> null }

        /** What the app uses: muted people, single items hidden here, and the reports of people you follow. */
        fun moderated(moderation: Moderation) = FeedbackFilter { id, author -> moderation.isHidden(id, author) }
    }
}
