package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.profile.localDay
import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** The result of [NostrService.signAndPublish]. */
internal sealed interface SignedPublish {
    data class Done(val event: NostrEvent, val accepted: List<String>, val total: Int) : SignedPublish
    data class Failed(val error: PublishError) : SignedPublish
}

/** What sending a rating, a comment or a deletion gave. */
sealed interface FeedbackOutcome {
    data class Done(val eventId: String, val accepted: Int, val total: Int) : FeedbackOutcome
    data class Failed(val error: PublishError) : FeedbackOutcome
}

/** Ratings and comments of one shared ride, as read from relays. */
data class RideFeedback(
    val ratings: RatingSummary,
    val comments: List<RideComment>,
    /** People you follow: your Nostr contacts and the authors of the rides you follow. */
    val follows: Set<String>,
    /** At least one relay replied. */
    val answered: Boolean,
    /** Comments the ride's author hid under their own ride (a signed list), when the switch is on. */
    val hiddenByAuthor: Set<String> = emptySet(),
)

private const val MAX_FEEDBACK_EVENTS = 300

/**
 * Reads the ratings (kind 7) and comments (kind 1111) of the ride at [address], keeps only events
 * with a valid signature, applies [NostrService.contentFilter] to the ratings (comments keep their place, the screen asks the filter) and the comments deleted on this
 * phone, and counts them. Null when ratings and comments are both off or sharing is off.
 */
suspend fun NostrService.loadFeedback(address: NostrAddress): RideFeedback? {
    val data = data
    if (!data.enabled || (!data.ratings && !data.comments)) return null
    val relays = Relays.forReading(data.relays, address.relays, data.approvedRelayHints)
    if (relays.isEmpty()) return RideFeedback(RideRatings.summarize(emptyList(), emptySet(), data.signer?.pubkey), emptyList(), emptySet(), false)
    val me = data.signer?.pubkey
    val filter = contentFilter
    return coroutineScope {
        val ratingsJob = async {
            if (!data.ratings) null
            else fetchVerified(NostrFilter(kinds = listOf(RatingEvent.KIND), tags = mapOf("a" to listOf(address.coordinate)), limit = MAX_FEEDBACK_EVENTS), relays, MAX_FEEDBACK_EVENTS)
        }
        val commentsJob = async {
            if (!data.comments) null
            else fetchVerified(NostrFilter(kinds = listOf(CommentEvent.KIND), tags = mapOf("A" to listOf(address.coordinate)), limit = MAX_FEEDBACK_EVENTS), relays, MAX_FEEDBACK_EVENTS)
        }
        val contactsJob = async {
            if (me == null) null
            else fetchVerified(NostrFilter(kinds = listOf(ContactList.KIND), authors = listOf(me), limit = 3), relays, 5)
        }
        val ratings = ratingsJob.await()
        val comments = commentsJob.await()
        val contacts = contactsJob.await()
        val contactKeys = contacts?.first.orEmpty().filter { it.pubkey == me }.maxByOrNull { it.createdAt }
            ?.let { ContactList.follows(it, me.orEmpty()) }.orEmpty()
        val follows = contactKeys + data.followed.map { it.pubkey }
        val hiddenByAuthor = if (data.comments) loadAuthorHidden(address, relays) else emptySet()
        val parsedRatings = ratings?.first.orEmpty().filter(filter::allow).mapNotNull { RatingEvent.parse(it, address) }
        // The rating just sent may not be on the relays yet: the one kept on this phone counts if it is newer.
        val own = me?.let { data.myRatings[address.coordinate] }?.takeIf { it.pubkey == me }
        val allRatings = if (data.ratings && own != null) parsedRatings + own else parsedRatings
        // Hidden comments stay in the list: the screen shows a placeholder with "Show anyway".
        val parsedComments = comments?.first.orEmpty().mapNotNull { CommentEvent.parse(it, address) }
        RideFeedback(
            ratings = RideRatings.summarize(allRatings, follows, me),
            comments = CommentEvent.order(parsedComments, follows, data.deletedEvents.toSet()),
            follows = follows,
            hiddenByAuthor = hiddenByAuthor,
            answered = listOfNotNull(ratings?.second, comments?.second, contacts?.second).any { it > 0 },
        )
    }
}

/** Publishes the rider's rating of the ride at [address] (a newer one replaces the older ones). */
suspend fun NostrService.publishRating(address: NostrAddress, stars: Int, tags: Collection<RideTag>): FeedbackOutcome {
    if (!data.ratings) return FeedbackOutcome.Failed(PublishError.DISABLED)
    val draft = runCatching { RatingEvent.draft(address, stars, tags) }.getOrElse { return FeedbackOutcome.Failed(PublishError.NOTHING_TO_SHARE) }
    val relays = Relays.forReading(data.relays, address.relays, data.approvedRelayHints)
    return when (val sent = signAndPublish(draft, (data.relays + relays).distinct())) {
        is SignedPublish.Failed -> FeedbackOutcome.Failed(sent.error)
        is SignedPublish.Done -> {
            val mine = RideRating(sent.event.pubkey, sent.event.id, sent.event.createdAt, stars, tags.distinct().map { it.key })
            store.update { it.copy(myRatings = it.myRatings + (address.coordinate to mine), ratingAsked = (it.ratingAsked + address.coordinate).distinct()) }
            FeedbackOutcome.Done(sent.event.id, sent.accepted.size, sent.total)
        }
    }
}

/** A comment and its deletion go to the same relays: the rider's and the trusted ones of the ride. */
private fun NostrService.commentRelays(address: NostrAddress): List<String> =
    (data.relays + Relays.forReading(data.relays, address.relays, data.approvedRelayHints)).distinct()

/** Publishes a comment on the ride at [address]. Public and permanent on the relays. */
suspend fun NostrService.publishComment(address: NostrAddress, text: String): FeedbackOutcome {
    if (!data.comments) return FeedbackOutcome.Failed(PublishError.DISABLED)
    val draft = runCatching { CommentEvent.draft(address, text) }.getOrElse { return FeedbackOutcome.Failed(PublishError.NOTHING_TO_SHARE) }
    return when (val sent = signAndPublish(draft, commentRelays(address))) {
        is SignedPublish.Failed -> FeedbackOutcome.Failed(sent.error)
        is SignedPublish.Done -> FeedbackOutcome.Done(sent.event.id, sent.accepted.size, sent.total)
    }
}

/**
 * Deletes the rider's own comment [eventId] on the ride at [address]: it disappears from this phone
 * at once, and the relays it was sent to are asked to delete it (NIP-09); some may keep a copy.
 */
suspend fun NostrService.deleteComment(eventId: String, address: NostrAddress): FeedbackOutcome {
    store.update { it.copy(deletedEvents = (listOf(eventId) + it.deletedEvents).distinct().take(200)) }
    val draft = runCatching { Nip09.forEvent(eventId, CommentEvent.KIND) }.getOrElse { return FeedbackOutcome.Failed(PublishError.NOTHING_TO_SHARE) }
    return when (val sent = signAndPublish(draft, commentRelays(address))) {
        is SignedPublish.Failed -> FeedbackOutcome.Failed(sent.error)
        is SignedPublish.Done -> FeedbackOutcome.Done(sent.event.id, sent.accepted.size, sent.total)
    }
}

fun NostrService.setRatings(on: Boolean) = store.update { it.copy(ratings = on) }
fun NostrService.setAskAfterRide(on: Boolean) = store.update { it.copy(askAfterRide = on) }
fun NostrService.setComments(on: Boolean) = store.update { it.copy(comments = on) }

/** The rider will not be asked about [coordinate] again. */
fun NostrService.markRatingAsked(coordinate: String) =
    store.update { if (coordinate in it.ratingAsked) it else it.copy(ratingAsked = (it.ratingAsked + coordinate).takeLast(200)) }

/**
 * Which shared ride to ask about at the app's next open (#194): a ride followed from Nostr that the
 * rider rode recently, not asked about before and not rated yet. Never while riding: the caller
 * only asks at app start, not during navigation.
 */
object RatingPrompt {
    /** Only a ride ridden in the last two weeks is worth asking about. */
    const val WINDOW_MS = 14L * 24 * 60 * 60 * 1000

    class Pick(val saved: SavedRide, val address: NostrAddress)

    fun pick(rides: List<SavedRide>, data: SocialData, nowMs: Long): Pick? {
        if (!data.enabled || !data.ratings || !data.askAfterRide || data.signer == null) return null
        return rides.asSequence()
            .filter { it.received == null }
            .mapNotNull { ride ->
                val followed = data.followedFor(ride.id)?.takeIf { it.kind == RideEvent.KIND } ?: return@mapNotNull null
                // East of UTC a ride marked as done today is ahead of now until the UTC day begins.
                val last = ride.lastRidden?.takeIf { nowMs - it <= WINDOW_MS && localDay(it) <= localDay(nowMs) } ?: return@mapNotNull null
                val coordinate = followed.address.coordinate
                if (followed.pubkey == data.signer.pubkey || coordinate in data.ratingAsked || coordinate in data.myRatings) return@mapNotNull null
                Triple(ride, followed.address, last)
            }
            .maxByOrNull { it.third }
            ?.let { Pick(it.first, it.second) }
    }
}
