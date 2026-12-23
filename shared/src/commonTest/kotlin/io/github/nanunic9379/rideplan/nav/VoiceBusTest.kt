package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.HairpinWarningMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VoiceBusTest {
    private class FakeSpeaker : VoiceSpeaker {
        val said = mutableListOf<String>()
        override fun speak(text: String) { said += text }
        override fun speakThen(text: String, onDone: () -> Unit) { said += text; onDone() }
    }

    private val speaker = FakeSpeaker()
    private var now = 0L
    private var along: Double? = 0.0
    private var muted = false
    private val bus = VoiceBus(speaker, { now }, { along }, { muted })

    @Test
    fun `priority orders waiting lines and turns come before trip hints`() {
        bus.say("sunset", VoiceKind.SUNSET) // spoken at once: nothing before it
        bus.say("cold", VoiceKind.COLD) // spaced: waits
        bus.say("camera", VoiceKind.CAMERA)
        bus.say("turn", VoiceKind.TURN)
        assertEquals(listOf("sunset", "camera", "turn"), speaker.said)
        now += VoiceBus.MIN_GAP_MS
        bus.pump()
        assertEquals(listOf("sunset", "camera", "turn", "cold"), speaker.said)
    }

    @Test
    fun `safety waits behind nothing and info waits behind trip`() {
        bus.say("first", VoiceKind.BREAK)
        bus.say("group", VoiceKind.GROUP)
        bus.say("cold", VoiceKind.COLD)
        bus.say("range", VoiceKind.LOW_RANGE)
        assertEquals(listOf("first", "range"), speaker.said)
        now += VoiceBus.MIN_GAP_MS
        bus.pump()
        // Same priority: first come, first said.
        assertEquals(listOf("first", "range", "group"), speaker.said)
    }

    @Test
    fun `a line whose place was passed is dropped, not said late`() {
        bus.say("turn", VoiceKind.TURN)
        bus.say("hint", VoiceKind.COLD, validUntilAlongM = 500.0)
        assertEquals(1, bus.pending)
        along = 600.0
        now += VoiceBus.MIN_GAP_MS
        bus.pump()
        assertEquals(listOf("turn"), speaker.said)
        assertEquals(0, bus.pending)
    }

    @Test
    fun `a trip line that waited too long is dropped`() {
        bus.say("turn", VoiceKind.TURN)
        bus.say("hint", VoiceKind.SUNSET, maxAgeMs = 3_000)
        now += VoiceBus.MIN_GAP_MS
        bus.pump()
        assertEquals(listOf("turn"), speaker.said)
    }

    @Test
    fun `trip lines keep the minimum gap but turns and cameras do not`() {
        bus.say("a", VoiceKind.BREAK)
        now += 1_000
        bus.say("b", VoiceKind.BREAK)
        bus.say("c", VoiceKind.CAMERA)
        assertEquals(listOf("a", "c"), speaker.said)
        now += VoiceBus.MIN_GAP_MS
        bus.pump()
        assertEquals(listOf("a", "c", "b"), speaker.said)
    }

    @Test
    fun `a once-per-ride key is said once, also after a re-route`() {
        assertTrue(bus.say("cold", VoiceKind.COLD, key = "cold"))
        now += VoiceBus.MIN_GAP_MS
        // The route is recomputed ("Add fuel stop"): the session, and the bus with it, stays.
        assertFalse(bus.say("cold", VoiceKind.COLD, key = "cold"))
        assertEquals(listOf("cold"), speaker.said)
    }

    @Test
    fun `clearing a key family lets only it speak again`() {
        bus.say("range", VoiceKind.LOW_RANGE, key = "fuel:a")
        bus.say("cold", VoiceKind.COLD, key = "cold")
        bus.clearOnce("fuel:")
        assertTrue(bus.say("range again", VoiceKind.LOW_RANGE, key = "fuel:a"))
        assertFalse(bus.say("cold again", VoiceKind.COLD, key = "cold"))
    }

    @Test
    fun `mute silences guidance but not the emergency or an answer`() {
        muted = true
        assertFalse(bus.say("turn", VoiceKind.TURN))
        assertFalse(bus.say("camera", VoiceKind.CAMERA))
        assertTrue(bus.say("crash in 10", VoiceKind.EMERGENCY))
        assertTrue(bus.say("done", VoiceKind.REPLY))
        assertEquals(listOf("crash in 10", "done"), speaker.said)
    }

    @Test
    fun `a muted once-line is used up like the old announced flags`() {
        muted = true
        bus.say("cold", VoiceKind.COLD, key = "cold")
        muted = false
        assertFalse(bus.say("cold", VoiceKind.COLD, key = "cold"))
        assertTrue(speaker.said.isEmpty())
    }

    @Test
    fun `muting forgets what waits`() {
        bus.say("a", VoiceKind.BREAK)
        bus.say("b", VoiceKind.BREAK)
        muted = true
        bus.clear()
        now += VoiceBus.MIN_GAP_MS
        bus.pump()
        assertEquals(listOf("a"), speaker.said)
    }

    @Test
    fun `the switches decide per kind`() {
        bus.settings = VoiceSettings(rideHints = false, roadCondition = false, groupWarnings = false, hairpin = HairpinWarningMode.SOUND)
        assertFalse(bus.say("cold", VoiceKind.COLD))
        assertFalse(bus.say("sunset", VoiceKind.SUNSET))
        assertFalse(bus.say("pothole", VoiceKind.CONDITION))
        assertFalse(bus.say("friend", VoiceKind.GROUP))
        assertFalse(bus.say("hairpin", VoiceKind.HAIRPIN))
        assertTrue(bus.say("camera", VoiceKind.CAMERA))
        bus.settings = VoiceSettings(roadCondition = true, hairpin = HairpinWarningMode.VOICE)
        assertTrue(bus.say("pothole", VoiceKind.CONDITION))
        assertTrue(bus.say("hairpin", VoiceKind.HAIRPIN))
    }

    @Test
    fun `an answer that waits for the rider is spoken with its callback`() {
        var done = false
        bus.sayThen("End?") { done = true }
        assertEquals(listOf("End?"), speaker.said)
        assertTrue(done)
    }
}
