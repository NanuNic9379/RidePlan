package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Relays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GroupRelaysTest {
    private val defaults = Relays.DEFAULTS.map { it.url }

    @Test
    fun twoRidersWithDifferentRelaysAlwaysShareTheDefaults() {
        val a = GroupRelays.forGroup(listOf("wss://relay-a.example.org"))
        val b = GroupRelays.forGroup(listOf("wss://relay-b.example.org", "wss://relay-c.example.org"))
        assertTrue(a.intersect(b.toSet()).containsAll(defaults))
        assertTrue("wss://relay-a.example.org" in a && "wss://relay-b.example.org" in b)
    }

    @Test
    fun ownRelaysComeFirstAndNothingRepeats() {
        val own = listOf("wss://relay-a.example.org", defaults.first(), "WSS://Relay-A.example.org/")
        val set = GroupRelays.forGroup(own)
        assertEquals("wss://relay-a.example.org", set.first())
        assertEquals(set.distinct(), set)
        assertEquals(1 + defaults.size, set.size)
    }

    @Test
    fun noRelayOfTheRiderMeansNoSharing() {
        assertEquals(emptyList(), GroupRelays.forGroup(emptyList()))
        assertEquals(emptyList(), GroupRelays.forGroup(listOf("ws://insecure.example.org", "not a relay")))
    }
}
