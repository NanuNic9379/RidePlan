package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupChoiceTest {
    private val ids = listOf("g-new", "g-weekend", "g-alex")
    private val options = listOf(GroupOption("g-new", "Alex's crew", 2), GroupOption("g-weekend", "Weekend riders", 5))

    @Test
    fun theRidesOwnGroupComesFirst() {
        assertEquals(GroupChoice.Existing("g-alex"), preselectedGroup(ids, attachedId = "g-alex", lastUsedId = "g-weekend"))
    }

    @Test
    fun theGroupSharedWithLastComesNext() {
        assertEquals(GroupChoice.Existing("g-weekend"), preselectedGroup(ids, attachedId = null, lastUsedId = "g-weekend"))
    }

    @Test
    fun aForgottenGroupFallsBackToTheNewestOne() {
        assertEquals(GroupChoice.Existing("g-new"), preselectedGroup(ids, attachedId = "gone", lastUsedId = "gone-too"))
        assertEquals(GroupChoice.Existing("g-new"), preselectedGroup(ids, null, null))
    }

    @Test
    fun withoutGroupsItIsANewOne() {
        assertEquals(GroupChoice.New, preselectedGroup(emptyList(), null, "g-weekend"))
    }

    @Test
    fun theButtonNamesOnlyAGroupThatExists() {
        assertEquals("Weekend riders", chosenGroupName(options, GroupChoice.Existing("g-weekend")))
        assertNull(chosenGroupName(options, GroupChoice.Existing("gone")))
        assertNull(chosenGroupName(options, GroupChoice.New))
    }

    @Test
    fun theOldGroupLosesTheRideOnlyWhenAnotherIsChosen() {
        assertFalse(leavesGroup(null, GroupChoice.New))
        assertFalse(leavesGroup("g-weekend", GroupChoice.Existing("g-weekend")))
        assertTrue(leavesGroup("g-weekend", GroupChoice.Existing("g-alex")))
        assertTrue(leavesGroup("g-weekend", GroupChoice.New))
    }
}
