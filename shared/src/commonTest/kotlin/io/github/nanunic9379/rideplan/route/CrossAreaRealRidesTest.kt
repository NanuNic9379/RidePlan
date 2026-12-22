package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Rides across the real catalogue of areas (#663): their real, overlapping outlines
 * ([EuropeFixture]), with stops only at the start and the end so every area change is a hidden
 * junction. A junction must be at least [CrossArea.DEEP_KM] inside both outlines, and a leg
 * must never be routed through an area that does not hold its points.
 */
class CrossAreaRealRidesTest {
    private val areas = RoutingAreas.parse(
        buildString {
            append("""{"format": 1, "areas": [""")
            EuropeFixture.areas.forEachIndexed { i, (id, name, rings) ->
                if (i > 0) append(",")
                val release = if (id == "it") "routing-data" else "routing-$id"
                append("""{"id": "$id", "name": "$name", "release": "$release", "bbox": [-180, -90, 180, 90], """)
                append(""""outline": {"precision": 3, "rings": [""")
                append(rings.joinToString(",") { "\"${AreaFixtures.json(it)}\"" })
                append("]}}")
            }
            append("]}")
        },
    )
    private val byId = areas.associateBy { it.id }

    private val milan = LatLon(45.46, 9.19)
    private val munich = LatLon(48.14, 11.58)
    private val lisbon = LatLon(38.72, -9.14)
    private val bordeaux = LatLon(44.84, -0.58)
    private val trieste = LatLon(45.65, 13.77)
    private val ljubljana = LatLon(46.05, 14.51)
    private val calais = LatLon(50.95, 1.86)
    private val london = LatLon(51.51, -0.13)
    private val bari = LatLon(41.12, 16.87)
    private val igoumenitsa = LatLon(39.50, 20.27)
    private val tallinn = LatLon(59.44, 24.75)
    private val helsinki = LatLon(60.17, 24.94)
    private val paris = LatLon(48.86, 2.35)
    private val madrid = LatLon(40.42, -3.70)

    private fun split(vararg ride: LatLon): List<AreaLeg> {
        val legs = assertNotNull(CrossArea.split(areas, ride.toList()), "no split")
        check(legs, ride.toList())
        return legs
    }

    private fun check(legs: List<AreaLeg>, ride: List<LatLon>) {
        assertEquals(0, legs.first().first)
        assertEquals(ride.lastIndex, legs.last().last)
        for ((a, b) in legs.zipWithNext()) {
            assertTrue(b.first == a.last || b.first == a.last + 1, "$a then $b")
            val j = a.after
            if (j != null) {
                assertEquals(j, b.before)
                val depth = CrossArea.depth(byId.getValue(a.area), byId.getValue(b.area), j)
                assertTrue(depth >= CrossArea.DEEP_KM, "junction ${a.area} - ${b.area} only $depth km deep")
            }
        }
        for (leg in legs) {
            assertTrue(leg.points(ride).all(byId.getValue(leg.area)::covers), "$leg leaves its area")
        }
    }

    @Test
    fun milanToMunichPassesThroughTheAlpsWithoutAStopThere() {
        val legs = split(milan, munich)
        // The Alps outline is not on the line between the two cities: Austria-Hungary's is, and holds no stop.
        assertEquals(listOf("it", "austria-hungary", "germany-south"), legs.map { it.area })
        assertTrue(legs[1].passesThrough)
    }

    @Test
    fun lisbonToBordeauxCrossesTheCoastOfTheBasqueCountry() {
        val legs = split(lisbon, bordeaux)
        assertEquals("iberia", legs.first().area)
        assertEquals("france-south", legs.last().area)
    }

    @Test
    fun triesteToLjubljanaStaysInOneArea() {
        // Both are in the Balkans area, whose outline reaches Trieste: one build routes the whole ride.
        assertEquals(listOf("balkans"), split(trieste, ljubljana).map { it.area })
    }

    @Test
    fun calaisToLondonStaysInTheUnitedKingdomArea() {
        assertEquals(listOf("uk-ireland"), split(calais, london).map { it.area })
    }

    @Test
    fun bariToIgoumenitsaByFerryStaysInOneArea() {
        // Both ports are in the Balkans area: the ferry is routed by its data alone.
        assertEquals(1, split(bari, igoumenitsa).size)
    }

    @Test
    fun tallinnToHelsinkiStaysInOneArea() {
        // The Nordics area holds Tallinn too: the ferry is inside one build.
        assertEquals(listOf("nordics"), split(tallinn, helsinki).map { it.area })
    }

    @Test
    fun parisToMadridIsSplitThroughTheSouthOfFrance() {
        val legs = split(paris, madrid)
        assertEquals(listOf("france-north", "france-south", "iberia"), legs.map { it.area })
        assertTrue(legs[1].passesThrough)
    }

    @Test
    fun aLegThroughAnAreaInBetweenIsRoutedBetweenItsTwoJunctions() {
        val legs = split(paris, madrid)
        val middle = legs[1]
        val ride = listOf(paris, madrid)
        assertEquals(listOf(middle.before, middle.after), middle.points(ride))
        assertEquals(2, middle.stops(ride.map { Stop(null, it) }).size)
    }
}
