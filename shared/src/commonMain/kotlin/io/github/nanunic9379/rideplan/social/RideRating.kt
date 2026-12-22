package io.github.nanunic9379.rideplan.social

import kotlinx.serialization.Serializable

/** What a rider can say they liked about a ride. [key] is what goes on Nostr, never translated. */
enum class RideTag(val key: String) {
    NICE_ROAD("nice_road"),
    VIEWS("views"),
    GOOD_SURFACE("good_surface"),
    LIGHT_TRAFFIC("light_traffic"),
    BEGINNER("beginner"),
    CHALLENGING("challenging"),
    AVOID_WET("avoid_wet");

    companion object {
        fun of(key: String): RideTag? = entries.firstOrNull { it.key == key }
    }
}

/** One rider's rating of a ride: 1 to 5 stars and optional tags. */
@Serializable
data class RideRating(
    val pubkey: String,
    val eventId: String,
    val createdAt: Long,
    val stars: Int,
    val tags: List<String> = emptyList(),
) {
    val rideTags: List<RideTag> get() = tags.mapNotNull(RideTag::of)
}

/**
 * A rating as a NIP-25 reaction (kind 7) on the ride's address (#194): an `a` tag, a `rating` tag
 * with 1 to 5 and one `rt` tag per chosen label. The content is `+` or `-` so any Nostr client
 * shows it as a like or a dislike.
 */
object RatingEvent {
    const val KIND = 7
    const val MAX_BYTES = 2 * 1024

    fun draft(address: NostrAddress, stars: Int, tags: Collection<RideTag>): NostrDraft {
        require(stars in 1..5) { "Stars must be 1 to 5" }
        require(address.d.isNotBlank()) { "Bad ride address" }
        val list = buildList {
            add(listOf("a", address.coordinate))
            add(listOf("p", address.pubkey))
            add(listOf("k", address.kind.toString()))
            add(listOf("rating", stars.toString()))
            tags.distinct().sortedBy { it.ordinal }.forEach { add(listOf("rt", it.key)) }
            add(listOf("t", "rideplan"))
        }
        return NostrDraft(KIND, list, if (stars >= 3) "+" else "-")
    }

    /**
     * The rating inside [event] for the ride at [address], or null when it is not one: another
     * kind, another ride, stars outside 1 to 5, too big, or by the ride's own author (you cannot
     * rate your own ride). The signature is checked by the caller.
     */
    fun parse(event: NostrEvent, address: NostrAddress): RideRating? {
        if (event.kind != KIND || event.pubkey == address.pubkey) return null
        if (event.draft.toUnsignedJson(0).encodeToByteArray().size > MAX_BYTES) return null
        if (address.coordinate !in event.draft.tagValues("a")) return null
        val stars = event.tag("rating")?.toIntOrNull()?.takeIf { it in 1..5 } ?: return null
        val tags = event.draft.tagValues("rt").mapNotNull(RideTag::of).distinct().map { it.key }
        return RideRating(event.pubkey, event.id, event.createdAt, stars, tags)
    }
}

/** All the ratings of a ride, counted. */
data class RatingSummary(
    /** One vote per person: the newest. Followed people first, then the newest. */
    val votes: List<RideRating>,
    val count: Int,
    val average: Double?,
    /** Votes per star, index 0 = 1 star ... index 4 = 5 stars. */
    val perStar: List<Int>,
    val followedCount: Int,
    val followedAverage: Double?,
    /** Labels by how many riders chose them, most chosen first. */
    val tagCounts: List<Pair<RideTag, Int>>,
    /** The rating of the rider using the app, when there is one. */
    val mine: RideRating?,
)

object RideRatings {
    /** A person's latest vote replaces the earlier ones; a tie in time goes to the larger event id. */
    fun latestPerPerson(ratings: List<RideRating>): List<RideRating> =
        ratings.groupBy { it.pubkey }.values.map { votes ->
            votes.maxWithOrNull(compareBy<RideRating>({ it.createdAt }, { it.eventId }))!!
        }

    fun summarize(ratings: List<RideRating>, follows: Set<String>, me: String?): RatingSummary {
        val latest = latestPerPerson(ratings)
        val ordered = latest.sortedWith(
            compareByDescending<RideRating> { it.pubkey in follows }.thenByDescending { it.createdAt }.thenBy { it.eventId },
        )
        val perStar = List(5) { i -> latest.count { it.stars == i + 1 } }
        val followed = latest.filter { it.pubkey in follows }
        val tagCounts = RideTag.entries
            .map { tag -> tag to latest.count { r -> tag.key in r.tags } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
        return RatingSummary(
            votes = ordered,
            count = latest.size,
            average = average(latest),
            perStar = perStar,
            followedCount = followed.size,
            followedAverage = average(followed),
            tagCounts = tagCounts,
            mine = me?.let { m -> latest.firstOrNull { it.pubkey == m } },
        )
    }

    private fun average(list: List<RideRating>): Double? =
        if (list.isEmpty()) null else list.sumOf { it.stars }.toDouble() / list.size
}
