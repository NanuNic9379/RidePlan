package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GoThereTest {
    private fun view(id: String) = FriendView(
        id = id, nickname = "Alex", point = LatLon(45.0, 9.0), speedKmh = 40, stopped = false,
        ageMs = 5_000, stale = false, straightM = 1_000.0, gapM = null,
    )

    private fun info(id: String, group: String?) = MemberCardInfo(view(id), group, group?.let { "Weekend riders" })

    @Test
    fun switchOffKeepsAPlainRoute() {
        assertNull(GoThere.targetFor(false, info("g-1:abc", "g-1")))
        assertNull(GoThere.shareGroup(false, info("g-1:abc", "g-1")))
    }

    @Test
    fun aMemberWithoutAGroupSharesWithNobody() {
        assertNull(GoThere.targetFor(true, info("abc", null)))
    }

    @Test
    fun sharesOnlyWithTheMembersOwnGroup() {
        val t = GoThere.targetFor(true, info("g-1:abc", "g-1"))!!
        assertEquals("g-1", t.groupId)
        assertEquals("abc", t.memberId)
        assertEquals("Alex", t.nickname)
        assertEquals(LatLon(45.0, 9.0), t.target)
    }

    @Test
    fun aRideFriendKeepsItsOwnId() {
        assertEquals("abc", GoThere.targetFor(true, info("abc", "ride-1"))!!.memberId)
    }

    @Test
    fun memberKeyStripsOnlyTheOwnGroupPrefix() {
        assertEquals("abc", GoThere.memberKey("g-1:abc", "g-1"))
        assertEquals("g-2:abc", GoThere.memberKey("g-2:abc", "g-1"))
    }

    @Test
    fun blankGroupIdIsNoGroup() {
        assertNull(GoThere.shareGroup(true, info("abc", " ")))
    }

    @Test
    fun aTripToTheStartAndATripWhileSharingKeepTheGroup() {
        val groups = setOf("ride", "last")
        fun pick(goThere: String? = null, approach: String? = null, saved: String? = null, shared: String? = null) =
            GoThere.navigationGroup(goThere, approach, saved, shared) { it in groups }
        assertEquals("ride", pick(approach = "ride", shared = "last"))
        assertEquals("ride", pick(saved = "ride", shared = "last"))
        assertEquals("last", pick(shared = "last"))
        assertEquals("last", pick(saved = "alone", shared = "last"))
        assertEquals("alone", pick(saved = "alone"))
        assertEquals("member", pick(goThere = "member", saved = "ride"))
        assertEquals(null, pick())
    }
}
