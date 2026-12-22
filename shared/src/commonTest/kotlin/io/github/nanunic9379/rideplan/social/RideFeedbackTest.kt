package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RideFeedbackTest {
    private val author = "a".repeat(64)
    private val ride = NostrAddress(RideEvent.KIND, author, "ride-1")

    private fun key(c: Char) = c.toString().repeat(64)

    private fun event(draft: NostrDraft, pubkey: String = key('b'), at: Long = 100, id: String = "e".repeat(64)) =
        NostrEvent(id, pubkey, at, draft.kind, draft.tags, draft.content, "c".repeat(128))

    @Test
    fun ratingIsAReactionWithStarsAndTags() {
        val draft = RatingEvent.draft(ride, 4, listOf(RideTag.VIEWS, RideTag.NICE_ROAD, RideTag.VIEWS))
        assertEquals(7, draft.kind)
        assertEquals("+", draft.content)
        assertEquals(listOf(ride.coordinate), draft.tagValues("a"))
        assertEquals("4", draft.tag("rating"))
        assertEquals(listOf("nice_road", "views"), draft.tagValues("rt"))
        assertEquals("-", RatingEvent.draft(ride, 2, emptyList()).content)
    }

    @Test
    fun ratingNeedsOneToFiveStars() {
        assertFailsWith<IllegalArgumentException> { RatingEvent.draft(ride, 0, emptyList()) }
        assertFailsWith<IllegalArgumentException> { RatingEvent.draft(ride, 6, emptyList()) }
    }

    @Test
    fun ratingRoundTrips() {
        val parsed = RatingEvent.parse(event(RatingEvent.draft(ride, 5, listOf(RideTag.AVOID_WET))), ride)!!
        assertEquals(5, parsed.stars)
        assertEquals(listOf("avoid_wet"), parsed.tags)
        assertEquals(key('b'), parsed.pubkey)
    }

    @Test
    fun ratingOfAnotherRideOrKindOrBadStarsIsIgnored() {
        val other = ride.copy(d = "ride-2")
        assertNull(RatingEvent.parse(event(RatingEvent.draft(other, 4, emptyList())), ride))
        val note = event(RatingEvent.draft(ride, 4, emptyList())).let { it.copy(kind = 1) }
        assertNull(RatingEvent.parse(note, ride))
        val bad = NostrDraft(7, listOf(listOf("a", ride.coordinate), listOf("rating", "9")), "+")
        assertNull(RatingEvent.parse(event(bad), ride))
        val missing = NostrDraft(7, listOf(listOf("a", ride.coordinate)), "+")
        assertNull(RatingEvent.parse(event(missing), ride))
    }

    @Test
    fun theAuthorCannotRateTheirOwnRide() {
        assertNull(RatingEvent.parse(event(RatingEvent.draft(ride, 5, emptyList()), pubkey = author), ride))
    }

    @Test
    fun anUnknownTagIsDropped() {
        val draft = NostrDraft(7, listOf(listOf("a", ride.coordinate), listOf("rating", "3"), listOf("rt", "views"), listOf("rt", "nonsense")), "+")
        assertEquals(listOf("views"), RatingEvent.parse(event(draft), ride)!!.tags)
    }

    private fun vote(who: Char, stars: Int, at: Long, id: Char = who, tags: List<String> = emptyList()) =
        RideRating(key(who), key(id), at, stars, tags)

    @Test
    fun theLatestVoteOfAPersonReplacesTheEarlierOnes() {
        val votes = listOf(vote('b', 1, 100, id = '1'), vote('b', 5, 300, id = '2'), vote('b', 3, 200, id = '3'), vote('c', 4, 50))
        val summary = RideRatings.summarize(votes, emptySet(), null)
        assertEquals(2, summary.count)
        assertEquals(listOf(0, 0, 0, 1, 1), summary.perStar)
        assertEquals(4.5, summary.average)
        assertEquals(5, summary.votes.first { it.pubkey == key('b') }.stars)
    }

    @Test
    fun sameSecondGoesToTheLargerEventId() {
        val a = vote('b', 2, 100, id = '1')
        val b = vote('b', 4, 100, id = '2')
        assertEquals(4, RideRatings.latestPerPerson(listOf(a, b)).single().stars)
        assertEquals(4, RideRatings.latestPerPerson(listOf(b, a)).single().stars)
    }

    @Test
    fun votesOfPeopleYouFollowComeFirstAndAreAveragedApart() {
        val votes = listOf(vote('b', 2, 500), vote('c', 5, 100), vote('d', 4, 200, tags = listOf("views")), vote('e', 5, 300, tags = listOf("views", "nice_road")))
        val summary = RideRatings.summarize(votes, setOf(key('c'), key('d')), key('e'))
        assertEquals(listOf(key('d'), key('c')), summary.votes.take(2).map { it.pubkey })
        assertEquals(2, summary.followedCount)
        assertEquals(4.5, summary.followedAverage)
        assertEquals(4.0, summary.average)
        assertEquals(RideTag.VIEWS to 2, summary.tagCounts.first())
        assertEquals(5, summary.mine?.stars)
    }

    @Test
    fun noVotesMeansNoAverage() {
        val summary = RideRatings.summarize(emptyList(), emptySet(), null)
        assertEquals(0, summary.count)
        assertNull(summary.average)
        assertNull(summary.followedAverage)
        assertNull(summary.mine)
    }

    @Test
    fun commentFollowsNip22WithTheRideAsRoot() {
        val draft = CommentEvent.draft(ride, "  Road resurfaced in October  ")
        assertEquals(1111, draft.kind)
        assertEquals("Road resurfaced in October", draft.content)
        assertEquals(ride.coordinate, draft.tag("A"))
        assertEquals("30455", draft.tag("K"))
        assertEquals(author, draft.tag("P"))
        assertEquals(ride.coordinate, draft.tag("a"))
        assertEquals("30455", draft.tag("k"))
    }

    @Test
    fun commentLengthIsLimitedToFiveHundred() {
        assertNotNull(CommentEvent.draft(ride, "x".repeat(500)))
        assertFailsWith<IllegalArgumentException> { CommentEvent.draft(ride, "x".repeat(501)) }
        assertFailsWith<IllegalArgumentException> { CommentEvent.draft(ride, "   ") }
    }

    @Test
    fun commentRoundTrips() {
        val parsed = CommentEvent.parse(event(CommentEvent.draft(ride, "Gravel after the second hairpin"), at = 777), ride)!!
        assertEquals("Gravel after the second hairpin", parsed.text)
        assertEquals(777L, parsed.createdAt)
        assertEquals(key('b'), parsed.pubkey)
    }

    @Test
    fun commentsOfOtherRidesRepliesAndEmptyOnesAreIgnored() {
        assertNull(CommentEvent.parse(event(CommentEvent.draft(ride.copy(d = "x"), "hi")), ride))
        val reply = NostrDraft(1111, CommentEvent.draft(ride, "hi").tags + listOf(listOf("e", key('f'))), "hi")
        assertNull(CommentEvent.parse(event(reply), ride))
        val empty = NostrDraft(1111, CommentEvent.draft(ride, "hi").tags, "  ")
        assertNull(CommentEvent.parse(event(empty), ride))
        assertNull(CommentEvent.parse(event(CommentEvent.draft(ride, "hi")).copy(kind = 1), ride))
    }

    @Test
    fun longReceivedCommentIsCut() {
        val long = NostrDraft(1111, CommentEvent.draft(ride, "hi").tags, "y".repeat(900))
        assertEquals(500, CommentEvent.parse(event(long), ride)!!.text.length)
    }

    @Test
    fun commentsOfPeopleYouFollowComeFirstThenNewest() {
        val list = listOf(
            RideComment("1".repeat(64), key('b'), 500, "stranger new"),
            RideComment("2".repeat(64), key('c'), 100, "friend old"),
            RideComment("3".repeat(64), key('d'), 400, "stranger older"),
            RideComment("4".repeat(64), key('e'), 300, "friend new"),
        )
        val ordered = CommentEvent.order(list, setOf(key('c'), key('e')))
        assertEquals(listOf("friend new", "friend old", "stranger new", "stranger older"), ordered.map { it.text })
    }

    @Test
    fun deletedCommentsAndDuplicatesAreHidden() {
        val a = RideComment("1".repeat(64), key('b'), 1, "a")
        val b = RideComment("2".repeat(64), key('c'), 2, "b")
        assertEquals(listOf("b"), CommentEvent.order(listOf(a, b, b), emptySet(), hidden = setOf(a.id)).map { it.text })
    }

    @Test
    fun deletingACommentAsksWithEAndK() {
        val id = "9".repeat(64)
        val draft = Nip09.forEvent(id, 1111)
        assertEquals(5, draft.kind)
        assertEquals(id, draft.tag("e"))
        assertEquals("1111", draft.tag("k"))
        assertFailsWith<IllegalArgumentException> { Nip09.forEvent("nope", 1111) }
    }

    @Test
    fun contactListGivesTheFollowedKeys() {
        val me = key('b')
        val tags = listOf(listOf("p", key('c')), listOf("p", "short"), listOf("e", key('d')), listOf("p", key('e'), "wss://x"))
        val list = NostrEvent("e".repeat(64), me, 1, 3, tags, "", "c".repeat(128))
        assertEquals(setOf(key('c'), key('e')), ContactList.follows(list, me))
        assertNull(ContactList.follows(list, key('f')))
    }

    @Test
    fun filterSendsTagQueries() {
        val json = NostrFilter(kinds = listOf(1111), tags = mapOf("A" to listOf("30455:x:y")), limit = 10).toJson()
        assertEquals("{\"kinds\":[1111],\"#A\":[\"30455:x:y\"],\"limit\":10}", json)
    }

    @Test
    fun moderationHookDefaultsToShowEverything() {
        val e = event(CommentEvent.draft(ride, "hi"))
        assertTrue(FeedbackFilter.AllowAll.allow(e))
        assertFalse(FeedbackFilter { _, author -> if (author == e.pubkey) HiddenReason.MUTED else null }.allow(e))
    }

    private fun saved(id: String, ridden: List<Long>) = SavedRide(id = id, name = "Giau", savedAt = 0, km = 29.0, source = "x", stops = emptyList(), ridden = ridden)

    private fun data(followedId: String = "r1", asked: List<String> = emptyList(), rated: Map<String, RideRating> = emptyMap(), ask: Boolean = true, ratings: Boolean = true) =
        SocialData(
            enabled = true,
            signer = SignerInfo(key('b'), "pkg"),
            followed = listOf(FollowedRide(followedId, RideEvent.KIND, author, "ride-1")),
            ratingAsked = asked, myRatings = rated, askAfterRide = ask, ratings = ratings,
        )

    private val now = 100L * 24 * 3600 * 1000

    @Test
    fun asksAboutARecentlyRiddenFollowedRideOnce() {
        val rides = listOf(saved("r1", listOf(now - 1000)))
        assertEquals("r1", RatingPrompt.pick(rides, data(), now)?.saved?.id)
        assertEquals(ride.coordinate, RatingPrompt.pick(rides, data(), now)?.address?.coordinate)
        assertNull(RatingPrompt.pick(rides, data(asked = listOf(ride.coordinate)), now))
    }

    @Test
    fun neverAsksWhenOffRatedOldOrNotRidden() {
        val rides = listOf(saved("r1", listOf(now - 1000)))
        assertNull(RatingPrompt.pick(rides, data(ask = false), now))
        assertNull(RatingPrompt.pick(rides, data(ratings = false), now))
        assertNull(RatingPrompt.pick(rides, data(rated = mapOf(ride.coordinate to RideRating(key('b'), key('1'), 1, 4))), now))
        assertNull(RatingPrompt.pick(listOf(saved("r1", listOf(now - RatingPrompt.WINDOW_MS - 1))), data(), now))
        assertNull(RatingPrompt.pick(listOf(saved("r1", emptyList())), data(), now))
        assertNull(RatingPrompt.pick(listOf(saved("other", listOf(now - 1000))), data(), now))
    }

    @Test
    fun theSwitchesAreOnByDefault() {
        val d = SocialData()
        assertTrue(d.ratings && d.askAfterRide && d.comments)
        assertNull(RatingPrompt.pick(listOf(saved("r1", listOf(now))), d, now))
    }
}
