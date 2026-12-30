package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.route.OfflinePlaces
import io.github.nanunic9379.rideplan.route.PlaceKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The search shared by planning and by the saved place and private zone dialogs. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaceSearchStateTest {
    private val town = PlaceResult("Lecco", LatLon(45.8566, 9.3977), PlaceKind.CITY)
    private val street = PlaceResult("Via Roma, 10, Lecco", LatLon(45.85, 9.39))
    private val sent = mutableListOf<String>()
    private var fails = false

    private fun search(onlineOnAsk: Boolean, offline: Boolean = true, online: Boolean = true) =
        PlaceSearchState(onlineOnAsk).also { state ->
            if (offline) state.searchOffline = { q -> OfflinePlaces(if (q.startsWith("Lecco")) listOf(town) else emptyList(), indexed = true) }
            if (online) state.searchPlaces = { q ->
                sent += q
                if (fails) throw IllegalStateException("no network")
                listOf(street)
            }
        }

    @Test
    fun aTownFoundOfflineIsShownWithoutGoingOnline() = runTest {
        val state = search(onlineOnAsk = false)
        state.type("Lecco")
        state.run()
        assertEquals(listOf(town), state.places)
        assertEquals(emptyList(), sent)
    }

    @Test
    fun anAddressGoesOnlineByItselfAfterAPause() = runTest {
        val state = search(onlineOnAsk = false)
        var sentAt = 0L
        val online = state.searchPlaces!!
        state.searchPlaces = { q -> sentAt = currentTime; online(q) }
        state.type("Via Roma 10")
        state.run()
        assertEquals(listOf("Via Roma 10"), sent)
        assertEquals(ONLINE_SEARCH_IDLE_MS, sentAt)
        assertEquals(listOf(street), state.places)
    }

    @Test
    fun onAskNothingIsSentAfterThePauseOrWhenThePhoneFindsNothing() = runTest {
        val state = search(onlineOnAsk = true)
        for (text in listOf("Via Roma 10", "Officina Rossi", "Lecco")) {
            state.type(text)
            state.run()
            assertFalse(state.searching)
        }
        assertEquals(emptyList(), sent)
        assertEquals(listOf(town), state.places)
    }

    @Test
    fun onAskNothingIsSentWithoutAnOfflineSearch() = runTest {
        val state = search(onlineOnAsk = true, offline = false)
        state.type("Via Roma 10")
        state.run()
        assertFalse(state.searching)
        assertEquals(emptyList(), sent)
    }

    @Test
    fun onAskTheTextIsSentOnlyWhenTheRiderAsks() = runTest {
        val state = search(onlineOnAsk = true)
        state.type("Via Roma 10")
        state.run()
        state.search()
        state.run()
        assertEquals(listOf("Via Roma 10"), sent)
        assertEquals(listOf(street), state.places)

        // The request was for that text only, also when the rider comes back to it.
        state.type("Via Roma 1")
        state.run()
        state.type("Via Roma 10")
        state.run()
        assertEquals(listOf("Via Roma 10"), sent)
    }

    @Test
    fun withTheSettingOffNothingIsSentAlsoWhenTheRiderAsks() = runTest {
        for (onAsk in listOf(false, true)) {
            val state = search(onlineOnAsk = onAsk)
            state.searchPlaces = onlineSearchIfAllowed(AppSettings(onlinePlaceSearch = false), state.searchPlaces)
            assertNull(state.searchPlaces)
            state.type("Via Roma 10")
            state.run()
            state.search()
            state.run()
            assertFalse(state.searching)
            assertTrue(state.searched)
        }
        assertEquals(emptyList(), sent)
    }

    @Test
    fun theSettingOnKeepsTheSearch() {
        val online: suspend (String) -> List<PlaceResult> = { emptyList() }
        assertEquals(online, onlineSearchIfAllowed(AppSettings(), online))
        assertEquals(online, onlineSearchIfAllowed(null, online))
    }

    @Test
    fun aFailedOnlineSearchKeepsTheOfflineRows() = runTest {
        fails = true
        for (onAsk in listOf(false, true)) {
            val state = search(onlineOnAsk = onAsk)
            state.type("Lecco")
            state.run()
            state.search()
            state.run()
            assertTrue(state.onlineFailed)
            assertFalse(state.searching)
            assertEquals(listOf(town), state.places)
        }
    }
}
