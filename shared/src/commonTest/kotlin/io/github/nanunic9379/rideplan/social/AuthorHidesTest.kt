package io.github.nanunic9379.rideplan.social

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthorHidesTest {
    private fun key(c: Char) = c.toString().repeat(64)
    private val author = key('a')
    private val coordinate = "30078:$author:giau"
    private val c1 = key('1')
    private val c2 = key('2')

    private fun event(draft: NostrDraft, pubkey: String = author, at: Long = 100) =
        NostrEvent(key('f'), pubkey, at, draft.kind, draft.tags, draft.content, "c".repeat(128))

    @Test
    fun theListIsAReplaceableSetForOneRide() {
        val draft = AuthorHides.draft(coordinate, listOf(c1, c2, c1, "nonsense"))
        assertEquals(30000, draft.kind)
        assertEquals(AuthorHides.dTag(coordinate), draft.tag("d"))
        assertEquals(listOf(coordinate), draft.tagValues("a"))
        assertEquals(listOf(c1, c2), draft.tagValues("e"))
    }

    @Test
    fun onlyTheRideAuthorsListForThatRideCounts() {
        val list = event(AuthorHides.draft(coordinate, listOf(c1)))
        assertEquals(setOf(c1), AuthorHides.hiddenIds(list, coordinate, author))
        // Someone else's list, or a list of another ride, hides nothing.
        assertNull(AuthorHides.hiddenIds(event(AuthorHides.draft(coordinate, listOf(c1)), pubkey = key('b')), coordinate, author))
        assertNull(AuthorHides.hiddenIds(list, "30078:$author:other", author))
        assertNull(AuthorHides.hiddenIds(event(NostrDraft(1, emptyList(), "x")), coordinate, author))
    }

    @Test
    fun theNewestListWinsSoUndoWorks() {
        val old = event(AuthorHides.draft(coordinate, listOf(c1, c2)), at = 100)
        val newer = event(AuthorHides.draft(coordinate, listOf(c2)), at = 200)
        assertEquals(setOf(c2), AuthorHides.latest(listOf(old, newer), coordinate, author))
        assertTrue(AuthorHides.latest(listOf(event(AuthorHides.draft(coordinate, emptyList()), at = 300), old), coordinate, author).isEmpty())
        assertTrue(AuthorHides.latest(emptyList(), coordinate, author).isEmpty())
    }

    @Test
    fun theListIsCappedAtTwoHundredComments() {
        val many = (1..300).map { it.toString(16).padStart(64, '0') }
        assertEquals(AuthorHides.MAX_COMMENTS, AuthorHides.draft(coordinate, many).tagValues("e").size)
    }

    @Test
    fun theSwitchIsOnByDefaultAndTheOwnListIsKeptPerRide() {
        val store = SocialStore(read = { null }, write = {})
        val m = Moderation(store) { 1L }
        assertTrue(m.data.followAuthors)
        m.setOwnHidden(coordinate, listOf(c1))
        assertEquals(listOf(c1), m.ownHiddenFor(coordinate))
        assertTrue(m.ownHiddenFor("30078:$author:other").isEmpty())
        m.setOwnHidden(coordinate, emptyList())
        assertTrue(m.data.ownHidden.isEmpty())
        m.setFollowAuthors(false)
        assertEquals(false, m.data.followAuthors)
    }
}
