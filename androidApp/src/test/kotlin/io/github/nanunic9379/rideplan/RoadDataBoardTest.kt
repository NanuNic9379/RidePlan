package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.route.RoadDataStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoadDataBoardTest {
    private val ride = "ride-1"
    private fun shown() = RoadDataBoard.status.value[ride]

    @After
    fun clean() {
        RoadDataBoard.status.value = emptyMap()
    }

    @Test
    fun aDownloadThatStoppedIsNotShownAsRunning() {
        val me = Any()
        RoadDataBoard.set(ride, RoadDataStatus.Downloading(40, 100), me)
        RoadDataBoard.stopped(ride, me, null)
        assertNull(shown())
        RoadDataBoard.set(ride, RoadDataStatus.Downloading(40, 100), me)
        RoadDataBoard.stopped(ride, me, RoadDataStatus.WaitingForWifi(100))
        assertEquals(RoadDataStatus.WaitingForWifi(100), shown())
    }

    @Test
    fun whatWasSaidSinceStays() {
        val me = Any()
        val other = Any()
        RoadDataBoard.set(ride, RoadDataStatus.Downloading(40, 100), me)
        // "Download now" replaced it, and says the same numbers.
        RoadDataBoard.set(ride, RoadDataStatus.Downloading(40, 100), other)
        RoadDataBoard.stopped(ride, me, null)
        assertEquals(RoadDataStatus.Downloading(40, 100), shown())
        RoadDataBoard.set(ride, RoadDataStatus.Ready)
        RoadDataBoard.stopped(ride, other, null)
        assertEquals(RoadDataStatus.Ready, shown())
    }
}
