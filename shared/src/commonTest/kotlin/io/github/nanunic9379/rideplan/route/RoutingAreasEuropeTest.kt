package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Picking areas with the European catalogue (#661): 28 areas whose outlines overlap by a border
 * strip (#660). The outlines are the real ones, simplified ([EuropeFixture]).
 */
class RoutingAreasEuropeTest {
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

    private val lisbon = LatLon(38.72, -9.14)
    private val madrid = LatLon(40.42, -3.70)
    private val bordeaux = LatLon(44.84, -0.58)
    private val paris = LatLon(48.86, 2.35)
    private val lyon = LatLon(45.76, 4.84)
    private val geneva = LatLon(46.20, 6.14)
    private val brussels = LatLon(50.85, 4.35)
    private val cologne = LatLon(50.94, 6.96)
    private val berlin = LatLon(52.52, 13.40)
    private val warsaw = LatLon(52.23, 21.01)
    private val vilnius = LatLon(54.69, 25.28)
    private val riga = LatLon(56.95, 24.11)
    private val tallinn = LatLon(59.44, 24.75)
    private val helsinki = LatLon(60.17, 24.94)
    private val stockholm = LatLon(59.33, 18.07)
    private val oslo = LatLon(59.91, 10.75)
    private val munich = LatLon(48.14, 11.58)
    private val vienna = LatLon(48.21, 16.37)
    private val budapest = LatLon(47.50, 19.04)
    private val belgrade = LatLon(44.79, 20.46)
    private val sofia = LatLon(42.70, 23.32)
    private val istanbul = LatLon(41.01, 28.98)
    private val ankara = LatLon(39.93, 32.85)
    private val bern = LatLon(46.95, 7.45)
    private val milan = LatLon(45.46, 9.19)
    private val calais = LatLon(50.95, 1.86)
    private val london = LatLon(51.51, -0.13)

    @Test
    fun everyAreaOfTheCatalogueIsRead() {
        assertEquals(28, areas.size)
        assertTrue(areas.all { it.hasOutline })
        assertEquals("routing-data", byId.getValue("it").release)
    }

    @Test
    fun theSmallestAreaHoldingEveryStopComesFirst() {
        assertEquals("iberia", RoutingAreas.candidates(areas, listOf(lisbon, madrid)).first().id)
        assertEquals("switzerland", RoutingAreas.candidates(areas, listOf(bern)).first().id)
        // Geneva is in four outlines (Switzerland, the Alps, both halves of France): Lyon only in France south.
        assertEquals("france-south", RoutingAreas.candidates(areas, listOf(geneva, lyon)).first().id)
        // Calais is in the United Kingdom area too: the Channel crossing stays in one build.
        assertEquals("uk-ireland", RoutingAreas.candidates(areas, listOf(calais, london)).first().id)
        // Paris and Lyon are in no single area: the ride crosses two, and no area holds both.
        assertTrue(RoutingAreas.candidates(areas, listOf(paris, lyon)).none { it.coversAll(listOf(paris, lyon)) })
    }

    @Test
    fun aRideAcrossWesternAndNorthernEuropeChangesAreaAtDeepJunctions() {
        val ride = listOf(lisbon, bordeaux, paris, brussels, cologne, berlin, warsaw, vilnius, riga, tallinn, helsinki, stockholm, oslo)
        val legs = assertNotNull(CrossArea.split(areas, ride))
        assertEquals(
            listOf("iberia", "france-south", "france-north", "benelux", "germany-nw", "germany-east", "poland", "baltics", "nordics", "norway"),
            legs.map { it.area },
        )
        checkLegs(legs, ride)
    }

    @Test
    fun aRideFromBavariaToAnatoliaChangesAreaAtDeepJunctions() {
        val ride = listOf(munich, vienna, budapest, belgrade, sofia, istanbul, ankara)
        val legs = assertNotNull(CrossArea.split(areas, ride))
        assertEquals("germany-south", legs.first().area)
        assertEquals("tr", legs.last().area)
        checkLegs(legs, ride)
    }

    @Test
    fun milanToBernCrossesFromItalyIntoSwitzerland() {
        val legs = assertNotNull(CrossArea.split(areas, listOf(milan, bern)))
        assertEquals(listOf("it", "switzerland"), legs.map { it.area })
        checkLegs(legs, listOf(milan, bern))
    }

    /** Every leg holds its stops and its junctions, and every junction is deep in both areas. */
    private fun checkLegs(legs: List<AreaLeg>, ride: List<LatLon>) {
        assertEquals(0, legs.first().first)
        assertEquals(ride.lastIndex, legs.last().last)
        for ((a, b) in legs.zipWithNext()) {
            assertTrue(b.first == a.last || b.first == a.last + 1, "$a then $b")
            a.after?.let { j ->
                assertEquals(j, b.before)
                val depth = CrossArea.depth(byId.getValue(a.area), byId.getValue(b.area), j)
                assertTrue(depth >= CrossArea.DEEP_KM, "junction ${a.area} - ${b.area} only $depth km deep")
            }
        }
        for (leg in legs) {
            val area = byId.getValue(leg.area)
            assertTrue(leg.points(ride).all(area::covers), "$leg")
        }
    }
}
