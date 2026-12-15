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
