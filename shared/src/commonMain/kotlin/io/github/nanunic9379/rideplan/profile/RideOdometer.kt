package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.OutingTrack
import kotlin.math.roundToInt

/**
 * Rides feed the odometer (#573). When a recorded ride is saved (background detection, navigation,
 * track session) its distance, rounded to whole km, is added to the odometer of the bike of the
 * outing, or of the default bike when the outing has none, if that bike has
 * [Bike.odometerFromRides] on.
 *
 * Each ride counts once: its key is kept in [ProfileData.odometerCounted]. Deleting an outing does
 * not subtract the km: the bike did ride them, and the rider can correct the odometer by hand.
 */
object RideOdometer {
    /** Keys remembered; far more than the rides of any odometer interval, the oldest are forgotten first. */
    const val MAX_COUNTED = 1000

    /** The identity of a ride: when it started, which no two rides share; else its outing. */
    fun key(track: OutingTrack): String =
        if (track.startedAt > 0) "t${track.startedAt}" else "r${track.rideId}@${track.day}"

    /** Whole km of a distance; never negative. */
    fun wholeKm(distanceKm: Double): Int = if (distanceKm.isFinite()) distanceKm.roundToInt().coerceAtLeast(0) else 0
}

/**
 * Adds the ride of [track] to the odometer of [bikeId] (default bike when null or not in the garage);
 * the profile unchanged when the ride was already counted, there is no bike, or the bike's switch is off.
 */
fun ProfileData.countOdometer(track: OutingTrack, bikeId: String?): ProfileData {
    val key = RideOdometer.key(track)
    if (key in odometerCounted) return this
    val bike = bikes.firstOrNull { it.id == bikeId } ?: defaultBike ?: return this
    if (!bike.odometerFromRides) return this
    val km = RideOdometer.wholeKm(track.summary.km)
    return copy(
        bikes = bikes.map { if (it.id == bike.id) it.copy(odometerKm = it.odometerKm + km) else it },
        odometerCounted = (odometerCounted + key).takeLast(RideOdometer.MAX_COUNTED),
    )
}

/** The odometer of the default bike counts the rides detected in the background (#610). */
val ProfileData.countsOdometer: Boolean get() = defaultBike?.odometerFromRides == true

/** Switches the odometer count of the default bike (#610); the profile unchanged when there is no bike. */
fun ProfileData.withOdometerCounting(on: Boolean): ProfileData {
    val bike = defaultBike ?: return this
    if (bike.odometerFromRides == on) return this
    return copy(bikes = bikes.map { if (it.id == bike.id) it.copy(odometerFromRides = on) else it })
}

/**
 * Moves the removed "odometer only" setting (#573) to the two independent switches (#610): the
 * odometer of the default bike stays on, saving rides is the other switch and is left to the
 * caller (turn it off when [detectionWasOn] and the option was set). [detectionWasOn] is the old automatic detection
 * switch: the option meant nothing while it was off, so nothing changes then.
 */
fun ProfileData.migrateOdometerOnly(detectionWasOn: Boolean): ProfileData {
    if (!settings.detectionOdometerOnly) return this
    val cleared = copy(settings = settings.copy(detectionOdometerOnly = false))
    return if (detectionWasOn) cleared.withOdometerCounting(true) else cleared
}

/** Counting km in the background runs the always-on detection (#610): turning it on needs the rider's consent first. */
object OdometerConsent {
    fun needsAsking(turningOn: Boolean, consented: Boolean): Boolean = turningOn && !consented
}

/**
 * The odometer count of a bike being edited (#611): a NEW bike starts with it on, so the maintenance
 * list advances by itself; an existing bike keeps what it had. Turning it on still goes through
 * [OdometerConsent]: a new bike saved with it on and no consent yet is saved with it off if the
 * rider says "Not now".
 */
object NewBikeOdometer {
    fun initial(old: Bike?): Boolean = old?.odometerFromRides ?: true

    /** What is saved: the wish of the rider, unless the consent was needed and refused. */
    fun saved(wanted: Boolean, consented: Boolean, consentGiven: Boolean): Boolean =
        wanted && (consented || consentGiven)
}
