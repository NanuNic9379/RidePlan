package io.github.nanunic9379.rideplan.track

import io.github.nanunic9379.rideplan.log.Circuit
import io.github.nanunic9379.rideplan.log.LapKind
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.RideReport
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop

/** Track mode (#476): the circuits of the profile and the sessions ridden on them. */

fun ProfileData.addCircuit(circuit: Circuit): ProfileData =
    copy(circuits = circuits.filterNot { it.id == circuit.id } + circuit)

/** Forgets the circuit; its sessions stay in the log as outings of its ride. */
fun ProfileData.deleteCircuit(id: String): ProfileData = copy(circuits = circuits.filterNot { it.id == id })

/**
 * Saves a track session as an outing of the circuit's ride, so that the sessions on one circuit
 * can be compared (#478). The ride is made on the first session (one lap of it as its road) and
 * made again if the rider deleted it. The line keeps the direction learned on the first pass.
 * Returns the profile and where the outing is (ride id and day), null when too little was recorded.
 */
fun ProfileData.saveCircuitSession(circuit: Circuit, outing: OutingTrack, now: Long): Pair<ProfileData, Pair<String, Long>?> {
    val session = outing.circuit ?: return this to null
    val points = outing.decoded()
    if (points.size < 2) return this to null
    val existing = circuit.rideId?.takeIf { id -> rides.any { it.id == id } }
    val (withRide, id) = if (existing != null) this to existing else {
        // One timed lap draws the circuit; without one, the whole recording.
        val lap = session.timed.firstOrNull { !it.uncertain } ?: session.laps.firstOrNull { it.kind == LapKind.TIMED }
        val road = lap?.let { l -> points.filter { it.t >= l.startS - 1 && it.t <= l.startS + l.seconds + 1 } }
            ?.takeIf { it.size >= 2 } ?: points
        val track = road.map { it.point }
        save(
            Ride(name = circuit.name, track = track, stops = listOf(Stop(null, track.first()), Stop(null, track.last())), source = Ride.Source.GPX),
            null,
            now,
        )
    }
    val stored = RideReport.stored(outing.copy(rideId = id, day = now), settings.keepRideSummary)
    val marked = withRide.markRidden(id, now, defaultBike?.name, track = stored, bikeId = defaultBikeId)
    val learned = if (circuit.line.bearingDeg == null && session.line.bearingDeg != null) session.line else null
    val updated = marked.copy(
        circuits = marked.circuits.map { c ->
            if (c.id != circuit.id) c else c.copy(rideId = id, line = learned ?: c.line)
        },
    )
    return updated to (id to now)
}
