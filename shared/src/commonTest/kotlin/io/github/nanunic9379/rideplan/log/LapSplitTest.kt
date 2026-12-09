package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.track.addCircuit
import io.github.nanunic9379.rideplan.track.deleteCircuit
import io.github.nanunic9379.rideplan.track.saveCircuitSession
import kotlinx.coroutines.test.runTest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lap split (#476) on synthetic circuits: a round track of [R] metres, ridden anticlockwise, with
 * the line at its southern point (the bike goes east over it). One fix a second, like a phone.
 */
class LapSplitTest {
    private companion object {
        const val R = 300.0
        const val LAT0 = 43.997
        const val LON0 = 11.371
        const val T0 = 1_000_000L
        val KX = 111_320.0 * cos(LAT0 * PI / 180)
        const val KY = 110_540.0
        /** One lap at 30 m/s. */
        val LAP_S = 2 * PI * R / 30.0
        val LINE = StartFinishLine(LAT0 - R / KY, LON0)
    }

    /** A ride on the round track; [phi] is the angle on it, -PI/2 at the line. */
    private class Sim(var phi: Double) {
        val fixes = ArrayList<Fix>()
        var t = 0L
        /** Metres outside the racing line: a wide pass, or a GPS that drifts. */
        var offsetM = 0.0

        init { fix(0.0) }

        fun at(): LatLon {
            val r = R + offsetM
            return LatLon(LAT0 + r * sin(phi) / KY, LON0 + r * cos(phi) / KX)
        }

        fun fix(speed: Double) {
            fixes += Fix(at(), T0 + t, speedMps = speed, accuracyM = 5.0)
        }

        /** Rides [seconds] at [mps]; with [record] false the phone gets no fix (a GPS gap). */
        fun ride(seconds: Double, mps: Double = 30.0, record: Boolean = true) {
            repeat(seconds.toInt()) {
                t += 1000
                phi += mps / R
                if (record) fix(mps)
            }
        }

        fun laps(n: Double, mps: Double = 30.0) = ride(n * 2 * PI * R / mps, mps)

        fun still(seconds: Int, record: Boolean = true) {
            repeat(seconds) {
                t += 1000
                if (record) fix(0.0)
            }
        }
    }

    /**
     * Starts 615 m before the line (20 s and half a second), standing for a few seconds first:
     * the fixes then fall either side of the line, never on it.
     */
    private fun sim(): Sim = Sim(-PI / 2 - 2.05).apply { still(5) }

    @Test
    fun steadyLapsAreSplitAtTheLine() {
        val s = sim()
        s.ride(20.0)
        s.laps(5.0)
        s.ride(20.0)
        s.still(30)
        val r = LapSplit.split(s.fixes, LINE)
        assertEquals(listOf(LapKind.OUT, LapKind.TIMED, LapKind.TIMED, LapKind.TIMED, LapKind.TIMED, LapKind.TIMED, LapKind.IN), r.laps.map { it.kind })
        r.laps.filter { it.kind == LapKind.TIMED }.forEach {
            assertTrue(abs(it.seconds - LAP_S) < 0.3, "lap ${it.seconds} vs $LAP_S")
            assertFalse(it.uncertain)
            assertTrue(abs(it.km - 2 * PI * R / 1000) < 0.05, "km ${it.km}")
        }
        assertTrue(abs(r.laps.first().seconds - 20.0) < 1.5, "out lap ${r.laps.first().seconds}")
        assertEquals(0, r.pitStops)
        // The direction is learned on the first pass: east.
        val bearing = assertNotNull(r.line.bearingDeg)
        assertTrue(abs(bearing - 90.0) < 5, "bearing $bearing")
        // The laps follow each other in time.
        r.laps.zipWithNext().forEach { (a, b) -> assertTrue(abs(a.startS + a.seconds - b.startS) < 0.01) }
    }

    @Test
    fun theTimeOverTheLineIsInterpolatedBetweenFixes() {
        // Fixes at whole seconds never fall on the line: the lap still comes out to the tenth.
        val s = sim()
        s.ride(20.0, 29.0)
        s.laps(3.0, 29.0)
        s.ride(20.0, 29.0)
        s.still(30)
        val lap = 2 * PI * R / 29.0
        val timed = LapSplit.split(s.fixes, LINE).laps.filter { it.kind == LapKind.TIMED }
        assertEquals(3, timed.size)
        timed.forEach { assertTrue(abs(it.seconds - lap) < 0.3, "lap ${it.seconds} vs $lap") }
    }

    @Test
    fun passesTheOtherWayAreNotLaps() {
        val s = sim()
        s.ride(20.0)
        s.laps(3.0)
        s.ride(20.0)
        s.still(30)
        // A line set for the other direction: every pass goes through it backwards.
        val r = LapSplit.split(s.fixes, LINE.copy(bearingDeg = 270.0))
        assertTrue(r.laps.isEmpty())
        // The right direction given up front: same laps as learned.
        val given = LapSplit.split(s.fixes, LINE.copy(bearingDeg = 90.0))
        assertEquals(3, given.laps.count { it.kind == LapKind.TIMED })
    }

    @Test
    fun standingAtTheLineCrossesNothing() {
        // The GPS wanders back and forth over the line with the bike parked on it.
        val fixes = (0 until 60).map { i ->
            val dLon = (if (i % 2 == 0) -6.0 else 6.0) / KX
            Fix(LatLon(LINE.lat, LINE.lon + dLon), T0 + i * 1000L, speedMps = 0.4, accuracyM = 8.0)
        }
        val line = LINE.copy(bearingDeg = 90.0)
        val speeds = DoubleArray(fixes.size) { 0.4 }
        assertTrue(LapSplit.crossings(fixes, speeds, line).isEmpty())
        assertTrue(LapSplit.split(fixes, line).laps.isEmpty())
    }

    @Test
    fun aGpsGapMakesTheLapUncertain() {
        val s = sim()
        s.ride(20.0)
        s.laps(1.0)
        // Lap 2: eight seconds without fixes halfway round.
        s.ride(LAP_S / 2)
        s.ride(8.0, record = false)
        s.ride(LAP_S / 2 - 8)
        s.laps(2.0)
        s.ride(20.0)
        s.still(30)
        val r = LapSplit.split(s.fixes, LINE)
        val timed = r.laps.filter { it.kind == LapKind.TIMED }
        assertEquals(4, timed.size)
        assertTrue(timed[1].uncertain)
        assertFalse(timed[0].uncertain)
        assertFalse(timed[2].uncertain)
        // An uncertain lap is never the best, even when it looks fastest.
        val best = assertNotNull(CircuitSession("c", "C", r.line, r.laps).best)
        assertFalse(best.uncertain)
    }

    @Test
    fun aGapOverTheLineMakesBothLapsUncertain() {
        val s = sim()
        s.ride(20.0)
        s.laps(2.0)
        // Just before the second time over the line the GPS drops for five seconds.
        s.ride(LAP_S - 3)
        s.ride(5.0, record = false)
        s.ride(LAP_S - 2)
        s.laps(1.0)
        s.ride(20.0)
        s.still(30)
        val timed = LapSplit.split(s.fixes, LINE).laps.filter { it.kind == LapKind.TIMED }
        assertEquals(5, timed.size)
        assertEquals(listOf(false, false, true, true, false), timed.map { it.uncertain })
    }

    @Test
    fun aMissedCrossingShowsAsALapOfOddLength() {
        val s = sim()
        s.ride(20.0)
        s.laps(2.0)
        // On the third time round the GPS puts the bike 60 m wide at the line: the gate misses it.
        s.ride(LAP_S - 10)
        s.offsetM = 60.0
        s.ride(20.0)
        s.offsetM = 0.0
        s.ride(LAP_S - 10)
        s.laps(2.0)
        s.ride(20.0)
        s.still(30)
        val timed = LapSplit.split(s.fixes, LINE).laps.filter { it.kind == LapKind.TIMED }
        assertEquals(5, timed.size)
        val double = timed.single { it.seconds > LAP_S * 1.5 }
        assertTrue(double.uncertain)
        assertEquals(1, timed.count { it.uncertain })
    }

    @Test
    fun aPitStopSplitsTheSessionIntoRuns() {
        val s = sim()
        s.ride(20.0)
        s.laps(3.0)
        s.ride(20.0)
        s.still(90)
        // Out of the pits 19 s past the line: to it, two laps, 20 s more.
        s.ride(190.0)
        s.still(30)
        val r = LapSplit.split(s.fixes, LINE)
        assertEquals(1, r.pitStops)
        assertEquals(
            listOf(LapKind.OUT, LapKind.TIMED, LapKind.TIMED, LapKind.TIMED, LapKind.IN, LapKind.OUT, LapKind.TIMED, LapKind.TIMED, LapKind.IN),
            r.laps.map { it.kind },
        )
        assertEquals(listOf(1, 1, 1, 1, 1, 2, 2, 2, 2), r.laps.map { it.stint })
        r.laps.filter { it.kind == LapKind.TIMED }.forEach { assertTrue(abs(it.seconds - LAP_S) < 0.3) }
    }

    @Test
    fun thePhoneLosingTheGpsInTheGarageIsAPitStop() {
        val s = sim()
        s.ride(20.0)
        s.laps(2.0)
        s.ride(20.0)
        s.still(3)
        // Two minutes in the garage without a single fix, then out again from the same place.
        s.still(120, record = false)
        // Out again 19 s past the line: to it, two laps, 20 s more.
        s.ride(190.0)
        s.still(30)
        val r = LapSplit.split(s.fixes, LINE)
        assertEquals(1, r.pitStops)
        assertEquals(4, r.laps.count { it.kind == LapKind.TIMED })
        assertTrue(r.laps.none { it.uncertain })
    }

    @Test
    fun aSlowLapIsTimedButNotTheBest() {
        val s = sim()
        s.ride(20.0)
        s.laps(2.0)
        s.laps(1.0, 20.0)
        s.laps(1.0)
        s.ride(20.0)
        s.still(30)
        val r = LapSplit.split(s.fixes, LINE)
        val timed = r.laps.filter { it.kind == LapKind.TIMED }
        assertEquals(4, timed.size)
        assertTrue(timed.none { it.uncertain })
        val slow = timed.maxBy { it.seconds }
        assertTrue(slow.seconds > LAP_S * 1.3)
        val best = assertNotNull(CircuitSession("c", "C", r.line, r.laps).best)
        assertTrue(abs(best.seconds - LAP_S) < 0.3)
    }

    @Test
    fun aPitLaneOverTheLineBelongsToTheOutAndInLaps() {
        // Out of the garage 90 m before the line and back in about 80 m after it.
        val s = Sim(-PI / 2 - 0.3)
        s.laps(4.0)
        s.ride(6.0)
        s.still(30)
        val r = LapSplit.split(s.fixes, LINE)
        assertEquals(listOf(LapKind.OUT, LapKind.TIMED, LapKind.TIMED, LapKind.IN), r.laps.map { it.kind })
        assertTrue(abs(r.laps.first().seconds - (3 + LAP_S)) < 1.5, "out ${r.laps.first().seconds}")
        assertTrue(abs(r.laps.last().seconds - (3 + LAP_S)) < 1.5, "in ${r.laps.last().seconds}")
    }

    @Test
    fun tooLittleIsNoLap() {
        assertTrue(LapSplit.split(emptyList(), LINE).laps.isEmpty())
        val s = sim()
        s.ride(10.0)
        s.still(30)
        val r = LapSplit.split(s.fixes, LINE)
        assertTrue(r.laps.isEmpty())
        assertNull(CircuitSession("c", "C", r.line, r.laps).best)
    }

    @Test
    fun lapTimesShowTenths() {
        assertEquals("1:52.4", LapSplit.format(112.44))
        assertEquals("1:00.0", LapSplit.format(59.96))
        assertEquals("0:05.0", LapSplit.format(5.0))
        assertEquals("10:00.5", LapSplit.format(600.5))
    }

    @Test
    fun theCircuitCheckSendsOnlyARoundedPosition() {
        val url = CircuitCheck.url(LatLon(43.99712345, 11.37189))
        assertTrue(url.startsWith(CircuitCheck.BASE_URL + "?data="))
        assertTrue("43.997%2C11.372" in url, url)
        assertFalse("4399712" in url)
        assertEquals("-0.123", CircuitCheck.coord(-0.12345))
        assertEquals("0.000", CircuitCheck.coord(-0.0004))
    }

    @Test
    fun theCircuitCheckAnswer() = runTest {
        assertEquals(CircuitCheck.Outcome.NOT_A_CIRCUIT, CircuitCheck.parse("""{"version":0.6,"elements":[]}"""))
        assertEquals(CircuitCheck.Outcome.CIRCUIT, CircuitCheck.parse("""{"elements":[{"type":"way","id":4567}]}"""))
        assertEquals(CircuitCheck.Outcome.UNAVAILABLE, CircuitCheck.parse("<html>busy</html>"))
        assertEquals(CircuitCheck.Outcome.UNAVAILABLE, CircuitCheck.parse("""{"remark":"timeout"}"""))
        assertEquals(CircuitCheck.Outcome.UNAVAILABLE, CircuitCheck.check(LINE.point) { error("offline") })
        assertEquals(CircuitCheck.Outcome.CIRCUIT, CircuitCheck.check(LINE.point) { """{"elements":[{"type":"way","id":1}]}""" })
    }

    @Test
    fun sessionsAreOutingsOfTheCircuitsRide() {
        val circuit = Circuit("c1", "Home track", LINE, createdAt = 1)
        var data = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0)).addCircuit(circuit)

        fun session(): OutingTrack {
            val s = sim()
            s.ride(20.0)
            s.laps(3.0)
            s.ride(20.0)
            s.still(30)
            val r = LapSplit.split(s.fixes, LINE)
            return TrackRecorder.build(s.fixes, "", 1, 1, null, GpsCounters())!!
                .copy(circuit = CircuitSession(circuit.id, circuit.name, r.line, r.laps, r.pitStops))
        }

        val (first, at1) = data.saveCircuitSession(data.circuits.single(), session(), 10_000)
        val (rideId, day) = assertNotNull(at1)
        assertEquals(10_000, day)
        val saved = first.circuits.single()
        assertEquals(rideId, saved.rideId)
        // The learned direction is kept with the circuit.
        assertNotNull(saved.line.bearingDeg)
        assertEquals("Home track", first.rides.single { it.id == rideId }.name)
        assertNotNull(first.track(rideId, 10_000)?.circuit)

        // The next session is another outing of the same ride.
        val (second, at2) = first.saveCircuitSession(saved, session(), 20_000)
        assertEquals(rideId, at2?.first)
        assertEquals(1, second.rides.size)
        assertEquals(2, second.tracks.count { it.circuit?.circuitId == circuit.id })

        // Forgetting the circuit keeps its sessions in the log.
        data = second.deleteCircuit(circuit.id)
        assertTrue(data.circuits.isEmpty())
        assertEquals(2, data.tracks.size)
    }
}
