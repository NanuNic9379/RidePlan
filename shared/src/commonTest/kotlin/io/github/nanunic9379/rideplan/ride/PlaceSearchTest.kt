package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.PlaceKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaceSearchTest {
    private val lecco = PlaceResult("Lecco", LatLon(45.8566, 9.3977), PlaceKind.CITY)
    private val online = PlaceResult("23900 Lecco LC, Italy", LatLon(45.8570, 9.3980))
    private val street = PlaceResult("Via Roma, 10, 23900 Lecco LC, Italy", LatLon(45.8565, 9.3975))

    private fun towns(n: Int) = List(n) { PlaceResult("Town $it", LatLon(44.0 + it, 9.0), PlaceKind.TOWN) }

    @Test
    fun aTownFoundOfflineStaysOnThePhone() {
        assertFalse(searchesOnline("Lecco", listOf(lecco), explicit = false))
    }

    @Test
    fun nothingOfflineOrAnAddressGoesOnline() {
        assertTrue(searchesOnline("Officina Rossi", emptyList(), explicit = false))
        assertTrue(searchesOnline("Via Roma 10 Lecco", listOf(lecco), explicit = false))
    }

    @Test
    fun aShortTextIsNotSentUnlessAsked() {
        assertFalse(searchesOnline("Le", emptyList(), explicit = false))
        assertTrue(searchesOnline("Le", emptyList(), explicit = true))
        assertTrue(searchesOnline("Lecco", listOf(lecco), explicit = true))
    }

    @Test
    fun theSamePlaceIsListedOnce() {
        assertEquals(listOf(lecco, street), addRows(listOf(lecco), listOf(lecco), listOf(online, street), false, false))
        // The same name far away is another place.
        val far = PlaceResult("Lecco", LatLon(44.0, 9.0))
        assertEquals(listOf(lecco, far), addRows(listOf(lecco), listOf(lecco), listOf(far), false, false))
        // Offline places of the same name and position are both kept.
        val town = lecco.copy(kind = PlaceKind.TOWN)
        assertEquals(listOf(lecco, town), addRows(emptyList(), listOf(lecco, town), emptyList(), false, false))
    }

    @Test
    fun anAddressPutsOnlineResultsFirst() {
        assertEquals(listOf(street) + towns(5), addRows(emptyList(), towns(8), listOf(street), false, false))
        assertEquals(emptyList(), addRows(emptyList(), towns(8), emptyList(), onlinePending = true, holdOffline = true))
    }

    @Test
    fun laterResultsOnlyGoBelowTheRowsOnScreen() {
        val first = addRows(emptyList(), towns(8), emptyList(), onlinePending = true, holdOffline = false)
        assertEquals(towns(3), first)
        val all = addRows(first, towns(8), listOf(street), onlinePending = false, holdOffline = false)
        assertEquals(towns(3) + street + towns(5).drop(3), all)
        assertEquals(towns(3), rowsKeptForSearch(towns(6)))
    }
}
