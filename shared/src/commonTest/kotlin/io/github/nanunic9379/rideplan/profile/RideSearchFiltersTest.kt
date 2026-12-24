package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Search and filters of the Rides list (#845). */
class RideSearchFiltersTest {
    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun ride(
        id: String,
        km: Double = 50.0,
        seconds: Long? = null,
        savedDaysAgo: Int = 0,
        riddenDaysAgo: List<Int> = emptyList(),
        favourite: Boolean = false,
    ) = SavedRide(
        id = id, name = id, savedAt = now - savedDaysAgo * day, km = km, seconds = seconds, source = "GPX",
        stops = listOf(SavedStop("A", 45.0, 9.0), SavedStop("B", 45.1, 9.1)),
        ridden = riddenDaysAgo.map { now - it * day }, favourite = favourite,
    )

    private fun ids(rides: List<SavedRide>, q: RideQuery) = RideFilter.apply(rides, q, now = now).map { it.id }

    @Test
    fun searchShowsWhenTheListScrollsOrFromSixRides() {
        assertFalse(RideSearch.visible(rideCount = 3, canScroll = false, queryText = ""))
        assertTrue(RideSearch.visible(rideCount = 3, canScroll = true, queryText = ""))
        assertFalse(RideSearch.visible(rideCount = 5, canScroll = false, queryText = ""))
        assertTrue(RideSearch.visible(rideCount = RideSearch.FROM_RIDES, canScroll = false, queryText = ""))
        // A query keeps the magnifier even when the list shrank.
        assertTrue(RideSearch.visible(rideCount = 1, canScroll = false, queryText = "lago"))
    }

    @Test
    fun durationRangeIsInclusiveAndSkipsUnknownDurations() {
        val rides = listOf(ride("short", seconds = 30 * 60L), ride("mid", seconds = 90 * 60L), ride("long", seconds = 300 * 60L), ride("none"))
        assertEquals(listOf("mid"), ids(rides, RideQuery(duration = DurationFilter(60, 120))))
        assertEquals(setOf("mid", "long"), ids(rides, RideQuery(duration = DurationFilter(90, null))).toSet())
        assertEquals(4, ids(rides, RideQuery()).size)
    }

    @Test
    fun createdAndLastRiddenFiltersLookBackFromNow() {
        val rides = listOf(
            ride("new", savedDaysAgo = 2, riddenDaysAgo = listOf(1)),
            ride("month", savedDaysAgo = 20, riddenDaysAgo = listOf(15, 200)),
            ride("old", savedDaysAgo = 400, riddenDaysAgo = listOf(300)),
            ride("never", savedDaysAgo = 3),
        )
        assertEquals(setOf("new", "never"), ids(rides, RideQuery(created = RideAge.WEEK)).toSet())
        assertEquals(setOf("new", "month", "never"), ids(rides, RideQuery(created = RideAge.MONTH)).toSet())
        assertEquals(setOf("new"), ids(rides, RideQuery(lastRidden = RideAge.WEEK)).toSet())
        assertEquals(setOf("new", "month", "old"), ids(rides, RideQuery(lastRidden = RideAge.YEAR)).toSet())
    }

    @Test
    fun favouritesAndShowCombine() {
        val rides = listOf(ride("a", favourite = true), ride("b", favourite = true, riddenDaysAgo = listOf(1)), ride("c"))
        assertEquals(setOf("a", "b"), ids(rides, RideQuery(favourites = true)).toSet())
        assertEquals(listOf("b"), ids(rides, RideQuery(favourites = true, chip = RideChip.DONE)))
    }

    @Test
    fun newSortsOrderRides() {
        val rides = listOf(ride("a", seconds = 60, savedDaysAgo = 5), ride("b", seconds = 600, savedDaysAgo = 1), ride("c", savedDaysAgo = 3))
        assertEquals(listOf("b", "a", "c"), ids(rides, RideQuery(sort = RideSort.LONGEST_TIME)))
        assertEquals(listOf("b", "c", "a"), ids(rides, RideQuery(sort = RideSort.NEWEST)))
    }

    @Test
    fun activeFiltersListChipsAndEachOneCanBeRemoved() {
        val q = RideQuery(
            text = "lago", sort = RideSort.NAME, chip = RideChip.TODO, favourites = true, bike = "Guzzi V7",
            length = LengthFilter.custom(50.0, 200.0)!!, duration = DurationFilter(60, 120),
            created = RideAge.MONTH, lastRidden = RideAge.YEAR,
        )
        assertEquals(RideFilterKind.entries.toList(), q.activeFilters)
        for (kind in RideFilterKind.entries) assertFalse(kind in q.without(kind).activeFilters)
        assertEquals(RideFilterKind.entries.size - 1, q.without(RideFilterKind.BIKE).activeFilters.size)
        val cleared = q.clearedFilters()
        assertTrue(cleared.activeFilters.isEmpty())
        assertEquals("lago", cleared.text)
        assertEquals(RideSort.NAME, cleared.sort)
    }

    @Test
    fun oldFavouritesChipStillCountsAsTheFavouritesFilter() {
        val q = RideQuery(chip = RideChip.FAVOURITES)
        assertEquals(listOf(RideFilterKind.FAVOURITES), q.activeFilters)
        assertEquals(RideChip.ALL, q.without(RideFilterKind.FAVOURITES).chip)
    }

    @Test
    fun editingARideKeepsTheDayItWasAdded() {
        val ride = Ride("Stelvio", emptyList(), listOf(Stop("A", LatLon(46.0, 10.0)), Stop("B", LatLon(46.1, 10.1))), Ride.Source.PLANNED)
        val empty = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0))
        val (first, id) = empty.save(ride, null, 100)
        val (edited, _) = first.save(ride.copy(name = "Stelvio 2"), id, 900)
        val saved = edited.rides.single()
        assertEquals(900, saved.savedAt)
        assertEquals(100, saved.created)
        // A ride saved before createdAt existed falls back to savedAt.
        assertEquals(5, ride("old", savedDaysAgo = 0).copy(savedAt = 5, createdAt = null).created)
    }
}
