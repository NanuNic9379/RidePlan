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

    private val towns = """
        #rideplan-places 1
        41.1171	16.8719	city		Bari
        40.6663	16.6043	city		Matera|Matera
        41.05	16.9	village		Capurso
        41.2	16.8	hamlet		Piccolo
        46.0	10.0	peak	4048	Piz Bernina
    """.trimIndent()

    @Test
    fun nearestNamesTheTownAtEachEnd() {
        val names = PlaceIndex.nearest(towns.lineSequence(), listOf(LatLon(41.12, 16.87), LatLon(40.67, 16.60)))
        assertEquals(listOf("Bari", "Matera"), names)
    }

    @Test
    fun nearestIgnoresPeaksAndFarPlaces() {
        val names = PlaceIndex.nearest(towns.lineSequence(), listOf(LatLon(46.0, 10.0), LatLon(44.0, 12.0)))
        assertEquals(listOf(null, null), names)
    }

    @Test
    fun nearestCarriesOverSeveralAreas() {
        val best = MutableList<Pair<Double, String>?>(1) { null }
        val points = listOf(LatLon(41.12, 16.87))
        PlaceIndex.nearest("#rideplan-places 1\n41.2\t16.8\thamlet\t\tPiccolo".lineSequence(), points, best)
        val names = PlaceIndex.nearest(towns.lineSequence(), points, best)
        assertEquals(listOf("Bari"), names)
    }

    // The world file (data/places_geonames.py): every populated place, whether or not its area is on the phone.
    private val world = """
        #rideplan-places 1	2026-12-23
        59.32938	18.06871	city		Stockholm|Stoccolma|Estocolmo
        41.15	16.78	town		Modugno
        46.4669	10.3704	town		Bormio
        46.53333	10.45	pass	2758	Passo dello Stelvio|Stilfser Joch|Stelvio Pass
        43.41667	11.0	region		Toscana|Tuscany|Toskana
        45.4	10.9	town		Toscana Nuova
        62.0	15.0	country		Sverige|Sweden|Svezia
        1.0	1.0	galaxy		Future kind
    """.trimIndent()

    private class Found(val hits: List<PlaceIndex.Hit>, val indexed: Boolean)

    /** What the phone does: each downloaded area's file, then the world file, merged; an unreadable file counts as absent. */
    private fun sources(q: String, areas: List<String> = listOf(file), world: String? = this.world, near: LatLon? = null): Found {
        var read = false
        val lists = (areas + listOfNotNull(world)).mapNotNull { text ->
            runCatching { PlaceIndex.search(text.lineSequence(), q, near) }.getOrNull()?.also { read = true }
        }
        return Found(PlaceIndex.merge(lists), read)
    }

    @Test
    fun aCityOutsideTheDownloadedAreasIsFoundInTheWorldFile() {
        val found = sources("stoccolma")
        assertEquals("Stoccolma (Stockholm)", found.hits.single().name)
        assertEquals(PlaceKind.CITY, found.hits.single().kind)
        assertEquals(LatLon(59.32938, 18.06871), found.hits.single().point)
    }

    @Test
    fun theWorldFileWorksWithNoAreaOnThePhone() {
        val found = sources("stockholm", areas = emptyList())
        assertTrue(found.indexed)
        assertEquals("Stockholm", found.hits.single().name)
    }

    @Test
    fun aPlaceInAnAreaAndInTheWorldFileComesOnce() {
        val hits = sources("bormio").hits
        // The area's town, its namesake village in the area, and the world's copy of the town merged into the first.
        assertEquals(2, hits.size)
        assertEquals(1, hits.count { it.kind == PlaceKind.TOWN })
    }

    @Test
    fun nothingFoundIsAnEmptyListNotAnError() {
        val found = sources("zzzzzz")
        assertTrue(found.hits.isEmpty())
        assertTrue(found.indexed)
    }

    @Test
    fun aBrokenSourceCountsAsAbsentAndNoSourceIsNotIndexed() {
        assertEquals("Stockholm", sources("stockholm", areas = listOf("garbage")).hits.single().name)
        assertEquals(false, sources("stockholm", areas = emptyList(), world = null).indexed)
        assertEquals(false, sources("stockholm", areas = listOf("garbage"), world = "also garbage").indexed)
    }

    @Test
    fun worldManifestIsAcceptedOnlyWhenComplete() {
        val sha = "a".repeat(64)
        val ok = PlaceIndexFile.world("""{"format":1,"file":"places-world.tsv.gz","bytes":3500000,"sha256":"$sha","date":"2026-12-23"}""")
        assertEquals(PlaceIndexFile("places-world.tsv.gz", 3_500_000, sha), ok)
        assertNull(PlaceIndexFile.world("""{"file":"places-world.tsv.gz","bytes":${PlaceIndex.WORLD_MAX_BYTES + 1},"sha256":"$sha"}"""))
        assertNull(PlaceIndexFile.world("""{"file":"../x.tsv.gz","bytes":10,"sha256":"$sha"}"""))
        assertNull(PlaceIndexFile.world("""{"file":"places-world.tsv.gz","bytes":10,"sha256":"short"}"""))
        assertNull(PlaceIndexFile.world("not json"))
    }

    @Test
    fun aPassIsFoundByItsLocalAndItsEnglishName() {
        assertEquals(PlaceKind.PASS, sources("passo dello stelvio").hits.first().kind)
        // The generic word typed last is dropped when nothing matches as typed.
        val loose = sources("stelvio pass", areas = emptyList(), world = world.replace("|Stelvio Pass", ""))
        assertEquals("Passo dello Stelvio", loose.hits.single().name)
        assertEquals(2758, loose.hits.single().ele)
    }

    @Test
    fun aRegionIsFoundByAnyLanguageAndBeatsATownOfSimilarName() {
        assertEquals(listOf(PlaceKind.REGION, PlaceKind.TOWN), sources("toscana", areas = emptyList()).hits.map { it.kind })
        assertEquals("Tuscany (Toscana)", sources("tuscany").hits.first().name)
        assertEquals(PlaceKind.REGION, sources("toskana").hits.first().kind)
    }

    @Test
    fun aCountryIsFoundByItsItalianName() {
        val hit = sources("svezia").hits.single()
        assertEquals(PlaceKind.COUNTRY, hit.kind)
        assertEquals("Svezia (Sverige)", hit.name)
        assertEquals(LatLon(62.0, 15.0), hit.point)
    }

    @Test
    fun aKindThisVersionDoesNotKnowIsSkippedNotAnError() {
        val found = sources("future")
        assertTrue(found.hits.isEmpty())
        assertTrue(found.indexed)
    }

    /** The quick test on the whole line says the same as folding each name. */
    @Test
    fun aLineIsKeptWhenOneOfItsNamesHasTheWord() {
        val names = listOf("Gänserndorf", "Straße|Strasse", "L'Aquila|L’Aquila", "Reggio nell'Emilia", "İzmir", "Aabenraa", "Ærø", "Sankt Pölten", "Αθήνα", "Bari|Stoccolma")
        val words = listOf("ganserndorf", "se", "strasse", "laquila", "aquila", "nellemilia", "izmir", "abe", "aabe", "aero", "polten", "αθήνα", "αθ", "stoccolma", "baristoccolma", "town", "46")
        for (name in names) for (word in words) {
            assertEquals(
                name.split('|').any { PlaceIndex.fold(it).contains(word) },
                PlaceIndex.Mention(word).isIn("46.1\t10.2\ttown\t\t$name"),
                "$word in $name",
            )
        }
        assertEquals("izmir", PlaceIndex.fold("İzmir"))
        assertEquals(PlaceIndex.fold("Βόλος"), PlaceIndex.fold("ΒΌΛΟΣ"))
        assertTrue(!PlaceIndex.Mention("bormio").isIn("broken line bormio"))
    }
}
