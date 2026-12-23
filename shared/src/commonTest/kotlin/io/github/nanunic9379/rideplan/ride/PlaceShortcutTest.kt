package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SavedPlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaceShortcutTest {
    private fun place(id: String, name: String = id.uppercase(), icon: String = "pin") = SavedPlace(id, name, 45.0, 9.0, icon)
    private val places = listOf("a", "b", "c", "d", "e").map { place(it) }

    @Test
    fun `ids and intents carry only the place id`() {
        assertEquals("place-a", PlaceShortcut.shortcutId("a"))
        assertEquals("a", PlaceShortcut.placeIdOf("place-a"))
        assertNull(PlaceShortcut.placeIdOf("ride-a"))
        assertNull(PlaceShortcut.placeIdOf("place-"))
        assertNull(PlaceShortcut.placeIdOf(null))
    }

    @Test
    fun `an intent resolves to a place, a missing place or nothing`() {
        assertIs<PlaceShortcut.Target.Open>(PlaceShortcut.resolve("a", places, true))
        assertEquals(PlaceShortcut.Target.Missing, PlaceShortcut.resolve("zzz", places, true))
        assertEquals(PlaceShortcut.Target.None, PlaceShortcut.resolve(null, places, true))
        assertEquals(PlaceShortcut.Target.None, PlaceShortcut.resolve("  ", places, true))
        assertEquals(PlaceShortcut.Target.Off, PlaceShortcut.resolve("a", places, false))
    }

    @Test
    fun `the dynamic list is the first four and empty when off`() {
        assertEquals(listOf("place-a", "place-b", "place-c", "place-d"), PlaceShortcut.dynamic(places, true).map { it.shortcutId })
        assertTrue(PlaceShortcut.dynamic(places, false).isEmpty())
    }

    @Test
    fun `first run pushes the dynamic list and refreshes every pinned place`() {
        val sync = PlaceShortcut.sync(places, true, listOf("place-a", "ride-x"), emptyMap(), null)
        assertEquals(4, sync.dynamic!!.size)
        assertEquals(listOf("place-a"), sync.refresh.map { it.shortcutId })
    }

    @Test
    fun `nothing changes nothing is pushed`() {
        val dyn = PlaceShortcut.dynamic(places, true)
        val known = mapOf("place-a" to PlaceShortcut.Entry("place-a", "A", "pin"))
        assertTrue(PlaceShortcut.sync(places, true, listOf("place-a"), known, dyn).isEmpty)
    }

    @Test
    fun `rename reorder and icon rebuild the list and refresh pinned`() {
        val before = PlaceShortcut.dynamic(places, true)
        val renamed = places.map { if (it.id == "a") it.copy(name = "Home", icon = "home") else it }
        val known = mapOf("place-a" to PlaceShortcut.Entry("place-a", "A", "pin"))
        val sync = PlaceShortcut.sync(renamed, true, listOf("place-a"), known, before)
        assertEquals("Home", sync.dynamic!!.first().label)
        assertEquals(listOf(PlaceShortcut.Entry("place-a", "Home", "home")), sync.refresh)
        val reordered = PlaceShortcut.sync(places.reversed(), true, emptyList(), emptyMap(), before)
        assertEquals("place-e", reordered.dynamic!!.first().shortcutId)
    }

    @Test
    fun `a deleted place disables its pinned shortcut once`() {
        val rest = places.filter { it.id != "a" }
        val dyn = PlaceShortcut.dynamic(places, true)
        val first = PlaceShortcut.sync(rest, true, listOf("place-a"), mapOf("place-a" to PlaceShortcut.Entry("place-a", "A", "pin")), dyn)
        assertEquals(listOf("place-a"), first.deleted)
        assertEquals(listOf("place-b", "place-c", "place-d", "place-e"), first.dynamic!!.map { it.shortcutId })
        val again = PlaceShortcut.sync(rest, true, listOf("place-a"), mapOf("place-a" to null), first.dynamic)
        assertTrue(again.deleted.isEmpty())
    }

    @Test
    fun `undo enables the pinned shortcut again`() {
        val back = PlaceShortcut.sync(places, true, listOf("place-a"), mapOf("place-a" to null), PlaceShortcut.dynamic(places, true))
        assertEquals(listOf("place-a"), back.refresh.map { it.shortcutId })
    }

    @Test
    fun `switching off removes dynamic and disables pinned with the off reason`() {
        val sync = PlaceShortcut.sync(places, false, listOf("place-a"), mapOf("place-a" to PlaceShortcut.Entry("place-a", "A", "pin")), PlaceShortcut.dynamic(places, true))
        assertEquals(emptyList(), sync.dynamic)
        assertEquals(listOf("place-a"), sync.off)
        assertTrue(sync.deleted.isEmpty())
    }
}
