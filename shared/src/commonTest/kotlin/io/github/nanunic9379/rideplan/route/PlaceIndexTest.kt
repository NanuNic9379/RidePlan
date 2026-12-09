package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaceIndexTest {
    // Same layout as data/places.py writes.
    private val file = """
        #rideplan-places 1	2026-12-01T00:00:00Z
        46.4669	10.3704	town		Bormio
        46.3792	10.4867	pass	2621	Passo di Gavia
        46.5285	10.453	pass	2757	Passo dello Stelvio|Stilfser Joch
        46.2	10.1	hamlet		Gavia
        45.0	7.0	village		Bormio
        46.0	10.0	peak	4048	Piz Bernina
        broken line
        46.1	10.2	unknownkind		Passo Gavia Bis
    """.trimIndent()

    private fun search(q: String, near: LatLon? = null) = PlaceIndex.search(file.lineSequence(), q, near)

    @Test
    fun aPassIsFoundByPartOfItsName() {
        val hits = search("gavia")
        assertEquals("Passo di Gavia", hits.first().name)
        assertEquals(PlaceKind.PASS, hits.first().kind)
        assertEquals(2621, hits.first().ele)
        assertEquals(LatLon(46.3792, 10.4867), hits.first().point)
        // The hamlet named exactly "Gavia" is there too, and the unknown kind is skipped.
        assertTrue(hits.any { it.kind == PlaceKind.HAMLET })
        assertEquals(2, hits.size)
    }

    @Test
    fun accentsCaseAndWordOrderDoNotMatter() {
        assertEquals("Passo dello Stelvio", search("STÉLVIO").first().name)
        assertEquals("Passo di Gavia", search("gavia pass").first().name)
    }

    @Test
    fun anotherLanguageNameShowsBothNames() {
        assertEquals("Stilfser Joch (Passo dello Stelvio)", search("stilfser").single().name)
    }

    @Test
    fun theNearestOfTwoEqualPlacesComesFirst() {
        val nearAlps = search("bormio", near = LatLon(46.4, 10.3))
        assertEquals(LatLon(46.4669, 10.3704), nearAlps.first().point)
        val nearTurin = search("bormio", near = LatLon(45.07, 7.68))
        assertEquals(LatLon(45.0, 7.0), nearTurin.first().point)
    }

    @Test
    fun nothingForAnUnknownName() {
        assertTrue(search("zzz").isEmpty())
        assertTrue(search("  ").isEmpty())
    }

    @Test
    fun anUnknownFormatFails() {
        assertFailsWith<IllegalArgumentException> { PlaceIndex.search(sequenceOf("#rideplan-places 2", "1\t1\ttown\t\tX"), "x") }
        assertFailsWith<IllegalArgumentException> { PlaceIndex.search(emptySequence(), "x") }
    }

    @Test
    fun mergeKeepsEachPlaceOnce() {
        val a = search("gavia")
        val merged = PlaceIndex.merge(listOf(a, a))
        assertEquals(a.size, merged.size)
    }

    @Test
    fun foldDropsAccentsAndPunctuation() {
        assertEquals("passo dello stelvio", PlaceIndex.fold(" Passo  dello Stèlvio! "))
        assertEquals("strasse", PlaceIndex.fold("Straße"))
        assertEquals("l aquila", PlaceIndex.fold("L-Aquila"))
    }

    @Test
    fun manifestListsThePlaceIndexOnlyWhenValid() {
        val sha = "a".repeat(64)
        val cells = RoutingCells.parse(
            """{"format":1,"build":"1","osmDate":"x","valhalla":"3.9.2","packs":[],
               "places":{"file":"places.tsv.gz","bytes":1234,"sha256":"$sha"}}""",
        )
        assertEquals(PlaceIndexFile("places.tsv.gz", 1234, sha), cells.places)
        // It survives the copy kept on the phone.
        assertEquals(cells.places, RoutingCells.parse(cells.toJson()).places)
        // A build before #90, or a strange entry: no index, and the manifest still reads.
        assertNull(RoutingCells.parse("""{"format":1,"build":"1","osmDate":"x","valhalla":"3.9.2","packs":[]}""").places)
        val odd = RoutingCells.parse(
            """{"format":1,"build":"1","osmDate":"x","valhalla":"3.9.2","packs":[],
               "places":{"file":"../evil","bytes":1,"sha256":"$sha"}}""",
        )
        assertNull(odd.places)
        assertNotNull(odd.packs)
    }
}
