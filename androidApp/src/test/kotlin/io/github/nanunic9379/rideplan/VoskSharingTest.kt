package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.nav.NavigationSession
import io.github.nanunic9379.rideplan.nav.VoiceInput
import io.github.nanunic9379.rideplan.nav.VoiceReply
import io.github.nanunic9379.rideplan.nav.VoiceResult
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A result of the offline model, from its JSON to what happens to the position sharing (#227). */
@RunWith(RobolectricTestRunner::class)
class VoskSharingTest {
    private class Mic : VoiceInput {
        var json = ""
        override fun listen(language: String, onResult: (VoiceResult) -> Unit) =
            onResult(VoskListening.heard(json, "text")?.let { VoiceResult.Heard(it) } ?: VoiceResult.NoSpeech)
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val phone = Phone(Mic())
    private val session = NavigationSession(
        Ride("test", emptyList(), listOf(Stop("Home", LatLon(45.0, 9.0)), Stop("Bar", LatLon(45.02, 9.0))), Ride.Source.GOOGLE_LINK),
        phone, scope,
        say = { null },
        voiceSay = { r -> r.toString() },
        voiceLanguage = "de",
    )

    @After
    fun tearDown() = scope.cancel()

    private fun hear(text: String) {
        phone.mic.json = """{"text" : "$text"}"""
        session.listen()
    }

    // No group here (its keys need a native library): NoSharing means the app tried to start.

    @Test
    fun anUnknownWordNextToAStartPhraseSharesNothing() {
        // "nie meinen Standort teilen" with "nie" outside the grammar.
        hear("[unk] meinen standort teilen")
        assertEquals(VoiceReply.NotUnderstood.toString(), phone.said.last())
        hear("meinen standort teilen")
        assertEquals(VoiceReply.NoSharing.toString(), phone.said.last())
        hear("[unk] teilen stoppen [unk]")
        assertEquals(VoiceReply.SharingOff.toString(), phone.said.last())
    }

    @Test
    fun onlyUnknownWordsAreNotUnderstood() {
        hear("[unk] [unk]")
        assertEquals(VoiceReply.NotUnderstood.toString(), phone.said.last())
    }
}
