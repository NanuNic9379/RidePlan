package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.SavedStop
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackTest {
    @Test
    fun pointsSurviveTheCodec() {
        val points = listOf(
            TrackPoint(45.12345, 9.54321, 0, 0, 120),
            TrackPoint(45.12399, 9.54401, 3, 54, null),
            TrackPoint(-33.9, -70.6, 3700, null, -20),
        )
        assertEquals(points, TrackCodec.decodePoints(TrackCodec.encodePoints(points)))
        val ints = listOf(0, 12, -35, 41, 41, -3)
        assertEquals(ints, TrackCodec.decodeSeries(TrackCodec.encodeInts(ints)))
        assertEquals(emptyList(), TrackCodec.decodePoints(""))
    }

    /** Straight north at [mps], one fix a second, with a still part in the middle. */
    private fun fixes(seconds: Int, mps: Double, stillFrom: Int = -1, stillFor: Int = 0, alt: (Int) -> Double? = { null }): List<Fix> {
        var lat = 45.0
        return (0..seconds).map { s ->
            val still = s in stillFrom until stillFrom + stillFor
            if (s > 0 && !still) lat += mps / 111_195.0
            Fix(LatLon(lat, 9.0), 10_000L + s * 1000L, speedMps = if (still) 0.0 else mps, accuracyM = 5.0, altitudeM = alt(s))
        }
    }

    @Test
    fun summaryCountsMovingTimeStopsAndClimb() {
        // 20 m/s for 10 min, with a 3-minute stop after 5 min; climbing 1 m every 10 s with noise.
        val f = fixes(600, 20.0, stillFrom = 300, stillFor = 180) { s -> 200.0 + s / 10 + if (s % 2 == 0) 1.5 else -1.5 }
        val t = TrackRecorder.build(f, "r", 5, 1_000_000)!!
        assertEquals(420, t.summary.movingS, "moving")
        assertEquals(600, t.summary.totalS)
        assertEquals(1, t.summary.stops)
        assertTrue(abs(t.summary.km - 8.4) < 0.05, "km ${t.summary.km}")
        assertTrue(abs(t.summary.maxKmh - 72.0) < 0.1)
        assertTrue(abs(t.summary.averageKmh - 72.0) < 1.0)
        assertTrue(abs(t.summary.climbM!! - 60) <= 6, "climb ${t.summary.climbM}")
        assertEquals(1_000_000 - 600_000L, t.startedAt)
    }

    /**
     * The average can never be above the top speed (#296): the distance it divides must be ridden
     * in the moving time. A stop where the GPS position wanders by a few metres and a tunnel with no
     * fixes for a minute (then a first fix with no Doppler speed) must not push it up.
     */
    @Test
    fun averageStaysBelowTheTopSpeedWithStopsAndGaps() {
        val random = kotlin.random.Random(7)
        val f = ArrayList<Fix>()
        var lat = 45.0
        var s = 0
        fun ride(seconds: Int, mps: Double) = repeat(seconds) {
            s++; lat += mps / 111_195.0
            f += Fix(LatLon(lat, 9.0), s * 1000L, speedMps = mps, accuracyM = 5.0)
        }
        f += Fix(LatLon(lat, 9.0), 0L, speedMps = 0.0, accuracyM = 5.0)
        ride(300, 20.0)
        // A 4-minute stop: the position wanders up to 8 m around the bike, the speed stays 0.
        repeat(240) {
            s++
            val dLat = (random.nextDouble() - 0.5) * 16 / 111_195.0
            val dLon = (random.nextDouble() - 0.5) * 16 / 78_600.0
            f += Fix(LatLon(lat + dLat, 9.0 + dLon), s * 1000L, speedMps = random.nextDouble() * 0.6, accuracyM = 12.0)
        }
        ride(200, 15.0)
        // A tunnel: 60 s with no fix, ridden at 20 m/s; the first fix out of it has no speed.
        s += 60; lat += 60 * 20.0 / 111_195.0
        f += Fix(LatLon(lat, 9.0), s * 1000L, accuracyM = 8.0)
        ride(200, 18.0)
        val sum = TrackRecorder.build(f, "r", 5, 0)!!.summary
        assertTrue(sum.averageKmh <= sum.maxKmh, "average ${sum.averageKmh} over top ${sum.maxKmh}")
        // Ridden: 6 + 3 + 1.2 + 3.6 km in 760 s of riding; the stop is not distance.
        assertTrue(abs(sum.km - 13.8) < 0.15, "km ${sum.km}")
        assertTrue(abs(sum.movingS - 760) <= 2, "moving ${sum.movingS}")
    }

    /** A detected ride is saved after a 10-minute wait: that wait must not count as ride time. */
    @Test
    fun stillTailIsLeftOutOfADetectedRide() {
        // 10 min at 20 m/s, then 10 min parked with a wandering GPS at speed 0.
        val f = fixes(1200, 20.0, stillFrom = 601, stillFor = 600)
        val kept = TrackRecorder.build(f, "r", 5, 10_000_000L, trimStillTail = false, counters = null)!!
        assertEquals(1200, kept.summary.totalS)
        val t = TrackRecorder.build(f, "r", 5, 10_000_000L, trimStillTail = true, counters = null)!!
        assertEquals(600, t.summary.totalS)
        assertEquals(600, t.summary.movingS)
        assertTrue(abs(t.summary.averageKmh - 72.0) < 1.0)
        // The ride still started when it did.
        assertEquals(10_000_000L - 1_200_000L, t.startedAt)
        // A ride that never stopped is left whole.
        val moving = f.take(601)
        assertEquals(moving, TrackRecorder.withoutStillTail(moving))
    }

    @Test
    fun waitingBeforeTheStartIsNotAStop() {
        val f = fixes(400, 15.0, stillFrom = 0, stillFor = 200)
        assertEquals(0, TrackRecorder.build(f, "r", 5, 0)!!.summary.stops)
    }

    @Test
    fun recorderDropsBadFixesAndTooLittleIsNothing() {
        val r = TrackRecorder()
        r.add(Fix(LatLon(45.0, 9.0), 1000, accuracyM = 5.0))
        r.add(Fix(LatLon(45.0001, 9.0), 2000, accuracyM = 80.0)) // coarse
        r.add(Fix(LatLon(46.0, 9.0), 3000, accuracyM = 5.0)) // 110 km in 2 s
        r.add(Fix(LatLon(45.0001, 9.0), 4000, accuracyM = 5.0))
        assertEquals(2, r.all.size)
        assertNull(r.build("r", 1, 0), "11 m is not an outing")
    }

    @Test
    fun aLongDayIsSimplifiedButKeepsItsShape() {
        // Six hours of zig-zag, one fix a second.
        var lat = 45.0
        val f = (0..21_600).map { s ->
            lat += 15.0 / 111_195.0
            Fix(LatLon(lat, 9.0 + if ((s / 30) % 2 == 0) 0.0 else 0.002), s * 1000L, speedMps = 15.0, accuracyM = 4.0)
        }
        val t = TrackRecorder.build(f, "r", 1, 0)!!
        val points = t.decoded()
        assertTrue(points.size <= TrackRecorder.MAX_POINTS, "${points.size}")
        assertTrue(points.size > 500)
        assertTrue(t.points.length < 60_000, "${t.points.length} chars")
        assertEquals(f.last().point.lat, points.last().lat, 1e-5)
    }

    private fun ride(id: String, ridden: List<Long> = emptyList()) = SavedRide(
        id = id, name = id, savedAt = 1, km = 50.0, source = "GPX",
        stops = listOf(SavedStop("A", 45.0, 9.0), SavedStop("B", 45.05, 9.0), SavedStop("C", 45.2, 9.0)), ridden = ridden,
    )

    private fun data(vararg rides: SavedRide) = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = rides.toList())

    private val track = TrackRecorder.build(fixes(600, 20.0), "", 0, 0)!!

    @Test
    fun theTrackFollowsItsOuting() {
        var d = data(ride("a"), ride("b"))
        d = d.markRidden("a", 100, null, null, track)
        assertNotNull(d.track("a", 100))
        assertEquals("a", d.track("a", 100)!!.rideId)
        // Real km replace the planned ones in the stats and in the log.
        assertTrue(abs(d.stats.kmRidden - 12.0) < 0.1, "${d.stats.kmRidden}")
        // A track only for an outing that exists.
        assertEquals(d, d.attachTrack("b", 100, track))
        // Undo forgets it; the same day again without a track has none.
        assertNull(d.undoRidden("a").track("a", 100))
        // Survives the backup, and merging twice does not double it.
        val back = ProfileStore.decode(ProfileStore.encode(d))
        assertEquals(d.tracks, back.tracks)
        assertEquals(1, d.merge(back).first.tracks.size)
        assertTrue(data(ride("a", listOf(100))).merge(d).first.track("a", 100) != null)
        // Delete the track alone, or the whole ride with it.
        assertNull(d.deleteTrack("a", 100).track("a", 100))
        assertTrue(d.delete("a").tracks.isEmpty())
        val restored = d.delete("a").restoreDeletedRide(d.rides.first(), 0, d.tracks)
        assertNotNull(restored.track("a", 100))
    }

    @Test
    fun outingFacts() {
        val points = track.decoded()
        // The track runs north from 45.0 for 12 km: B (5.5 km) is on it, C (22 km) is not.
        assertEquals(1 to 2, OutingFacts.stopsReached(listOf(LatLon(45.0, 9.0), LatLon(45.05, 9.0), LatLon(45.2, 9.0)), points))
        assertNull(OutingFacts.stopsReached(listOf(LatLon(45.0, 9.0)), points))
        val exported = OutingFacts.exportRide("Morning", points, emptyList())!!
        // The first and last km are fuzzed, as for every share.
        assertTrue(exported.line.size >= 2)
        assertFalse(exported.line.first() == points.first().point)

        val curve = CurveStat(10, 6.0, 45.01, 9.0, true, 31, 20, 30, 70, 50, 65, 3.0, -1.0, false, 1.5, 0, "", "")
        val near = curve.copy(lat = 45.0102, maxLean = 26)
        val other = curve.copy(right = false, maxLean = -40)
        val tracks = listOf(
            track.copy(rideId = "a", day = 300, storedLean = LeanSummary(LeanStatus.OK, listOf(near, other))),
            track.copy(rideId = "a", day = 200, storedLean = LeanSummary(LeanStatus.OK, listOf(near.copy(maxLean = 22)))),
            track.copy(rideId = "a", day = 250),
        )
        assertEquals(listOf(200L to 22, 300L to 26), OutingFacts.sameCurve(curve, tracks).map { it.first to it.second.maxLean })

        val csv = OutingFacts.curvesCsv(LeanSummary(LeanStatus.OK, listOf(curve)))
        assertEquals(2, csv.trim().lines().size)
        assertEquals("1,10,6.0,right,31,20,30,70,50,65,3.0,-1.0,false,1.5,0,", csv.lines()[1], "no sideways acceleration on an older curve")
        assertTrue(csv.lines()[0].endsWith(",corrections,lateral_mps2"))
        assertTrue(OutingFacts.curvesCsv(LeanSummary(LeanStatus.OK, listOf(curve.copy(lateral = 6.4)))).lines()[1].endsWith(",0,6.4"))
        assertFalse("45.01" in csv, "no positions in the file")
    }
}
