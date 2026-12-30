package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackSummary
import io.github.nanunic9379.rideplan.personal.DetectionPlan
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Rides feed the odometer of the bike (#573): rounded km, once per ride, only with the bike's switch on. */
class RideOdometerTest {
    private val empty = ProfileData(profile = Profile(id = "me", createdAt = 0L))
    private val bikeA = Bike(id = "a", name = "A", odometerKm = 1000, odometerFromRides = true)
    private val bikeB = Bike(id = "b", name = "B", odometerKm = 500, odometerFromRides = true)

    private fun track(km: Double, startedAt: Long = 1_000L) =
        OutingTrack("", 0, startedAt, "", TrackSummary(km, 1500, 1800, 60.0))

    private fun garage(vararg bikes: Bike) = empty.copy(bikes = bikes.toList(), defaultBikeId = bikes.firstOrNull()?.id)

    @Test
    fun theDistanceIsRoundedToWholeKm() {
        assertEquals(1043, garage(bikeA).countOdometer(track(42.6), null).bikes.single().odometerKm)
        assertEquals(1042, garage(bikeA).countOdometer(track(42.4), null).bikes.single().odometerKm)
        assertEquals(1000, garage(bikeA).countOdometer(track(0.3), null).bikes.single().odometerKm)
        assertEquals(1000, garage(bikeA).countOdometer(track(Double.NaN), null).bikes.single().odometerKm)
    }

    @Test
    fun aRideCountsOnlyOnce() {
        val once = garage(bikeA).countOdometer(track(10.0), null)
        val twice = once.countOdometer(track(10.0), null)
        assertEquals(1010, twice.bikes.single().odometerKm)
        assertEquals(once, twice)
        // Another ride, another start: counts.
        assertEquals(1020, twice.countOdometer(track(10.0, startedAt = 2_000L), null).bikes.single().odometerKm)
    }

    @Test
    fun theKmBeforeARefuellingOnTheWayAreNotOnTheNewTank() {
        val b = bikeB.copy(tankLitres = 15.0, kmPerLitre = 20.0)
        // 250 km, the tank is filled, 50 km more; the ride is saved as a whole.
        val filled = garage(bikeA, b).markRefuelledOnTheWay(1_000L, 250.0, "b", 5_000L)
        assertEquals(0, filled.bikes.first { it.id == "b" }.kmSinceRefuel)
        val saved = filled.countOdometer(track(300.0), "b")
        val bike = saved.bikes.first { it.id == "b" }
        assertEquals(800, bike.odometerKm)
        assertEquals(50, bike.kmSinceRefuel)
        assertEquals(1000, saved.bikes.first { it.id == "a" }.odometerKm)
        assertTrue(saved.odometerLives.isEmpty())
        // Once only, as any ride, also when navigation ends after it was saved.
        assertEquals(saved, saved.countOdometer(track(300.0), "b"))
        assertEquals(saved, saved.endOdometerLive(1_000L, 300.0))
        // Navigation ends first.
        val ended = filled.endOdometerLive(1_000L, 300.0)
        assertEquals(800, ended.bikes.first { it.id == "b" }.odometerKm)
        assertEquals(800, ended.countOdometer(track(300.0), "b").bikes.first { it.id == "b" }.odometerKm)
    }

    @Test
    fun aTankFilledFromTheWidgetOnTheWayCountsAsOneFilledInNavigation() {
        val data = garage(bikeA, bikeB.copy(tankLitres = 15.0, kmPerLitre = 20.0))
        val moved = data.markRefuelled("b", 5_000L).moveRefuelOnTheWay(1_000L, 250.0, "b")
        assertEquals(data.markRefuelledOnTheWay(1_000L, 250.0, "b", 5_000L), moved)
        assertEquals(50, moved.countOdometer(track(300.0), "b").bikes.first { it.id == "b" }.kmSinceRefuel)
        // An odometer never set, or not counted from the rides, stays as it is.
        val new = garage(bikeA.copy(odometerKm = 0)).markRefuelled(null, 5_000L)
        assertEquals(new, new.moveRefuelOnTheWay(1_000L, 250.0, null))
        val byHand = garage(bikeA.copy(odometerFromRides = false)).markRefuelled(null, 5_000L)
        assertEquals(byHand, byHand.moveRefuelOnTheWay(1_000L, 250.0, null))
    }

    @Test
    fun aFillUpOrAnUndoOutsideNavigationIsSeenOnce() {
        val watch = RefuelWatch(10L)
        assertEquals(RefuelWatch.Change.NONE, watch.now(10L))
        assertEquals(RefuelWatch.Change.FILLED, watch.now(20L))
        assertEquals(RefuelWatch.Change.NONE, watch.now(20L))
        assertEquals(RefuelWatch.Change.UNDONE, watch.now(10L))
        assertEquals(RefuelWatch.Change.UNDONE, watch.now(null))
        // Saved by navigation itself: no news, but the widget can take it back.
        watch.saved(30L)
        assertEquals(RefuelWatch.Change.NONE, watch.now(30L))
        assertEquals(RefuelWatch.Change.UNDONE, watch.now(null))
        assertEquals(RefuelWatch.Change.FILLED, watch.now(40L))
    }

    @Test
    fun aRideRefuelledOnTheWayGoesToTheBikeChosenAtTheEnd() {
        val a = bikeA.copy(tankLitres = 12.0, kmPerLitre = 20.0, lastRefuelKm = 900, lastRefuelAt = 10L, litresAfterRefuel = 12.0)
        val b = bikeB.copy(tankLitres = 15.0, kmPerLitre = 20.0)
        val saved = garage(a, b).markRefuelledOnTheWay(1_000L, 250.0, null, 5_000L).countOdometer(track(300.0), "b")
        val left = saved.bikes.first { it.id == "a" }
        assertEquals(1000, left.odometerKm)
        assertEquals(100, left.kmSinceRefuel)
        val ridden = saved.bikes.first { it.id == "b" }
        assertEquals(800, ridden.odometerKm)
        assertEquals(50, ridden.kmSinceRefuel)
        assertEquals(15.0, ridden.litresAfterRefuel)
    }

    @Test
    fun anOdometerNeverSetIsNotGuessedFromARefuelling() {
        val new = garage(bikeA.copy(odometerKm = 0, tankLitres = 12.0, kmPerLitre = 20.0)).markRefuelledOnTheWay(1_000L, 250.0, null, 5_000L)
        assertEquals(0, new.bikes.single().odometerKm)
        assertEquals(null, new.bikes.single().lastRefuelKm)
        // The rider never tapped "Refuelled" with an odometer: nothing to end.
        assertEquals(new, new.endOdometerLive(1_000L, 300.0))
    }

    @Test
    fun theBikeOfTheOutingWinsOverTheDefault() {
        val data = garage(bikeA, bikeB).countOdometer(track(20.0), "b")
        assertEquals(1000, data.bikes.first { it.id == "a" }.odometerKm)
        assertEquals(520, data.bikes.first { it.id == "b" }.odometerKm)
        // Unknown or missing bike: the default one.
        assertEquals(1020, garage(bikeA, bikeB).countOdometer(track(20.0), "gone").bikes.first { it.id == "a" }.odometerKm)
        assertEquals(1020, garage(bikeA, bikeB).countOdometer(track(20.0), null).bikes.first { it.id == "a" }.odometerKm)
    }

    @Test
    fun nothingWithoutBikesOrWithTheSwitchOff() {
        assertEquals(empty, empty.countOdometer(track(20.0), null))
        val off = garage(bikeA.copy(odometerFromRides = false))
        assertEquals(off, off.countOdometer(track(20.0), null))
        assertFalse(Bike(id = "x", name = "x").odometerFromRides)
    }

    @Test
    fun theMemoryOfCountedRidesIsCapped() {
        var data = garage(bikeA)
        repeat(RideOdometer.MAX_COUNTED + 5) { i -> data = data.countOdometer(track(1.0, startedAt = 1L + i), null) }
        assertEquals(RideOdometer.MAX_COUNTED, data.odometerCounted.size)
        assertTrue(RideOdometer.key(track(1.0, startedAt = 1L + RideOdometer.MAX_COUNTED + 4)) in data.odometerCounted)
    }

    @Test
    fun savingTheTrackOfAnOutingCountsItOnceAndDeletingItKeepsTheKm() {
        val ride = Ride(
            name = "Out",
            track = emptyList(),
            stops = listOf(Stop(null, LatLon(45.0, 9.0)), Stop(null, LatLon(45.1, 9.1))),
            source = Ride.Source.GPX,
        )
        val (saved, id) = garage(bikeA, bikeB).save(ride, null, 1L)
        val marked = saved.markRidden(id, 5L, "B", bikeId = "b", track = track(30.0).copy(rideId = id, day = 5L))
        assertEquals(530, marked.bikes.first { it.id == "b" }.odometerKm)
        // The same outing recorded again (the track is replaced): not counted twice.
        val again = marked.attachTrack(id, 5L, track(30.0))
        assertEquals(530, again.bikes.first { it.id == "b" }.odometerKm)
        // Deleting the outing does not take the km back, nor allow them to be counted again.
        val deleted = again.undoRidden(id)
        assertEquals(530, deleted.bikes.first { it.id == "b" }.odometerKm)
        assertTrue(RideOdometer.key(track(30.0)) in deleted.odometerCounted)
    }

    @Test
    fun theOdometerRunsTheDetectionEvenWithRidesNotSaved() {
        val emergency = EmergencySettings()
        val odometer = DetectionPlan.of(rideDetection = false, crashDetection = false, emergency = emergency, countOdometer = true)
        assertTrue(odometer.running)
        assertTrue(odometer.followsRides)
        assertFalse(odometer.recordRides)
        // GPS only, as before: no sensors for the lean statistics.
        assertFalse(odometer.needsSensors(leanStats = true))
        assertEquals(DetectionPlan.RIDE_END_AFTER_MS, odometer.restAfterMs)
        // Saving rides is the other switch: it needs no odometer.
        val saving = DetectionPlan.of(rideDetection = true, crashDetection = false, emergency = emergency)
        assertTrue(saving.recordRides)
        assertFalse(saving.countOdometer)
        assertTrue(saving.needsSensors(leanStats = true))
        // Both on: one detection serves both.
        val both = DetectionPlan.of(rideDetection = true, crashDetection = false, emergency = emergency, countOdometer = true)
        assertTrue(both.recordRides && both.countOdometer)
        assertFalse(DetectionPlan.of(rideDetection = false, crashDetection = false, emergency = emergency).running)
        assertFalse(DetectionPlan.OFF.running)
    }

    @Test
    fun theOdometerSwitchFollowsTheDefaultBike() {
        val on = garage(bikeA, bikeB)
        assertTrue(on.countsOdometer)
        val off = on.withOdometerCounting(false)
        assertFalse(off.countsOdometer)
        assertEquals(true, off.bikes.first { it.id == "b" }.odometerFromRides)
        assertTrue(off.withOdometerCounting(true).countsOdometer)
        // No bike: nothing to count for.
        assertFalse(empty.countsOdometer)
        assertEquals(empty, empty.withOdometerCounting(true))
    }

    @Test
    fun oldOdometerOnlyBecomesTheOdometerSwitchWithRidesNotSaved() {
        val old = garage(bikeA.copy(odometerFromRides = false))
            .let { it.copy(settings = it.settings.copy(detectionOdometerOnly = true)) }
        val migrated = old.migrateOdometerOnly(detectionWasOn = true)
        assertTrue(migrated.countsOdometer)
        assertFalse(migrated.settings.detectionOdometerOnly)
        // The option meant nothing while the detection was off: only the old flag goes.
        val idle = old.migrateOdometerOnly(detectionWasOn = false)
        assertFalse(idle.countsOdometer)
        assertFalse(idle.settings.detectionOdometerOnly)
        // Without the old option nothing changes.
        val plain = garage(bikeA.copy(odometerFromRides = false))
        assertEquals(plain, plain.migrateOdometerOnly(detectionWasOn = true))
    }

    @Test
    fun turningTheOdometerOnAsksForConsentFirst() {
        assertTrue(OdometerConsent.needsAsking(turningOn = true, consented = false))
        assertFalse(OdometerConsent.needsAsking(turningOn = true, consented = true))
        // Off never asks.
        assertFalse(OdometerConsent.needsAsking(turningOn = false, consented = false))
    }

    @Test
    fun aNewBikeCountsRidesButAnExistingOneKeepsItsChoice() {
        assertTrue(NewBikeOdometer.initial(null))
        assertTrue(NewBikeOdometer.initial(bikeA.copy(odometerFromRides = true)))
        assertFalse(NewBikeOdometer.initial(bikeA.copy(odometerFromRides = false)))
    }

    @Test
    fun aNewBikeWithoutConsentIsSavedOffWhenTheRiderRefuses() {
        assertTrue(NewBikeOdometer.saved(wanted = true, consented = true, consentGiven = false))
        assertTrue(NewBikeOdometer.saved(wanted = true, consented = false, consentGiven = true))
        assertFalse(NewBikeOdometer.saved(wanted = true, consented = false, consentGiven = false))
        assertFalse(NewBikeOdometer.saved(wanted = false, consented = true, consentGiven = true))
    }

    @Test
    fun kmAreCountedWhileRidingAndTheEndAddsOnlyTheRest() {
        var data = garage(bikeA).countOdometerLive(7L, 2.9).countOdometerLive(7L, 4.1)
        assertEquals(1004, data.bikes.single().odometerKm)
        assertEquals(data, data.countOdometerLive(7L, 4.6))
        data = data.settleOdometerLive(7L) { it.countOdometer(track(10.6), null) }
        assertEquals(1011, data.bikes.single().odometerKm)
        assertTrue(data.odometerLives.isEmpty())
    }

    @Test
    fun aRideCutShortKeepsItsLiveKm() {
        val killed = garage(bikeA).countOdometerLive(7L, 6.0)
        // The next ride starts its own count; its end touches only its own km.
        val next = killed.countOdometerLive(8L, 3.0)
        assertEquals(1009, next.bikes.single().odometerKm)
        assertEquals(1010, next.settleOdometerLive(8L) { it.countOdometer(track(4.0), null) }.bikes.single().odometerKm)
        // Its recording found at the next start is counted in place of the live km, also with another ride already on.
        assertEquals(1012, killed.settleOdometerLive(7L) { it.countOdometer(track(12.0), null) }.bikes.single().odometerKm)
    }

    @Test
    fun theLiveCountStaysOnTheBikeItBeganWith() {
        val data = garage(bikeA, bikeB).countOdometerLive(7L, 4.0).copy(defaultBikeId = "b").countOdometerLive(7L, 6.0)
        assertEquals(1006, data.bikes.first { it.id == "a" }.odometerKm)
        assertEquals(bikeB.odometerKm, data.bikes.first { it.id == "b" }.odometerKm)
    }

    @Test
    fun aRideSettledWhileTheNextOneAlreadyCounts() {
        val both = garage(bikeA).countOdometerLive(1_000_000L, 40.0).countOdometerLive(9_000_000L, 2.0)
        val id = both.liveRideNear(1_050_000L)
        assertEquals(1_000_000L, id)
        assertEquals(1043, both.settleOdometerLive(id) { it.countOdometer(track(41.0), null) }.bikes.single().odometerKm)
        // A recording that starts far from any live count has none.
        assertEquals(null, both.liveRideNear(5_000_000L))
    }

    @Test
    fun aRecordingCutShortTakesNothingAway() {
        val live = garage(bikeA).countOdometerLive(7L, 100.0)
        assertEquals(1100, live.settleOdometerLive(7L) { it.countOdometer(track(65.0), null) }.bikes.single().odometerKm)
    }

    @Test
    fun aRideEndsOnTheBikeItBeganWith() {
        val live = garage(bikeA, bikeB).countOdometerLive(7L, 60.0).copy(defaultBikeId = "b")
        val done = live.settleOdometerLive(7L) { it.countOdometer(track(62.0), null) }
        assertEquals(1062, done.bikes.first { it.id == "a" }.odometerKm)
        assertEquals(500, done.bikes.first { it.id == "b" }.odometerKm)
    }

    @Test
    fun aSaveThatCountsNothingLeavesTheLiveKm() {
        val live = garage(bikeA).countOdometerLive(7L, 4.0)
        val off = live.copy(bikes = live.bikes.map { it.copy(odometerFromRides = false) })
        assertEquals(1004, off.settleOdometerLive(7L) { it.countOdometer(track(9.0), null) }.bikes.single().odometerKm)
        val never = garage(bikeA.copy(odometerFromRides = false))
        assertEquals(never, never.countOdometerLive(7L, 4.0))
    }

    @Test
    fun theLengthWhileRecordingIsTheOneOfTheOuting() {
        val recorder = io.github.nanunic9379.rideplan.log.TrackRecorder()
        // 3 km at 15 m/s, then parked with a wandering position.
        (0..200).forEach { recorder.add(io.github.nanunic9379.rideplan.nav.Fix(io.github.nanunic9379.rideplan.ride.LatLon(44.0 + it * 15 / 111_195.0, 11.0), it * 1000L, speedMps = 15.0, accuracyM = 5.0)) }
        (201..400).forEach { recorder.add(io.github.nanunic9379.rideplan.nav.Fix(io.github.nanunic9379.rideplan.ride.LatLon(44.0 + (3000 + it % 7 * 3) / 111_195.0, 11.0), it * 1000L, speedMps = 0.2, accuracyM = 5.0)) }
        assertEquals(3.0, recorder.km, 0.01)
        assertEquals(recorder.build("r", 1L, 1L, trimStillTail = true)!!.summary.km, recorder.km, 0.01)
    }
}
