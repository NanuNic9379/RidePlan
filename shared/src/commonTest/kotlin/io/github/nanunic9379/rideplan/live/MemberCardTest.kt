package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MemberCardTest {
    private fun view(id: String = "g1:a", approximate: Boolean = false, point: LatLon = LatLon(45.0, 9.0)) = FriendView(
        id = id, nickname = "Anna", point = point, speedKmh = null, stopped = false, ageMs = 0, stale = false,
        straightM = 500.0, gapM = null, approximate = approximate,
    )

    @Test
    fun exactPositionIsTheTarget() {
        val v = view(point = LatLon(45.1, 9.2))
        assertEquals(LatLon(45.1, 9.2), MemberCard.routeTarget(v))
        assertFalse(MemberCard.targetIsArea(v))
        assertTrue(MemberCard.showsDistance(v))
    }

    @Test
    fun areaTargetsItsCentreAndSaysSo() {
        val v = view(approximate = true, point = LatLon(45.05, 9.05))
        assertEquals(LatLon(45.05, 9.05), MemberCard.routeTarget(v))
        assertTrue(MemberCard.targetIsArea(v))
        assertFalse(MemberCard.showsDistance(v))
    }

    @Test
    fun openGroupOnlyWithAGroup() {
        assertTrue(MemberCard.canOpenGroup(MemberCardInfo(view(), "g1", "Crew")))
        assertFalse(MemberCard.canOpenGroup(MemberCardInfo(view())))
    }

    @Test
    fun findResolvesTheTappedMemberAndItsGroup() {
        val a = view("g1:a")
        val b = view("g2:b")
        val info = MemberCard.find("g2:b", listOf(a, b)) { v -> v.id.substringBefore(':') to "Group ${v.id.substringBefore(':')}" }
        assertEquals(b, info?.view)
        assertEquals("g2", info?.groupId)
        assertEquals("Group g2", info?.groupName)
    }

    @Test
    fun findIsNullForNothingTappedOrAMemberWhoLeft() {
        assertNull(MemberCard.find(null, listOf(view())) { null })
        assertNull(MemberCard.find("gone", listOf(view())) { null })
        assertNull(MemberCard.find("g1:a", listOf(view())) { null }?.groupId)
    }
}
