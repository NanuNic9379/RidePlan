package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.LeanSummary
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RideHistoryTest {
    private val ride = SavedRide(id = "r", name = "r", savedAt = 0, km = 50.0, source = "GPX", stops = emptyList())
    private fun day(y: Int, m: Int, d: Int) = epochDay(y, m, d) * 86_400_000L
    private fun curve(lean: Int) = CurveStat(0, 5.0, 45.0, 9.0, lean > 0, lean, lean, lean, 60, 50, 60, 2.0, null, false, null, 0, "", "")

    private fun outing(d: Long, bike: String? = null, surface: RoadSurface? = null, km: Double? = null, lean: LeanSummary? = null) =
        Outing(d, ride, bike, track = km?.let { OutingTrack("r", d, d, "", TrackSummary(it, 1800, 2000, 90.0), lean) }, surface = surface)

    @Test
    fun monthsNewestFirstWithMissingDataAsMissing() {
        val outings = listOf(
            outing(day(2026, 3, 2)),
            outing(day(2026, 3, 20), km = 80.0, lean = LeanSummary(LeanStatus.OK, listOf(curve(5), curve(-22), curve(41)))),
            outing(day(2026, 5, 1), km = 30.0),
            outing(day(2025, 12, 31)),
        )
        val months = RideHistory.months(outings, HistoryFilter())
        assertEquals(listOf(202605, 202603, 202512), months.map { it.year * 100 + it.month })

        val march = months[1].figures
        assertEquals(2, march.outings)
        assertEquals(130.0, march.km, "planned km for the one not recorded")
        assertEquals(1800L, march.ridingS)
        assertEquals(1, march.timedOutings)
        assertEquals(3, march.curves)
        assertEquals(listOf(1, 0, 1, 0, 1), march.leanBands)

        val may = months[0].figures
        assertNull(may.curves, "recorded without lean: unknown, not 0")
        assertNull(may.leanBands)
        assertEquals(0, may.leanOutings)

        val december = months[2].figures
        assertNull(december.ridingS, "nothing recorded: unknown, not 0")
    }

    @Test
    fun leanWithoutCurvesIsZeroCurves() {
        val f = RideHistory.figures(listOf(outing(1, km = 10.0, lean = LeanSummary(LeanStatus.OK))))
        assertEquals(0, f.curves)
        assertEquals(listOf(0, 0, 0, 0, 0), f.leanBands)
        assertNull(RideHistory.figures(listOf(outing(1, km = 10.0, lean = LeanSummary(LeanStatus.NOT_MOUNTED)))).curves)
    }

    @Test
    fun filtersByBikeAndSurface() {
        val outings = listOf(
            outing(day(2026, 4, 1), bike = "Tracer", surface = RoadSurface.DRY),
            outing(day(2026, 4, 2), bike = "Tracer", surface = RoadSurface.WET),
            outing(day(2026, 4, 3), bike = "Africa", surface = RoadSurface.DRY),
            outing(day(2026, 4, 4), bike = null, surface = null),
        )
        fun count(f: HistoryFilter) = RideHistory.months(outings, f).sumOf { it.figures.outings }
        assertEquals(4, count(HistoryFilter()))
        assertEquals(2, count(HistoryFilter(bike = "tracer")))
        assertEquals(2, count(HistoryFilter(surface = SurfaceFilter.DRY)))
        assertEquals(1, count(HistoryFilter(bike = "Tracer", surface = SurfaceFilter.WET)))
        assertEquals(1, count(HistoryFilter(surface = SurfaceFilter.UNSPECIFIED)))
        assertEquals(0, count(HistoryFilter(surface = SurfaceFilter.DAMP)))
        assertEquals(RoadSurface.WET, SurfaceFilter.WET.surface)
        assertNull(SurfaceFilter.UNSPECIFIED.surface)
    }
}
