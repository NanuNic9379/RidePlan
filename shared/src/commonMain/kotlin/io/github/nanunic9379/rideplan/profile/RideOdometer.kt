package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.OutingTrack
import kotlinx.serialization.Serializable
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

    /** Km between two live counts (#1006): each one writes the profile. */
    const val LIVE_STEP_KM = 2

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

/** Whole [km] of the ride that began at [ride] (wall clock) already added to [bikeId]. */
@Serializable
data class OdometerLive(val ride: Long, val bikeId: String, val km: Int)

/**
 * The ride that began at [ride] is [distanceKm] long so far: its new whole km go to the odometer now, not when the
 * ride is over (#1006), so the fuel estimate and its notice come in time. One ride is one bike, the default one when
 * it was first counted. The km of an earlier ride that never got its own count (the app was killed) stay: they were ridden.
 */
fun ProfileData.countOdometerLive(ride: Long, distanceKm: Double): ProfileData {
    val before = odometerLive?.takeIf { it.ride == ride }
    val bike = (if (before != null) bikes.firstOrNull { it.id == before.bikeId } else defaultBike)?.takeIf { it.odometerFromRides } ?: return this
    val km = if (distanceKm.isFinite()) distanceKm.toInt() else 0
    val more = km - (before?.km ?: 0)
    if (more <= 0) return this
    return copy(
        bikes = bikes.map { if (it.id == bike.id) it.copy(odometerKm = it.odometerKm + more) else it },
        odometerLive = OdometerLive(ride, bike.id, km),
    )
}

/**
 * The ride that began at [ride] is over and [save] counts it as a whole: its live km make room for that count, in
 * the same step, so nothing is counted twice. When [save] counts nothing the live km stay.
 */
fun ProfileData.settleOdometerLive(ride: Long?, save: (ProfileData) -> ProfileData): ProfileData {
    val live = odometerLive?.takeIf { it.ride == ride } ?: return save(this)
    val without = copy(
        bikes = bikes.map { if (it.id == live.bikeId) it.copy(odometerKm = (it.odometerKm - live.km).coerceAtLeast(0)) else it },
        odometerLive = null,
    )
    val saved = save(without)
    return if (saved.odometerCounted != odometerCounted) saved else save(copy(odometerLive = null))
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
