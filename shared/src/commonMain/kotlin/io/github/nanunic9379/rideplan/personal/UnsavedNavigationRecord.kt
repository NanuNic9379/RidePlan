package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.countOdometer
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop

/**
 * What happens to the recording of a navigation that is not a saved ride (a "Go to" quick trip, an
 * unsaved route) when it ends (#978). The background detection rests while navigating, so without
 * this the ride would be kept by nobody.
 */
object UnsavedNavigationRecord {
    /** Shorter than a movement the background detection would confirm as a ride (#503). */
    const val MIN_KM: Double = RideMovement.START_DISTANCE_M / 1000.0

    /** The recording is long enough to be a ride: two points at least and more than [MIN_KM]. */
    fun longEnough(track: OutingTrack): Boolean = track.decoded().size >= 2 && track.summary.km >= MIN_KM
}

/**
 * Keeps the recording of a navigation that was not a saved ride, the way the background detection
 * keeps an outing (#505, #610): with [recordRides] on it is saved by [saveBackgroundOuting]
 * (recognised against saved rides, route kept only per [keepRoute]); with it off only the odometer
 * of the default bike counts, when [odometerOn] is on. Too short a recording changes nothing.
 */
fun ProfileData.keepUnsavedNavigation(
    track: OutingTrack,
    name: String,
    recordRides: Boolean,
    odometerOn: Boolean,
    keepRoute: Boolean,
    now: Long,
): ProfileData {
    if (!UnsavedNavigationRecord.longEnough(track)) return this
    if (!recordRides) return if (odometerOn) countOdometer(track, null) else this
    val points = track.decoded().map { it.point }
    val ride = Ride(
        name = name,
        track = BackgroundRideRecord.rideTrack(points, keepRoute),
        stops = listOf(Stop(null, points.first()), Stop(null, points.last())),
        source = Ride.Source.GPX,
        madeHere = true,
    )
    return saveBackgroundOuting(ride, track, keepRoute, now)
}

/** "yyyy-MM-dd HH:mm" on this phone's clock, as the background names the rides it records (#978). */
fun localRideStamp(epochMillis: Long): String {
    val local = epochMillis + localUtcOffsetMinutes(epochMillis) * 60_000L
    val (d, m, y) = io.github.nanunic9379.rideplan.profile.civilDate(local)
    val minutes = (local.floorDiv(60_000L)).mod(1440L).toInt()
    fun two(n: Int) = n.toString().padStart(2, '0')
    return "$y-${two(m)}-${two(d)} ${two(minutes / 60)}:${two(minutes % 60)}"
}
