package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.RouteLine
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FriendsStateTest {
    /** A straight road north, about 55 km: one degree of latitude is ~111.2 km. */
    private val route = RouteLine((0..50).map { LatLon(it * 0.01, 0.0) })
    private val metresPerDeg = 111_195.0

    private fun at(km: Double) = LatLon(km * 1000 / metresPerDeg, 0.0)

    private fun pos(id: String, km: Double, at: Long, stopped: Boolean = false, lonOffset: Double = 0.0) =
        FriendPosition(id, id.replaceFirstChar { it.uppercase() }, km * 1000 / metresPerDeg, lonOffset, if (stopped) 0 else 60, stopped, at)

    private fun FriendsState.at(myKm: Double?, now: Long) =
        update(myKm?.let { at(it) }, myKm?.let { it * 1000 }, route, now)

    @Test fun keepsTheLatestPositionPerFriend() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 10.0, 1_000), pos("anna", 11.5, 5_000)))
        s.receive(listOf(pos("anna", 11.0, 3_000))) // late, older: ignored
        val f = s.at(10.0, 6_000).friends.single()
        assertEquals(1_000, f.ageMs)
        assertEquals(1_500.0, f.gapM!!, 30.0)
        assertEquals(1_500.0, f.straightM!!, 30.0)
        assertEquals("A", f.initial)
    }

    @Test fun aheadAndBehindAlongTheRoute() {
        val s = FriendsState()
        s.receive(listOf(pos("ahead", 15.0, 0), pos("behind", 7.0, 0)))
        val friends = s.at(10.0, 1_000).friends
        assertEquals(listOf("ahead", "behind"), friends.map { it.id })
        assertTrue(friends[0].gapM!! > 4_900)
        assertTrue(friends[1].gapM!! < -2_900)
    }

    @Test fun offTheRouteOnlyTheStraightDistance() {
        val s = FriendsState()
        // ~11 km east of the road.
        s.receive(listOf(pos("lost", 10.0, 0, lonOffset = 0.1)))
        val f = s.at(10.0, 1_000).friends.single()
        assertNull(f.gapM)
        assertNotNull(f.straightM)
        // You off the route: no along distance either.
        s.receive(listOf(pos("lost", 10.0, 2_000)))
        assertNull(s.update(at(10.0), null, route, 3_000).friends.single().gapM)
    }

    @Test fun staleThenHidden() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 10.0, 0)))
        assertFalse(s.at(10.0, 60_000).friends.single().stale)
        assertTrue(s.at(10.0, 3 * 60_000).friends.single().stale)
        assertTrue(s.at(10.0, 16 * 60_000).friends.isEmpty())
    }

    @Test fun stoppedWarnsOncePerStop() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 11.0, 0, stopped = true)))
        assertTrue(s.at(10.0, 60_000).warnings.isEmpty())
        // Still stopped, kept sending.
        s.receive(listOf(pos("anna", 11.0, 120_000, stopped = true)))
        val w = s.at(10.0, 160_000).warnings.single()
        assertIs<FriendWarning.Stopped>(w)
        assertEquals("Anna", w.nickname)
        s.receive(listOf(pos("anna", 11.0, 170_000, stopped = true)))
        assertTrue(s.at(10.0, 200_000).warnings.isEmpty())
        assertTrue(s.at(10.0, 220_000).warnings.isEmpty())
        // Moves, then stops again much later: a new stop, a new warning.
        s.receive(listOf(pos("anna", 11.5, 230_000)))
        assertTrue(s.at(10.0, 235_000).warnings.isEmpty())
        s.receive(listOf(pos("anna", 11.5, 15 * 60_000L, stopped = true)))
        s.receive(listOf(pos("anna", 11.5, 18 * 60_000L, stopped = true)))
        assertIs<FriendWarning.Stopped>(s.at(10.5, 18 * 60_000L).warnings.single())
    }

    @Test fun noStoppedWarningWhenTogether() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 10.05, 0, stopped = true)))
        s.receive(listOf(pos("anna", 10.05, 200_000, stopped = true)))
        assertTrue(s.at(10.0, 200_000).warnings.isEmpty())
    }

    @Test fun youFellBehindAfterTheHoldOnly() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 15.0, 0), pos("bob", 15.5, 0)))
        // 5 km behind, but a red light must not trigger it straight away.
        assertTrue(s.at(10.0, 1_000).warnings.isEmpty())
        s.receive(listOf(pos("anna", 15.2, 20_000), pos("bob", 15.7, 20_000)))
        assertTrue(s.at(10.0, 20_000).warnings.isEmpty())
        s.receive(listOf(pos("anna", 15.4, 35_000), pos("bob", 15.9, 35_000)))
        val w = s.at(10.0, 35_000).warnings.single()
        assertIs<FriendWarning.YouFellBehind>(w)
        assertEquals(5_400.0, w.gapM, 50.0)
        // Not repeated while still behind.
        s.receive(listOf(pos("anna", 15.6, 60_000), pos("bob", 16.1, 60_000)))
        assertTrue(s.at(10.5, 60_000).warnings.isEmpty())
    }

    @Test fun youFellBehindNotWhenSomeoneIsWithYou() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 15.0, 0), pos("bob", 9.8, 0)))
        assertTrue(s.at(10.0, 0).warnings.isEmpty())
        s.receive(listOf(pos("anna", 15.0, 40_000), pos("bob", 9.8, 40_000)))
        assertTrue(s.at(10.0, 40_000).warnings.none { it is FriendWarning.YouFellBehind })
    }

    @Test fun leaderSeesWhoFellBehind() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 9.7, 0), pos("bob", 6.0, 0)))
        assertTrue(s.at(10.0, 0).warnings.isEmpty())
        s.receive(listOf(pos("anna", 9.7, 31_000), pos("bob", 6.0, 31_000)))
        val w = s.at(10.0, 31_000).warnings.single()
        assertIs<FriendWarning.FellBehind>(w)
        assertEquals("bob", w.id)
        assertEquals(3_700.0, w.gapM, 50.0)
        // Bob catches up, falls behind again: within the repeat time it stays quiet.
        s.receive(listOf(pos("anna", 9.7, 60_000), pos("bob", 9.5, 60_000)))
        assertTrue(s.at(10.0, 60_000).warnings.isEmpty())
        s.receive(listOf(pos("anna", 12.7, 90_000), pos("bob", 9.5, 90_000)))
        s.at(13.0, 90_000)
        s.receive(listOf(pos("anna", 12.7, 125_000), pos("bob", 9.5, 125_000)))
        assertTrue(s.at(13.0, 125_000).warnings.isEmpty())
        // After it, said again.
        s.receive(listOf(pos("anna", 12.7, 12 * 60_000L), pos("bob", 9.5, 12 * 60_000L)))
        assertEquals("bob", (s.at(13.0, 12 * 60_000L).warnings.single() as FriendWarning.FellBehind).id)
    }

    @Test fun staleFriendsDoNotSplitTheGroup() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 2.0, 0)))
        s.at(10.0, 0)
        assertTrue(s.at(10.0, 5 * 60_000).warnings.isEmpty())
    }

    @Test fun clearForgetsEverything() {
        val s = FriendsState()
        s.receive(listOf(pos("anna", 2.0, 0)))
        s.clear()
        assertTrue(s.at(10.0, 0).friends.isEmpty())
    }

    @Test fun markersJsonEscapesNicknames() {
        val f = FriendView("x", "Jo \"Speedy\" \\ O", LatLon(45.0, 9.0), null, false, 0, stale = true, straightM = null, gapM = null)
        val json = friendsJson(listOf(f)) { it.nickname }
        assertTrue(json.contains(""""l":"Jo \"Speedy\" \\ O""""), json)
        assertTrue(json.contains(""""i":"J""""))
        assertTrue(json.contains(""""s":"1""""))
        assertTrue(json.contains("[9.0,45.0]"))
        assertEquals("?", f.copy(nickname = "  ").initial)
    }

    @Test fun minutes() {
        assertEquals(0, ageMinutes(59_999))
        assertEquals(2, ageMinutes(150_000))
        assertEquals(0, ageMinutes(-5))
    }
}
