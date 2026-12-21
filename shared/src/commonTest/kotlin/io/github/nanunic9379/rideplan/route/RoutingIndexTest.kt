package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the app finds the index of the areas since immutable releases (#653). */
class RoutingIndexTest {
    private fun index(vararg areas: Pair<String, String>) =
        """{"format": 1, "areas": [""" + areas.joinToString(",") { (id, release) ->
            """{"id": "$id", "name": "$id", "release": "$release", "bbox": [6, 35, 19, 48]}"""
        } + "]}"

    private val current = index("it" to "routing-it-50881082777-1", "tr" to "routing-tr-50881082777-2")
    private val cachedText = index("it" to "routing-data", "alps" to "routing-alps")
    private val legacyText = index("it" to "routing-data", "alps" to "routing-alps")

    private fun offline(): String = throw Exception("offline")

    @Test
    fun currentIndexNamesTheLatestBuildOfEveryArea() {
        val r = RoutingIndex.read({ current }, { cachedText }, { error("the old index is not needed") })
        assertEquals(listOf("routing-it-50881082777-1", "routing-tr-50881082777-2"), r.areas.map { it.release })
        assertEquals(current, r.save)
    }

    @Test
    fun offlineUsesTheLastCopyAndSavesNothing() {
        var legacyAsked = false
        val r = RoutingIndex.read({ offline() }, { current }, { legacyAsked = true; legacyText })
        assertEquals(listOf("it", "tr"), r.areas.map { it.id })
        assertNull(r.save)
        // An older index never replaces the copy of a newer one.
        assertTrue(!legacyAsked)
    }

    @Test
    fun anUnreadableCurrentIndexCountsAsNone() {
        val r = RoutingIndex.read({ """{"format": 99, "areas": []}""" }, { null }, { legacyText })
        assertEquals(listOf("routing-data", "routing-alps"), r.areas.map { it.release })
        assertEquals(legacyText, r.save)
    }

    @Test
    fun aBrokenCopyFallsBackToTheOldIndex() {
        val r = RoutingIndex.read({ offline() }, { "not json" }, { legacyText })
        assertEquals(listOf("it", "alps"), r.areas.map { it.id })
        assertEquals(legacyText, r.save)
    }

    @Test
    fun nothingReadableMeansItalyOnly() {
        val r = RoutingIndex.read({ offline() }, { null }, { offline() })
        assertEquals(RoutingAreas.FALLBACK.map { it.release }, r.areas.map { it.release })
        assertNull(r.save)
    }

    @Test
    fun indexIsReadFromTheBranchNotFromARelease() {
        assertTrue(RoutingIndex.CURRENT_URL.startsWith("https://raw.githubusercontent.com/"))
        assertTrue(RoutingIndex.CURRENT_URL.endsWith("/routing-index-data/areas.json"))
    }
}
