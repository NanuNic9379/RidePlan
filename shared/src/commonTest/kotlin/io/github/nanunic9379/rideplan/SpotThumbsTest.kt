package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.profile.PhotoSpot
import kotlin.test.Test
import kotlin.test.assertEquals

class SpotThumbsTest {
    private fun place(i: Int, url: String? = "https://example.org/$i.jpg") = PhotoSpot("s$i", "Spot $i", lat = 45.0, lon = 9.0, photoUrl = url)

    @Test
    fun placesWithoutAPictureGetNoThumbnail() {
        assertEquals(listOf("s1"), spotsWithThumbs(listOf(place(1), place(2, null))).map { it.id })
    }

    @Test
    fun onlyTheMostRecentOnesGetAThumbnail() {
        val many = (1..30).map { place(it) }
        val shown = spotsWithThumbs(many)
        assertEquals(MAX_SPOT_THUMBS, shown.size)
        assertEquals("s30", shown.last().id)
        assertEquals("s${30 - MAX_SPOT_THUMBS + 1}", shown.first().id)
    }
}
