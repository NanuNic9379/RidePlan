package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.OutingTrack
import kotlinx.serialization.Serializable
import kotlin.math.abs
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

    /** Rides counted live and not settled yet that are remembered. */
    const val MAX_LIVE = 5

    /** A recording and a live count that start this close are the same ride: two rides are at least a long stop apart. */
    const val SAME_START_MS = 3 * 60_000L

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
    // Refuelled on the way: a part of this ride is on the odometer already.
    if (odometerLives.any { it.ride == track.startedAt }) return settleOdometerLive(track.startedAt) { it.countOdometer(track, bikeId) }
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
 * it was first counted, or [bikeId] when it is in the garage.
 */
fun ProfileData.countOdometerLive(ride: Long, distanceKm: Double, bikeId: String? = null): ProfileData {
    val before = odometerLives.firstOrNull { it.ride == ride }
    val bike = (if (before != null) bikes.firstOrNull { it.id == before.bikeId } else bikes.firstOrNull { it.id == bikeId } ?: defaultBike)?.takeIf { it.odometerFromRides } ?: return this
    val km = if (distanceKm.isFinite()) distanceKm.toInt() else 0
    val more = km - (before?.km ?: 0)
    if (more <= 0) return this
    return copy(
        bikes = bikes.map { if (it.id == bike.id) it.copy(odometerKm = it.odometerKm + more) else it },
        // Rides cut short with no recording are never settled: only the last few are kept.
        odometerLives = (odometerLives.filter { it.ride != ride } + OdometerLive(ride, bike.id, km)).takeLast(RideOdometer.MAX_LIVE),
    )
}

/** The live count of the ride whose recording starts at [startedAt]: found after a restart, when only the recording is left. */
fun ProfileData.liveRideNear(startedAt: Long): Long? =
    odometerLives.map { it.ride }.filter { abs(it - startedAt) <= RideOdometer.SAME_START_MS }.minByOrNull { abs(it - startedAt) }

/**
 * The ride that began at [ride] is over and [save] counts it as a whole: of that count only the km not yet counted live
 * are added, to the bike the ride began with. The odometer never goes back: a recording cut short, with fewer km than
 * were counted, takes nothing away. When [save] counts nothing the live km stay as they are.
 */
fun ProfileData.settleOdometerLive(ride: Long?, save: (ProfileData) -> ProfileData): ProfileData {
    val live = odometerLives.firstOrNull { it.ride == ride } ?: return save(this)
    val before = copy(odometerLives = odometerLives - live)
    val saved = save(before)
    if (saved.odometerCounted == odometerCounted || saved.bikes.none { it.id == live.bikeId }) return saved
    val was = bikes.associate { it.id to it.odometerKm }
    val whole = saved.bikes.sumOf { it.odometerKm - (was[it.id] ?: it.odometerKm) }
    return saved.copy(
        bikes = saved.bikes.map {
            val km = was[it.id] ?: return@map it
            it.copy(odometerKm = if (it.id == live.bikeId) km + (whole - live.km).coerceAtLeast(0) else km)
        },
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
