package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.live.LiveShareHub
import io.github.nanunic9379.rideplan.live.LiveShareSource
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ride.RideGroupKey
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.social.RelayListener
import io.github.nanunic9379.rideplan.social.RelaySocket
import io.github.nanunic9379.rideplan.social.RelayTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** "Share my position" and "stop sharing" by voice (#227, #199): only on a ride with a group. */
class VoiceShareTest {
    private class Mic : VoiceInput {
        var next: VoiceResult = VoiceResult.NoSpeech
        override fun listen(language: String, onResult: (VoiceResult) -> Unit) = onResult(next)
        override fun cancel() = Unit
    }

    private class Phone(val mic: Mic) : NavigationPlatform {
        val said = mutableListOf<String>()
        override val voiceInput: VoiceInput get() = mic
        override suspend fun requestLocation() = true
        override fun startLocation(onFix: (Fix) -> Unit) = Unit
        override fun stopLocation() = Unit
        override fun speak(text: String) { said += text }
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) = Unit
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? = null
    }

    /** A relay in memory that opens at once and accepts everything. */
    private class Relay : RelayTransport {
        override fun connect(url: String, listener: RelayListener): RelaySocket {
            listener.onOpen()
            return object : RelaySocket {
                override fun send(text: String) = true
                override fun close() = Unit
            }
        }
    }

    private val ride = Ride("test", emptyList(), listOf(Stop("Home", LatLon(45.0, 9.0)), Stop("Bar", LatLon(45.02, 9.0))), Ride.Source.GOOGLE_LINK)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val scheduler = TestCoroutineScheduler()
    private val hubScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler))
    private val group = RideGroup("ride-1", RideGroupKey.random().code, nickname = "Nico")
    private val hub = LiveShareHub(Relay(), hubScope, clock = { 0L }, sendContext = StandardTestDispatcher(scheduler)).apply {
        source = LiveShareSource(
            groupFor = { id -> group.takeIf { id == it.savedId } },
            relays = { listOf("wss://relay.test") },
            zones = { emptyList() },
        )
    }

    @AfterTest
    fun tearDown() {
        hubScope.cancel()
        scope.cancel()
    }

    private fun session(phone: Phone, sharing: LiveShareHub?, id: String?) = NavigationSession(
        ride, phone, scope,
        say = { null },
        voiceSay = { r -> r.toString() },
        voiceLanguage = "it",
        sharing = sharing,
        shareId = id,
    )

    private fun say(s: NavigationSession, phone: Phone, text: String) {
        phone.mic.next = VoiceResult.Heard(text)
        s.listen()
        scheduler.runCurrent()
    }

    @Test
    fun startAndStopSharingByVoice() {
        val phone = Phone(Mic())
        val s = session(phone, hub, "ride-1")
        say(s, phone, "condividi la mia posizione")
        assertNotNull(hub.status)
        assertEquals(VoiceReply.SharingOn.toString(), phone.said.last())
        say(s, phone, "smetti di condividere")
        assertNull(hub.status)
        assertEquals(VoiceReply.SharingOff.toString(), phone.said.last())
    }

    @Test
    fun anUnclearSentenceIsNotUnderstoodAndSharingStaysAsItIs() {
        val phone = Phone(Mic())
        val s = session(phone, hub, "ride-1")
        say(s, phone, "non dimenticare, condividi la mia posizione")
        assertNull(hub.status)
        assertEquals(VoiceReply.NotUnderstood.toString(), phone.said.last())
        say(s, phone, "condividi la mia posizione")
        say(s, phone, "don't forget to share my location")
        assertNotNull(hub.status)
        assertEquals(VoiceReply.NotUnderstood.toString(), phone.said.last())
    }

    @Test
    fun aRideWithoutAGroupSharesNothing() {
        val phone = Phone(Mic())
        session(phone, null, "ride-1").let { say(it, phone, "share my position") }
        assertEquals(VoiceReply.NoSharing.toString(), phone.said.last())
        session(phone, hub, "other").let { say(it, phone, "share my position") }
        assertNull(hub.status)
        assertEquals(VoiceReply.NoSharing.toString(), phone.said.last())
    }

    @Test
    fun stopWhenNotSharingSaysItIsOff() {
        val phone = Phone(Mic())
        val s = session(phone, hub, "ride-1")
        say(s, phone, "stop sharing")
        assertNull(hub.status)
        assertEquals(VoiceReply.SharingOff.toString(), phone.said.last())
    }
}
