package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RidePlacesTest {
    private fun ride(start: String?, end: String?) =
        SavedRide(id = "a", name = null, savedAt = 0, km = 1.0, source = "GPX", stops = emptyList(), startPlace = start, endPlace = end)

    @Test
    fun twoTownsShowAnArrow() = assertEquals("Bari → Matera", ride("Bari", "Matera").placesLabel)

    @Test
    fun theSameTownShowsOnce() = assertEquals("Bari", ride("Bari", "Bari").placesLabel)

    @Test
    fun onlyTheStartShowsAlone() = assertEquals("Bari", ride("Bari", null).placesLabel)

    @Test
    fun onlyTheEndKeepsTheArrow() = assertEquals("→ Matera", ride(null, "Matera").placesLabel)

    @Test
    fun noPlacesMeansNoLabel() = assertNull(ride(null, null).placesLabel)
}
