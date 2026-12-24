package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.RouteMatch
import io.github.nanunic9379.rideplan.log.TrackCodec
import io.github.nanunic9379.rideplan.profile.AutoOuting
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.ride.RideVersion
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.SavedStop
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop

/**
 * Recorded outings that follow a road you already have (#577). The background detection saves
 * each outing as a ride of its own; when its road is the same as a saved ride (or an earlier
 * recorded outing), it is added to that ride as another time done instead, and remembered in
 * [SavedRide.riddenAuto] so the rider can take it back out from the outing page.
 */

/** The road of a saved ride: its track or calculated shape; never the stops joined by lines. */
internal fun SavedRide.road(): List<LatLon>? = when {
    track.size >= 4 -> track.chunked(2).filter { it.size == 2 }.mapNotNull { runCatching { LatLon(it[0], it[1]) }.getOrNull() }
    routeShape != null -> TrackCodec.decodeLatLon(routeShape).takeIf { it.size >= 2 }
    else -> null
}

/**
 * A ride the background detection made on its own (#505): one outing, saved at the very moment it
 * was marked, between its start and end. A circuit session also has that shape but has laps.
 */
internal fun ProfileData.isRecordedAlone(r: SavedRide): Boolean =
    r.ridden.size == 1 && r.savedAt == r.ridden[0] && r.source == Ride.Source.GPX.name && r.stops.size == 2 &&
        r.received == null && r.riddenAuto.isEmpty() && track(r.id, r.ridden[0])?.circuit == null

/**
 * The saved ride that [outing] follows, if any: the best score of at least [RouteMatch.MIN_SHARE];
 * rides you saved on purpose come before the ones recorded alone, and of those only the ones saved
 * before [aloneBefore] count (the earliest becomes the ride the later ones are added to). [exclude] is a ride id to skip.
 */
internal fun ProfileData.rideFollowing(outing: List<LatLon>, exclude: String? = null, aloneBefore: Long = Long.MAX_VALUE): SavedRide? {
    val road = RouteMatch.Road(outing)
    if (!road.usable) return null
    var best: SavedRide? = null
    var bestScore = 0.0
    for (r in rides) {
        if (r.id == exclude || r.received != null) continue
        val alone = isRecordedAlone(r)
        if (alone && r.savedAt >= aloneBefore) continue
        val other = r.road() ?: continue
        val score = RouteMatch.score(road, RouteMatch.Road(other))
        if (score < RouteMatch.MIN_SHARE) continue
        val ranked = score + if (alone) 0.0 else 1.0
        if (ranked > bestScore) { best = r; bestScore = ranked }
    }
    return best
}

private fun List<SavedStop>.ends(): List<Double> =
    if (size < 2) emptyList() else listOf(first().lat, first().lon, last().lat, last().lon)

/**
 * Saves an outing recorded in the background (#505): another time done of the ride it follows
 * when the setting allows it, else a ride of its own. [outing] has the whole road; what is
 * kept of it follows [keepRoute].
 */
fun ProfileData.saveBackgroundOuting(ride: Ride, outing: OutingTrack, keepRoute: Boolean, now: Long, startPlace: String? = null, endPlace: String? = null): ProfileData {
    val stored = BackgroundRideRecord.outing(outing, keepRoute)
    val target = if (settings.recogniseRides && outing.circuit == null) {
        rideFollowing(outing.decoded().map { it.point })
    } else null
    if (target == null) {
        val (saved, id) = save(ride, null, now)
        val marked = saved.markRidden(id, now, defaultBike?.name, track = stored.copy(rideId = id, day = now), bikeId = defaultBikeId)
        if (startPlace == null && endPlace == null) return marked
        return marked.copy(rides = marked.rides.map { if (it.id == id) it.copy(startPlace = startPlace, endPlace = endPlace) else it })
    }
    val linked = markRidden(target.id, now, defaultBike?.name, track = stored.copy(rideId = target.id, day = now), bikeId = defaultBikeId)
    val auto = AutoOuting(ride.name, ride.stops.map { SavedStop.of(it) }.ends())
    return linked.copy(rides = linked.rides.map { if (it.id == target.id) it.copy(riddenAuto = it.riddenAuto + (now to auto)) else it })
}

/**
 * The one-time pass over the outings recorded before (#577), and again when the rider turns the
 * recognition back on: every ride recorded alone that has a kept road is added to the ride it
 * follows. Only rides whose road was kept can be compared.
 */
fun ProfileData.recogniseOutings(): ProfileData {
    var data = this
    for (alone in rides.filter { isRecordedAlone(it) }.sortedBy { it.savedAt }) {
        val cur = data.rides.firstOrNull { it.id == alone.id } ?: continue
        if (!data.isRecordedAlone(cur)) continue
        val road = cur.road() ?: continue
        val target = data.rideFollowing(road, exclude = cur.id, aloneBefore = cur.savedAt) ?: continue
        data = data.mergeOuting(cur, target)
    }
    return data
}

/** Moves the only outing of [from] into [into] and drops [from]; the outing can be unlinked later. */
private fun ProfileData.mergeOuting(from: SavedRide, into: SavedRide): ProfileData {
    val day = from.ridden.single()
    if (day in into.ridden) return this
    val moved = into.copy(
        ridden = into.ridden + day,
        riddenWith = into.riddenWith + from.riddenWith,
        riddenNotes = into.riddenNotes + from.riddenNotes,
        riddenBikeIds = into.riddenBikeIds + from.riddenBikeIds,
        riddenSurface = into.riddenSurface + from.riddenSurface,
        riddenAuto = into.riddenAuto + (day to AutoOuting(from.name, from.stops.ends())),
    )
    return copy(
        rides = rides.filter { it.id != from.id }.map { if (it.id == into.id) moved else it },
        tracks = tracks.map { if (it.rideId == from.id) it.copy(rideId = into.id) else it },
    )
}

/**
 * Takes a recognised outing out of the ride it was added to and makes a ride of its own again,
 * with its start and end and, when the road was kept, its road. Returns the new ride's id.
 */
fun ProfileData.unlinkOuting(id: String, day: Long): Pair<ProfileData, String>? {
    val r = rides.firstOrNull { it.id == id } ?: return null
    val auto = r.riddenAuto[day] ?: return null
    val t = track(id, day)
    val points = t?.decoded()?.map { it.point }.orEmpty()
    val newId = ProfileData.newId()
    val stops = auto.ends.chunked(2).filter { it.size == 2 }.mapNotNull { runCatching { LatLon(it[0], it[1]) }.getOrNull() }
        .map { SavedStop.of(Stop(null, it)) }
    val own = SavedRide(
        id = newId,
        name = auto.name,
        savedAt = day,
        km = t?.summary?.km ?: 0.0,
        source = Ride.Source.GPX.name,
        stops = stops,
        track = if (points.size >= 2 && stops.size == 2) points.flatMap { listOf(it.lat, it.lon) } else emptyList(),
        ridden = listOf(day),
        riddenWith = r.riddenWith.filterKeys { it == day },
        riddenNotes = r.riddenNotes.filterKeys { it == day },
        riddenBikeIds = r.riddenBikeIds.filterKeys { it == day },
        riddenSurface = r.riddenSurface.filterKeys { it == day },
        version = RideVersion.first(day),
        madeHere = true,
    )
    val rest = r.copy(
        ridden = r.ridden.filterNot { it == day },
        riddenWith = r.riddenWith - day,
        riddenNotes = r.riddenNotes - day,
        riddenBikeIds = r.riddenBikeIds - day,
        riddenSurface = r.riddenSurface - day,
        riddenAuto = r.riddenAuto - day,
    )
    return copy(
        rides = listOf(own) + rides.map { if (it.id == id) rest else it },
        tracks = tracks.map { if (it.rideId == id && it.day == day) it.copy(rideId = newId) else it },
    ) to newId
}
