package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.RoutingRegion
import io.github.nanunic9379.rideplan.route.ValhallaRoute
import io.github.nanunic9379.rideplan.route.routed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Voice commands during navigation (#227): the microphone, the commands and the confirmation. */
class VoiceSessionTest {
    private val mPerDegLat = 6371008.8 * PI / 180
    private val mPerDegLon = mPerDegLat * cos(45.0 * PI / 180)
    private fun at(north: Double) = LatLon(45.0 + north / mPerDegLat, 9.0)
    private val shape = (0..30).map { at(it * 100.0) }
    private val region = RoutingRegion("test", listOf(8.0, 44.0, 10.0, 46.0), "test.tar.gz", 1, 1, "ab", "2026-11-22T21:00:00Z", "3.9.2")
    private val ride: Ride = Ride("test", emptyList(), listOf(Stop("Home", shape.first()), Stop("Bar", shape.last())), Ride.Source.GOOGLE_LINK)
        .routed(
            ValhallaRoute.Result(shape, 3.0, 300.0, listOf(Maneuver(1, "Head north.", 0, 30, km = 3.0, seconds = 300.0), Maneuver(4, "You have arrived.", 30, 30))),
            region,
        )

    private class Mic : VoiceInput {
        var next: VoiceResult = VoiceResult.NoSpeech
        var opened = 0
        override fun listen(language: String, onResult: (VoiceResult) -> Unit) { opened++; onResult(next) }
        override fun cancel() = Unit
    }

    private class Phone(val mic: Mic?) : NavigationPlatform {
        val said = mutableListOf<String>()
        var tones = 0
        override val voiceInput: VoiceInput? get() = mic
        override fun listeningTone() { tones++ }
        override suspend fun requestLocation() = true
        override fun startLocation(onFix: (Fix) -> Unit) = Unit
        override fun stopLocation() = Unit
        override fun speak(text: String) { said += text }
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) = Unit
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    @AfterTest
    fun cancelScope() = scope.cancel()

    private fun session(phone: Phone, ended: () -> Unit = {}) = NavigationSession(
        ride, phone, scope,
        say = { if (it is Announcement.Start) "Head north" else null },
        voiceSay = { r ->
            when (r) {
                is VoiceReply.HowFar -> "${r.remainingM.toInt()} m left"
                VoiceReply.ConfirmEnd -> "End navigation?"
                VoiceReply.Ending -> "Ending"
                VoiceReply.NotEnding -> "Continuing"
                VoiceReply.VoiceOn -> "Voice on"
                VoiceReply.NotUnderstood -> "Sorry"
                else -> null
            }
        },
        voiceLanguage = "en", onVoiceEnd = ended, clock = { now },
    )

    private fun say(s: NavigationSession, phone: Phone, text: String) {
        phone.mic!!.next = VoiceResult.Heard(text)
        s.listen()
    }

    @Test
    fun noMicrophoneWithoutAnOnDeviceRecognizer() {
        val phone = Phone(null)
        val s = session(phone)
        s.listen()
        assertFalse(s.listening)
        assertEquals(0, phone.tones)
    }

    @Test
    fun theMicrophoneOpensOnlyWhenAsked() {
        val phone = Phone(Mic())
        val s = session(phone)
        assertEquals(0, phone.mic!!.opened)
        s.listen()
        assertEquals(1, phone.mic.opened)
        assertEquals(1, phone.tones)
        assertFalse(s.listening)
    }

    @Test
    fun howFarAnswersWithWhatIsLeft() {
        val phone = Phone(Mic())
        val s = session(phone)
        s.start()
        s.onFix(Fix(shape.first(), 1000, speedMps = 10.0, accuracyM = 5.0))
        say(s, phone, "how far")
        assertTrue(phone.said.last().endsWith("m left"), phone.said.toString())
    }

    @Test
    fun muteIsSilentAndUnmuteAnswers() {
        val phone = Phone(Mic())
        val s = session(phone)
        say(s, phone, "mute")
        assertTrue(s.muted)
        assertTrue(phone.said.isEmpty())
        say(s, phone, "unmute")
        assertFalse(s.muted)
        assertEquals("Voice on", phone.said.last())
    }

    @Test
    fun repeatSaysTheLastInstructionAgain() {
        val phone = Phone(Mic())
        val s = session(phone)
        s.start()
        s.onFix(Fix(shape.first(), 1000, speedMps = 10.0, accuracyM = 5.0))
        val first = phone.said.size
        say(s, phone, "repeat")
        assertEquals("Head north", phone.said.last())
        assertEquals(first + 1, phone.said.size)
    }

    @Test
    fun endNavigationAsksThenNeedsAYes() {
        var ended = 0
        val phone = Phone(Mic())
        val s = session(phone) { ended++ }
        say(s, phone, "end navigation")
        assertEquals("End navigation?", phone.said.last())
        assertEquals(0, ended)
        say(s, phone, "yes")
        assertEquals(1, ended)
    }

    @Test
    fun endNavigationCanBeRefusedOrTimeOut() {
        var ended = 0
        val phone = Phone(Mic())
        val s = session(phone) { ended++ }
        say(s, phone, "end navigation")
        say(s, phone, "no")
        assertEquals("Continuing", phone.said.last())
        say(s, phone, "end navigation")
        now += 60_000
        say(s, phone, "yes")
        assertEquals(0, ended)
    }

    @Test
    fun unknownWordsGetASorry() {
        val phone = Phone(Mic())
        val s = session(phone)
        say(s, phone, "play some music")
        assertEquals("Sorry", phone.said.last())
    }
}
