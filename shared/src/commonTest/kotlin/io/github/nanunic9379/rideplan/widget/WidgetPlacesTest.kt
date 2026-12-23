package io.github.nanunic9379.rideplan.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetPlacesTest {
    private val places = ('a'..'h').map { WidgetPlace(it.toString(), "Place $it", "pin") }

    @Test
    fun `caps are 1 3 3 6 9 and 12`() {
        assertEquals(
            listOf(1, 3, 3, 6, 9, 12),
            listOf(WidgetSize.S2X1, WidgetSize.S2X2, WidgetSize.S4X1, WidgetSize.S4X2, WidgetSize.S4X3, WidgetSize.S4X4).map(WidgetPlaceLayout::cap),
        )
    }

    @Test
    fun `the preset shows the first places in order`() {
        assertEquals(listOf("a", "b", "c"), WidgetPlaceLayout.forPreset(places, WidgetSize.S4X1).map { it.id })
        assertEquals(8, WidgetPlaceLayout.forPreset(places, WidgetSize.S4X4).size)
    }

    @Test
    fun `next slots take the first place not already shown`() {
        val out = WidgetPlaceLayout.resolve(listOf("place_next", "place:a", "place_next"), places, WidgetSize.S4X2)
        assertEquals(listOf("b", "a", "c"), out.map { it!!.place!!.id })
    }

    @Test
    fun `a deleted named place falls back to the next free one`() {
        val out = WidgetPlaceLayout.resolve(listOf("place:gone", "place:a"), places, WidgetSize.S4X2)
        assertEquals(listOf("b", "a"), out.map { it!!.place!!.id })
    }

    @Test
    fun `the same place named twice is shown once`() {
        val out = WidgetPlaceLayout.resolve(listOf("place:a", "place:a"), places, WidgetSize.S4X2)
        assertEquals(listOf("a", "b"), out.map { it!!.place!!.id })
    }

    @Test
    fun `no place left gives an empty slot and numbers are skipped`() {
        val two = places.take(2)
        val out = WidgetPlaceLayout.resolve(listOf("place_next", "km_week", "place_next", "place_next"), two, WidgetSize.S4X2)
        assertEquals("a", out[0]!!.place!!.id)
        assertNull(out[1])
        assertEquals("b", out[2]!!.place!!.id)
        assertNull(out[3]!!.place)
    }

    @Test
    fun `only the slots of the size count`() {
        assertEquals(1, WidgetPlaceLayout.resolve(listOf("place_next", "place_next"), places, WidgetSize.S2X1).size)
    }

    @Test
    fun `slot ids parse`() {
        assertEquals(WidgetPlaceSlot.Next, WidgetPlaceSlots.parse("place_next"))
        assertEquals(WidgetPlaceSlot.Named("x"), WidgetPlaceSlots.parse(WidgetPlaceSlots.slotId("x")))
        assertNull(WidgetPlaceSlots.parse("km_week"))
        assertNull(WidgetPlaceSlots.parse("place:"))
        assertFalse(WidgetPlaceSlots.isPlace("garbage"))
        assertTrue(WidgetPlaceSlots.isPlace("place_next"))
    }

    @Test
    fun `places round trip and an unknown field is ignored`() {
        val saved = WidgetPlaces(enabled = true, places = places.take(2))
        assertEquals(saved, WidgetPlaces.decode(saved.encode()))
        assertEquals(WidgetPlaces(enabled = true), WidgetPlaces.decode("""{"enabled":true,"future":1}"""))
        assertNull(WidgetPlaces.decode("not json"))
    }

    @Test
    fun `the places preset has a slot per tile and an old config still decodes`() {
        assertEquals(WIDGET_MAX_SLOTS, WidgetPreset.PLACES.slots.size)
        val old = WidgetConfig.decode("""{"preset":"custom","slots":["km_week"]}""")!!
        assertFalse(old.hidePlaceNames)
    }
}
