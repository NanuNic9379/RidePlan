package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.profile.RideSelection
import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.social.SocialData
import io.github.nanunic9379.rideplan.social.SocialStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Leaving several groups together, with Undo, and the selection that follows the list. */
class LeaveGroupsTest {
    private var writes = 0
    private val store = SocialStore({ null }, { writes++ })
    private val groups = RideGroups(store, now = { 1L })

    private class Undo {
        var message: String? = null
        var action: (() -> Unit)? = null
        val fn: (String, () -> Unit) -> Unit = { m, a -> message = m; action = a }
    }

    /** Four groups, newest first: d, c, b, a. */
    private fun four(): List<String> {
        val ids = listOf("a", "b", "c", "d").map { groups.create(it, "Nico").groupId }
        writes = 0
        return ids.reversed()
    }

    @Test
    fun leavesTheSelectedGroupsInOneWriteAndKeepsTheOthers() {
        val (d, c, b, a) = four()
        val undo = Undo()
        leaveSelectedGroups(groups, setOf(c, a), null, {}, "Left 2 groups", undo.fn)
        assertEquals(listOf(d, b), groups.all().map { it.groupId })
        assertEquals(1, writes, "one store write for the whole batch")
        assertEquals("Left 2 groups", undo.message)
    }

    @Test
    fun sharingToASelectedGroupStopsBeforeItsKeyIsGone() {
        val (d, c, _, _) = four()
        var stoppedWhileHeld: Boolean? = null
        leaveSelectedGroups(groups, setOf(d, c), sharingGroupId = c, stopSharing = { stoppedWhileHeld = groups.byId(c) != null }, message = "m", undoSnackbar = Undo().fn)
        assertEquals(true, stoppedWhileHeld, "the sharing ends first, while the group is still held")
        assertTrue(groups.all().none { it.groupId == c })
    }

    @Test
    fun sharingToAnotherGroupIsNotTouched() {
        val (d, c, b, _) = four()
        var stopped = false
        leaveSelectedGroups(groups, setOf(d, c), sharingGroupId = b, stopSharing = { stopped = true }, message = "m", undoSnackbar = Undo().fn)
        assertFalse(stopped)
    }

    @Test
    fun undoPutsTheGroupsBackInTheirPlacesWithLinksAndNames() {
        val (d, c, b, a) = four()
        groups.attach("ride-1", c)
        groups.noteMembers(b, listOf("Anna", "Luca"))
        val before = store.data
        val undo = Undo()
        leaveSelectedGroups(groups, setOf(c, b), null, {}, "m", undo.fn)
        assertEquals(listOf(d, a), groups.all().map { it.groupId })
        assertNull(groups.groupFor("ride-1"))
        undo.action!!()
        assertEquals(listOf(d, c, b, a), groups.all().map { it.groupId })
        assertEquals(before, store.data)
    }

    @Test
    fun undoDoesNotLinkARideThatWentAwayMeanwhile() {
        val (_, c, _, _) = four()
        groups.attach("ride-1", c)
        groups.attach("ride-2", c)
        val undo = Undo()
        leaveSelectedGroups(groups, setOf(c), null, {}, "m", undo.fn, rideIds = setOf("ride-1", "ride-2"))
        // Same snapshot, but ride-2 was deleted before Undo.
        val again = RideGroups(SocialStore({ null }, {}), now = { 1L })
        val g = again.create("x", "n")
        again.attach("r1", g.groupId)
        again.attach("r2", g.groupId)
        val snapshot = assertNotNull(again.leaveGroups(setOf(g.groupId)))
        again.restore(snapshot, rideIds = setOf("r1"))
        assertEquals(listOf("r1"), again.ridesOf(g.groupId))
    }

    @Test
    fun undoDoesNotBringBackAGroupThatIsAlreadyThere() {
        val (_, c, _, _) = four()
        val undo = Undo()
        leaveSelectedGroups(groups, setOf(c), null, {}, "m", undo.fn)
        undo.action!!()
        undo.action!!()
        assertEquals(1, groups.all().count { it.groupId == c })
    }

    @Test
    fun groupsThatAreNotHeldAreIgnored() {
        four()
        val undo = Undo()
        leaveSelectedGroups(groups, setOf("g-nope"), null, {}, "m", undo.fn)
        assertNull(undo.message, "nothing left, nothing to undo")
        assertEquals(0, writes)
    }

    @Test
    fun theSelectionLosesGroupsThatDisappear() {
        val (d, c, b, a) = four()
        val picked = RideSelection().toggle(c).toggle(a).toggle(d)
        groups.leaveGroups(setOf(c))
        val pruned = picked.keepOnly(groups.all().mapTo(HashSet()) { it.groupId })
        assertEquals(setOf(a, d), pruned.ids)
        assertTrue(pruned.active)
        groups.leaveGroups(setOf(a, d))
        val none = pruned.keepOnly(groups.all().mapTo(HashSet()) { it.groupId })
        assertFalse(none.active, "the last picked group went away: the selection ends")
        assertTrue(b in groups.all().map { it.groupId })
    }
}
