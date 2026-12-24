package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.RideExport
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.SavedStop
import io.github.nanunic9379.rideplan.route.ConditionCategory
import io.github.nanunic9379.rideplan.route.ConditionSeverity
import io.github.nanunic9379.rideplan.route.ExportOptions
import io.github.nanunic9379.rideplan.route.RoadCondition
import io.github.nanunic9379.rideplan.route.RoadConditionExchange
import io.github.nanunic9379.rideplan.route.RoadConditionStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every file that leaves the phone has the private zones cut out (#6): one helper, every export. */
class ShareScrubTest {
    private val homeZone = PrivateZone("h", "Home", 45.0, 9.0, 500)
    private val zones = listOf(homeZone)

    /** A line going north from home, one point every ~110 m. */
    private fun line(n: Int = 60) = (0 until n).map { LatLon(45.0 + it * 0.001, 9.0) }

    private fun ride(name: String = "Loop") =
        Ride(name, line(), listOf(Stop("Home", line().first()), Stop("Far", line().last())), Ride.Source.GPX)

    private fun inZone(gpx: String) = Regex("""lat="([-\d.]+)" lon="([-\d.]+)"""").findAll(gpx)
        .any { homeZone.contains(LatLon(it.groupValues[1].toDouble(), it.groupValues[2].toDouble())) }

    @Test
    fun rideLosesItsZonePointsAndAWhollyHiddenRideHasNoFile() {
        val out = ShareScrub.ride(ride(), zones)!!
        assertTrue(out.line.none { homeZone.contains(it) })
        assertTrue(out.line.size < 60)
        val inside = Ride("Home loop", listOf(LatLon(45.0, 9.0), LatLon(45.001, 9.0)), listOf(Stop(null, LatLon(45.0, 9.0)), Stop(null, LatLon(45.001, 9.0))), Ride.Source.GPX)
        assertNull(ShareScrub.ride(inside, zones))
    }

    @Test
    fun exportAllZipHoldsNoPointInAZone() {
        val saved = SavedRide(
            id = "a", name = "Loop", savedAt = 1, km = 6.0, source = "GPX",
            stops = listOf(SavedStop("Home", 45.0, 9.0), SavedStop("Mid", 45.03, 9.0), SavedStop("Far", 45.059, 9.0)),
        )
        val hidden = SavedRide(id = "b", name = "Garage", savedAt = 1, km = 0.1, source = "GPX", stops = listOf(SavedStop("G", 45.0, 9.0), SavedStop("H", 45.001, 9.0)))
        val files = RideExport.files(listOf(saved, hidden), zones, null) { "Ride" }
        assertEquals(listOf("Loop.gpx"), files.map { it.first })
        assertTrue(!inZone(files.single().second))
        assertEquals(2, RideExport.files(listOf(saved, hidden), emptyList(), null) { "Ride" }.size)
    }

    @Test
    fun dayGpxFilesHoldNoPointInAZone() {
        val r = ride()
        val days = Stages.split(r.copy(dayCap = DayCap(DayCap.Unit.KM, 3.0)))
        assertTrue(days.isNotEmpty())
        val files = StageExport.files(r.copy(dayCap = DayCap(DayCap.Unit.KM, 3.0)), days, "Ride", zones, null) { "Day $it" }
        assertTrue(files.isNotEmpty())
        assertTrue(files.none { inZone(it.second) })
    }

    private fun cond(id: String, lat: Double, createdAt: Long) = RoadCondition(
        id, ConditionCategory.POTHOLE, ConditionSeverity.HIGH, lat, 9.0, null, createdAt, createdAt + 86_400_000L * 30,
    )

    @Test
    fun roadReportsInAZoneStayHomeAndTimesAreRoundedToTheDay() {
        val now = 1_800_000_000_000L
        val t = 1_799_999_000_000L + 12_345
        val file = RoadConditionExchange.export(listOf(cond("home", 45.001, t), cond("far", 45.5, t)), ExportOptions(includeFinished = true), now, zones)
        val out = RoadConditionStore.decode(file.text).conditions
        assertEquals(listOf("far"), out.map { it.id })
        assertEquals(0L, out.single().createdAt % 86_400_000L)
        assertTrue(out.single().createdAt <= t && t - out.single().createdAt < 86_400_000L)
        assertEquals(1, RoadConditionExchange.select(listOf(cond("home", 45.001, t), cond("far", 45.5, t)), ExportOptions(includeFinished = true), now, zones).size)
    }
}
