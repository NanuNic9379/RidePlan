package io.github.nanunic9379.rideplan.social

/**
 * The one hook where moderation (reports, muted people, #196) plugs into what other riders wrote:
 * comments and ratings pass through [allow] before they are counted or shown. The default shows
 * everything. Set [NostrService.contentFilter] to hide an author or an event.
 */
fun interface FeedbackFilter {
    /** False hides [event] (a comment or a rating) everywhere in the app. */
    fun allow(event: NostrEvent): Boolean

    companion object {
        /** No moderation: everything shows. */
        val AllowAll = FeedbackFilter { true }
    }
}
