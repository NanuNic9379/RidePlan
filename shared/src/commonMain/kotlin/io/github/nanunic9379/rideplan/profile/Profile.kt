package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.TrackCodec
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.ride.DayCap
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.ride.OldRoute
import io.github.nanunic9379.rideplan.ride.RideUpdate
import io.github.nanunic9379.rideplan.ride.RideVersion
import io.github.nanunic9379.rideplan.ride.RiderRef
import io.github.nanunic9379.rideplan.ride.ShareIdentity
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.Variant
import io.github.nanunic9379.rideplan.route.ownOptions
import kotlinx.serialization.Serializable
import kotlin.random.Random

const val MAX_OUTING_NOTE = 120

/**
 * Who uses the app on this phone (#41). No account: everything stays here.
 * [id]: random, created on first launch; it will be used to recognize each other when rides
 * are exchanged between people (#7) or if a central archive arrives.
 * [bike]: the name of the default bike. Before the garage (#21) it was the only bike; it is kept
 * in step with the garage so older versions reading a newer backup still find it.
 * [color]: the colour behind your initial, an index into the app palette.
 * [picture]: an optional profile picture for group rides, a small re-encoded thumbnail
 * ([io.github.nanunic9379.rideplan.live.RiderPicture.encode]); [showPicture]: the rider's switch,
 * off by default, that lets it go to the ride group (encrypted, like the positions).
 */
@Serializable
data class Profile(
    val id: String,
    val name: String = "",
    val bike: String = "",
    /** The welcome is shown only once, even if you skip it. */
    val welcomed: Boolean = false,
    val createdAt: Long,
    val color: Int = 0,
    val picture: String? = null,
    val showPicture: Boolean = false,
) {
    /** The picture to send to the ride group: only with the switch on. */
    val groupPicture: io.github.nanunic9379.rideplan.live.RiderPicture?
        get() = if (showPicture) io.github.nanunic9379.rideplan.live.RiderPicture.decode(picture) else null
}

/** A saved stop: [kind] is the name of [Stop.Kind], so the file stays readable. [overnight]: see [Stop.overnight]. */
@Serializable
data class SavedStop(
    val name: String?,
    val lat: Double,
    val lon: Double,
    val kind: String = Stop.Kind.STOP.name,
    val overnight: Boolean = false,
    /** The plan of the stop (#10): [StopPlan.Purpose.code], minutes after midnight, pause, note. */
    val purpose: String? = null,
    val time: Int? = null,
    val pause: Int = 0,
    val note: String = "",
) {
    val plan: StopPlan? get() = StopPlan(StopPlan.Purpose.of(purpose), time, pause, note).normalized()

    fun toStop(): Stop =
        Stop(name, LatLon(lat, lon), Stop.Kind.entries.firstOrNull { it.name == kind } ?: Stop.Kind.STOP, overnight, plan)

    companion object {
        fun of(stop: Stop): SavedStop {
            val p = stop.plan?.normalized()
            return SavedStop(
                stop.name, stop.point.lat, stop.point.lon, stop.kind.name, stop.overnight,
                purpose = p?.purpose?.code, time = p?.time, pause = p?.pauseMinutes ?: 0, note = p?.note.orEmpty(),
            )
        }
    }
}

/**
 * An outing the background recording made a ride of its own and that was then recognised as
 * another time done of a ride you have (#577): its [name] and where it started and ended
 * (lat, lon, lat, lon), enough to make that ride again if the rider unlinks it.
 */
@Serializable
data class AutoOuting(val name: String? = null, val ends: List<Double> = emptyList())

/** A ride that arrived from someone else (#21): it waits in "Received" until you keep or discard it. */
@Serializable
data class Received(val at: Long, val via: String = "link")

/**
 * A ride in the "Your rides" list.
 * [track]: the track of a GPX, alternating lat and lon. Empty if RidePlan calculates
 * the route: it is recalculated from the stops when reopened.
 * [ridden]: when you rode it (milliseconds), once per outing.
 * [riddenWith]: the bike used for an outing (by its time in [ridden]), by name: the name it had
 * then, shown only when [riddenBikeIds] does not lead to a bike of the garage (see [bikeName]).
 * [riddenBikeIds]: the garage bike of an outing by its [Bike.id] (#296 D2), so a renamed bike
 * keeps its outings. Missing for outings saved before it existed.
 * [riddenNotes]: a short private note for each outing.
 * [riddenSurface]: the road surface the rider chose for an outing (#296 D1), a [RoadSurface]
 * name; missing means "not specified" and is never guessed. Phone and backup only.
 * [notes]: private notes; they never end up in a GPX file or a link.
 * [openedAt]: last time you opened it, for the "last opened" order.
 * [received]: not null while it is a received ride not kept yet.
 */
@Serializable
data class SavedRide(
    val id: String,
    val name: String?,
    val savedAt: Long,
    val km: Double,
    val seconds: Long? = null,
    val source: String,
    val stops: List<SavedStop>,
    val track: List<Double> = emptyList(),
    val ridden: List<Long> = emptyList(),
    val favourite: Boolean = false,
    val notes: String = "",
    val openedAt: Long? = null,
    val received: Received? = null,
    val riddenWith: Map<Long, String> = emptyMap(),
    val riddenNotes: Map<Long, String> = emptyMap(),
    /** Daily cap of a multi-day trip (#12), see [SavedDayCap]. */
    val dayCap: SavedDayCap? = null,
    /** Days of the multi-day trip reached so far, from the first (#821); 0 = none. Changing the route starts over. */
    val daysDone: Int = 0,
    /**
     * When enough of the ride was last ridden to call it begun (#988), see [begunRecently]: by day of the
     * trip, 0 = the whole ride. Empty after its finish. Phone and backup only.
     */
    val begun: Map<Int, Long> = emptyMap(),
    /** Version of the ride (#11); null for rides saved before versions existed. */
    val version: RideVersion? = null,
    /** A newer version replaced this ride (#11): shown until you dismiss it. */
    val update: RideUpdate? = null,
    /**
     * Route options the ride was routed with (#64), in the link format ([RideLink.optionsCode]):
     * reopening, sharing and publishing use them instead of the current global preferences.
     * Null for rides saved before #64 or never routed with options.
     */
    val options: String? = null,
    /**
     * The road RidePlan calculated, simplified and encoded ([TrackCodec.encodeLatLon]), only to
     * draw the ride where it is not routed again (list, detail, outings). The ride itself is still
     * rebuilt from the stops; null for rides saved before it existed or never routed.
     */
    val routeShape: String? = null,
    val riddenBikeIds: Map<Long, String> = emptyMap(),
    val riddenSurface: Map<Long, String> = emptyMap(),
    /**
     * The garage bike the ride is for (#102), by [Bike.id]; null = the default bike. Phone and
     * backup only: never in a link, QR or GPX file.
     */
    val bikeId: String? = null,
    /**
     * Riding seconds from each stop to the next (#83), from the engine's per-leg times, for the
     * ride sheet's arrival times. Null for rides saved before it, GPX tracks or a route whose
     * legs did not match the stops: the sheet then splits [seconds] by distance.
     */
    val legSeconds: List<Double>? = null,
    /** Kilometres on toll roads (#85); null when unknown (older rides, GPX tracks). */
    val tollKm: Double? = null,
    /** Unpaved kilometres (#85); null when unknown (older rides, GPX tracks). */
    val unpavedKm: Double? = null,
    /**
     * The day the rider plans to ride it (#167, #79), as days since 1970-01-01 on the phone's
     * calendar; null = not chosen. Only the day: it travels in links, QR and GPX files too.
     */
    val date: Int? = null,
    /** The last weather forecast fetched for the ride (#167), kept for reading it without signal. */
    val forecast: io.github.nanunic9379.rideplan.ride.RideForecast? = null,
    /** Roads the route keeps away from (#13, #79), e.g. a pass closed in winter. */
    val avoid: List<SavedAvoid> = emptyList(),
    /**
     * Outings added to this ride because the recording followed its road (#577), by [ridden] time:
     * what the outing was before, so the rider can take it back out. Phone and backup only.
     */
    val riddenAuto: Map<Long, AutoOuting> = emptyMap(),
    /**
     * Where a ride recorded in the background started and ended (#612): the town, from the offline
     * place index, found once when the ride was saved. Phone and backup only; never a street.
     */
    val startPlace: String? = null,
    val endPlace: String? = null,
    /** Short or long options of a stretch of the ride (#88); empty for rides saved before them. */
    val variants: List<SavedVariant> = emptyList(),
    /**
     * The sender's route of a ride received without a road yet (#105, #850): until the ride is routed
     * [km] is the sender's, and the check value waits to be compared. Cleared when the ride is saved again.
     */
    val sentRoute: SavedSentRoute? = null,
    /** Who made the ride and who sent it last (#847), see [Ride.creator]; null = not known or this rider. */
    val creator: RiderRef? = null,
    val receivedFrom: RiderRef? = null,
    /** Made on this phone, even after a newer version came back from somebody else (#847). */
    val madeHere: Boolean = false,
    /** When the ride first came to this phone (#845); [savedAt] moves on every edit. Null for rides saved before: then [savedAt]. */
    val createdAt: Long? = null,
) {
    /** Made on this phone, see [Ride.isOwn]. */
    val isOwn: Boolean get() = madeHere || (source == Ride.Source.PLANNED.name && creator == null && receivedFrom == null)

    /** "Bari → Matera", the one town when both ends are in it, or null when none is known (#612). */
    val placesLabel: String? get() = when {
        startPlace == null && endPlace == null -> null
        startPlace == null -> "→ $endPlace"
        endPlace == null || endPlace == startPlace -> startPlace
        else -> "$startPlace → $endPlace"
    }
    val lastOpened: Long get() = openedAt ?: savedAt

    /** The day the ride was first added, for the "Added" filter and sort. */
    val created: Long get() = createdAt ?: savedAt

    /**
     * A copy to edit later (#632): same stops, road, options, bike, days and notes, under a new
     * [id] and [name]. Nothing of the rider's history comes along: outings (and so their recorded
     * tracks, which are keyed by ride id), favourite, version and update, the weather forecast and
     * the received mark. Sharing and publishing state is keyed by ride id too, so it starts empty.
     */
    fun duplicate(id: String, name: String, now: Long): SavedRide = copy(
        id = id,
        name = name,
        savedAt = now,
        createdAt = now,
        openedAt = null,
        ridden = emptyList(),
        riddenWith = emptyMap(),
        riddenNotes = emptyMap(),
        riddenBikeIds = emptyMap(),
        riddenSurface = emptyMap(),
        riddenAuto = emptyMap(),
        favourite = false,
        received = null,
        version = null,
        update = null,
        forecast = null,
        daysDone = 0,
        begun = emptyMap(),
    )
    /**
     * The ride was begun and not finished in the last days (#988): navigation joins it where the rider is.
     * [day]: only that day of the trip is navigated; null = the whole ride.
     */
    fun begunRecently(day: Int?, now: Long): Boolean =
        begun.any { (d, at) -> (day == null || d == 0 || d == day) && now - at in 0..BEGUN_FOR_MS }

    val lastRidden: Long? get() = ridden.maxWithOrNull(PhoneDayOrder)

    /**
     * The bike of the outing on [day] (#296 D2): the current name of the garage bike it was
     * ridden with, so a rename shows everywhere; the name saved with the outing for older
     * outings or a bike no longer in the garage.
     */
    fun bikeName(day: Long, bikes: List<Bike>): String? =
        riddenBikeIds[day]?.let { id -> bikes.firstOrNull { it.id == id }?.name?.takeIf(String::isNotBlank) }
            ?: riddenWith[day]?.takeIf(String::isNotBlank)

    /** The road surface of the outing on [day] (#296 D1); null when the rider did not say. */
    fun surface(day: Long): RoadSurface? = RoadSurface.of(riddenSurface[day])

    /**
     * Every point of the ride, for drawing its shape: the track, else the calculated road, and
     * only without both the stops joined by straight lines.
     */
    /** True when [shape] is a real road or track and not the stops joined by straight lines. */
    val hasRoadShape: Boolean get() = track.size >= 4 || routeShape != null

    val shape: List<LatLon>
        get() = when {
            track.size >= 4 -> track.chunked(2).filter { it.size == 2 }.map { LatLon(it[0], it[1]) }
            routeShape != null -> TrackCodec.decodeLatLon(routeShape).takeIf { it.size >= 2 } ?: stops.map { LatLon(it.lat, it.lon) }
            else -> stops.map { LatLon(it.lat, it.lon) }
        }

    fun toRide(): Ride = Ride(
        name = name,
        track = track.chunked(2).filter { it.size == 2 }.map { LatLon(it[0], it[1]) },
        stops = stops.map { it.toStop() },
        source = Ride.Source.entries.firstOrNull { it.name == source } ?: Ride.Source.GPX,
        dayCap = dayCap?.toDayCap(),
        version = version,
        sharedOptions = options?.let(RideLink::parseOptions),
        bikeId = bikeId,
        date = date,
        avoid = avoid.mapNotNull(SavedAvoid::toAvoidedRoad),
        variants = Variant.sanitize(variants.map(SavedVariant::toVariant), stops.size),
        sent = sentRoute?.let { s ->
            Ride.Sent(RideLink.SenderRoute(s.km, s.dataId, s.noMotorways), stops.map { it.toStop() }.map { it.point to it.kind }, options?.let(RideLink::parseOptions))
        }, creator = creator, receivedFrom = receivedFrom, madeHere = isOwn,
    )

    companion object {
        /** A ride left halfway longer ago than this starts from its beginning again (#988). */
        const val BEGUN_FOR_MS = 3 * 86_400_000L

        fun from(ride: Ride, id: String, now: Long, ridden: List<Long> = emptyList()): SavedRide = SavedRide(
            id = id,
            name = ride.name,
            savedAt = now,
            createdAt = now,
            km = ride.lengthKm,
            seconds = ride.route?.seconds?.toLong(),
            source = ride.source.name,
            stops = ride.stops.map(SavedStop::of),
            // The route calculated by RidePlan is rebuilt from the stops: only a simplified shape
            // is kept, to draw it.
            track = if (ride.route != null) emptyList() else ride.track.flatMap { listOf(it.lat, it.lon) },
            routeShape = ride.track.takeIf { ride.route != null && it.size >= 2 }
                ?.let { TrackCodec.encodeLatLon(RideLink.simplify(it, MAX_SHAPE_POINTS, 5.0)) },
            ridden = ridden,
            dayCap = ride.dayCap?.let(SavedDayCap::from),
            version = ride.version,
            options = ride.ownOptions?.let(RideLink::optionsCode),
            bikeId = ride.bikeId,
            legSeconds = ride.route?.legSeconds?.takeIf { it.size == ride.stops.size - 1 }?.map { kotlin.math.round(it) },
            tollKm = ride.route?.tollKm,
            unpavedKm = ride.route?.unpavedKm,
            date = ride.date,
            avoid = ride.avoid.map(SavedAvoid::of),
            variants = Variant.sanitize(ride.variants, ride.stops.size).map(SavedVariant::of),
            creator = ride.creator,
            receivedFrom = ride.receivedFrom,
            madeHere = ride.isOwn,
        )
    }

    /**
     * Same road and same plans: what decides whether the ride got a new version (#11).
     * The stops carry their plans and overnights (#12); the daily cap decides where the days end.
     */
    internal fun sameRouteAs(other: SavedRide): Boolean =
        stops == other.stops && track == other.track && dayCap == other.dayCap

    /**
     * Same road, same plans, same day and same roads avoided (#79): a change of any of them is a
     * new version of the ride for the group (#11).
     */
    internal fun samePlanAs(other: SavedRide): Boolean =
        sameRouteAs(other) && date == other.date && avoid == other.avoid && variants == other.variants

    /**
     * The calculated shape of [old] when this one has none yet (reopened, not routed again), and
     * with it the route's leg times and road mix (#83, #85): they belong to that same road.
     */
    internal fun keepingShapeOf(old: SavedRide): SavedRide =
        if (routeShape == null && track.isEmpty() && sameRouteAs(old)) {
            copy(routeShape = old.routeShape, legSeconds = old.legSeconds, tollKm = old.tollKm, unpavedKm = old.unpavedKm)
        } else {
            this
        }
}

/** A saved variant (#88): the same fields as [Variant], its stops as [SavedStop]. */
@Serializable
data class SavedVariant(
    val id: String,
    val label: String = "",
    val fromStop: Int,
    val toStop: Int,
    val stops: List<SavedStop> = emptyList(),
) {
    fun toVariant() = Variant(id, label, fromStop, toStop, stops.map { it.toStop() })

    companion object {
        fun of(v: Variant) = SavedVariant(v.id, v.label, v.fromStop, v.toStop, v.stops.map(SavedStop::of))
    }
}

/**
 * A road to avoid (#13, #79): [area] is the closed ring sent to the engine, alternating lat and
 * lon like [SavedRide.track].
 */
@Serializable
data class SavedAvoid(val id: String, val name: String? = null, val area: List<Double> = emptyList()) {
    fun toAvoidedRoad(): io.github.nanunic9379.rideplan.route.AvoidedRoad? {
        val ring = area.chunked(2).filter { it.size == 2 }
            .mapNotNull { runCatching { LatLon(it[0], it[1]) }.getOrNull() }
        return if (id.isBlank() || ring.size < 3) null else io.github.nanunic9379.rideplan.route.AvoidedRoad(id, name, ring)
    }

    companion object {
        fun of(road: io.github.nanunic9379.rideplan.route.AvoidedRoad) =
            SavedAvoid(road.id, road.name, road.area.flatMap { listOf(it.lat, it.lon) })
    }
}

/** Points kept of a calculated road: enough for a full-screen map, a few KB per ride. */
private const val MAX_SHAPE_POINTS = 800

/**
 * Everything the app remembers about you. [version]: the format; [ProfileData.migrated] brings an
 * older file up to [CURRENT_VERSION]. New fields always have a default, so files written by older
 * versions (and their backups) still open.
 */
@Serializable
data class ProfileData(
    val version: Int = 1,
    val profile: Profile,
    val rides: List<SavedRide> = emptyList(),
    /** Places cut out of every shared ride (#6). */
    val privateZones: List<PrivateZone> = emptyList(),
    /** Home, work and other places to go to from here (#170). Phone and backup only. */
    val places: List<SavedPlace> = emptyList(),
    /** Photographer places saved on this device (#254). */
    val photoSpots: List<PhotoSpot> = emptyList(),
    /** The garage (#21). */
    val bikes: List<Bike> = emptyList(),
    val defaultBikeId: String? = null,
    val settings: AppSettings = AppSettings(),
    /** The roads really ridden (#299), one per outing that navigation recorded. Phone and backup only. */
    val tracks: List<OutingTrack> = emptyList(),
    /** Circuits of track mode (#476), with their start/finish lines. Phone and backup only. */
    val circuits: List<io.github.nanunic9379.rideplan.log.Circuit> = emptyList(),
    /** Rides already added to a bike's odometer (#573), see [RideOdometer]: never counted twice, kept after the outing is deleted. */
    val odometerCounted: List<String> = emptyList(),
    /** The km of detected rides not saved yet, already on an odometer (#1006); see [countOdometerLive]. */
    val odometerLives: List<OdometerLive> = emptyList(),
    /**
     * Road-condition reports (#732), only inside a backup file: on the phone they live in their own
     * file ([io.github.nanunic9379.rideplan.route.RoadConditionStore]) and this stays empty.
     */
    val roadConditions: List<io.github.nanunic9379.rideplan.route.RoadCondition> = emptyList(),
    /** Prices the rider typed per station (#933), one per station. Phone and backup only. */
    val riderStationPrices: List<io.github.nanunic9379.rideplan.route.RiderStationPrice> = emptyList(),
) {
    val stats: Stats get() = Stats(
        saved = rides.size,
        ridden = rides.sumOf { it.ridden.size },
        kmRidden = rides.sumOf { r -> r.ridden.sumOf { d -> track(r.id, d)?.summary?.km ?: r.km } },
        longestKm = rides.filter { it.ridden.isNotEmpty() }.maxOfOrNull { it.km },
        lastRidden = rides.flatMap { it.ridden }.maxWithOrNull(PhoneDayOrder),
    )

    /** The bike that sets the rules of new rides; the first one if none is marked. */
    val defaultBike: Bike? get() = bikes.firstOrNull { it.id == defaultBikeId } ?: bikes.firstOrNull()

    /**
     * The bike a ride is for (#102): the one chosen for it while it is in the garage, else the
     * default bike. Its rules route the ride, its range checks fuel, its outings are marked with it.
     */
    /** The rider as the rides they send show them (#847): the profile nickname, the Nostr key if there is one, and the switch. */
    fun shareIdentity(pubkey: String?, storedKey: String? = null): ShareIdentity =
        ShareIdentity(RiderRef.of(profile.name, pubkey), settings.shareNickname, storedKey)

    fun bikeFor(ride: Ride?): Bike? = bikeById(ride?.bikeId) ?: defaultBike

    /** [bikeFor] for a ride of the list. */
    fun bikeFor(ride: SavedRide?): Bike? = bikeById(ride?.bikeId) ?: defaultBike

    private fun bikeById(id: String?): Bike? = id?.let { wanted -> bikes.firstOrNull { it.id == wanted } }

    /**
     * The saved ride (new or updated), at the top of the list. What only lives in the list
     * (favourite, notes, history, received) is kept.
     */
    fun save(ride: Ride, id: String?, now: Long): Pair<ProfileData, String> {
        val old = rides.firstOrNull { it.id == id }
        // The same ride is already here (a link or GPX of a ride you have, #11): update it, no copy.
        if (old == null) sameRide(ride)?.let { return adopt(it, ride, now, "") }
        val newId = old?.id ?: newId()
        val fresh = SavedRide.from(ride, newId, now, old?.ridden.orEmpty())
        // An older version shown on the map must not overwrite the newer one you already have.
        if (old != null && isStale(old, fresh, ride.version)) return this to old.id
        val saved = if (old == null) fresh.copy(version = ride.version ?: RideVersion.first(now)) else fresh.copy(
            favourite = old.favourite,
            notes = old.notes,
            openedAt = old.openedAt,
            createdAt = old.created,
            received = old.received,
            riddenWith = old.riddenWith,
            riddenNotes = old.riddenNotes,
            riddenBikeIds = old.riddenBikeIds,
            riddenSurface = old.riddenSurface,
            daysDone = if (fresh.sameRouteAs(old)) old.daysDone else 0,
            begun = old.begun,
            version = nextVersion(old, fresh, ride.version, now),
            // The road of a received update is only known once it is routed here: then the km are too.
            update = old.update?.let { u -> if (u.newKm == null && fresh.hasRoadShape && fresh.km > 0) u.copy(newKm = fresh.km) else u },
            // The forecast knows which day and times it was asked for: a stale one is never shown.
            forecast = old.forecast,
            // The ride keeps who made it and who sent it, even when what is saved came from a plain copy.
            creator = fresh.creator ?: old.creator,
            receivedFrom = fresh.receivedFrom ?: old.receivedFrom,
            madeHere = old.madeHere || fresh.madeHere,
        ).keepingShapeOf(old)
        return copy(rides = listOf(saved) + rides.filter { it.id != newId }) to newId
    }

    /** A ride received by link (#48): saved at once, but in "Received" until you keep it. */
    fun receive(ride: Ride, now: Long, by: String = ""): Pair<ProfileData, String> {
        val existing = sameRide(ride)
        if (existing != null) return adopt(existing, ride, now, by)
        val (data, id) = save(ride, null, now)
        // No road yet: the list shows the sender's km, and the check value waits for the first routing.
        val sent = ride.sent?.takeIf { ride.route == null && ride.needsRoute }
        return data.change(id) {
            it.copy(
                received = Received(now),
                sentRoute = sent?.let { s -> SavedSentRoute(s.route.km, s.route.dataId, s.route.noMotorways) },
                km = sent?.route?.km ?: it.km,
            )
        } to id
    }

    /** The saved ride that is the same ride as [ride] (same [RideVersion.rideId]), if any. */
    fun sameRide(ride: Ride): SavedRide? = ride.version?.let { v -> rides.firstOrNull { v.sameRide(it.version) } }

    /**
     * [ride] is another version of [old] (#11). A newer one replaces the road and the plans and
     * leaves an [RideUpdate] note; what only lives here (notes, outings, favourite) stays.
     * The same or an older version changes nothing.
     */
    private fun adopt(old: SavedRide, ride: Ride, now: Long, by: String): Pair<ProfileData, String> {
        val incoming = ride.version ?: return this to old.id
        if (!incoming.isNewerThan(old.version)) return this to old.id
        val fresh = SavedRide.from(ride, old.id, now, old.ridden)
        val diff = RideUpdate.between(old.toRide(), ride, now, by)
        // A routed ride arrives as stops only: its new road is not known yet, so then the stops decide
        // (a time-only update keeps no old road) and the road is compared once routed.
        val oldShape = if (fresh.hasRoadShape) {
            OldRoute.keep(old.hasRoadShape, old.shape, fresh.shape)
        } else {
            OldRoute.keep(old.hasRoadShape && diff.routeChanged, old.shape, emptyList())
        }
        val saved = fresh.copy(
            name = ride.name ?: old.name,
            favourite = old.favourite,
            notes = old.notes,
            openedAt = old.openedAt,
            createdAt = old.created,
            received = old.received,
            riddenWith = old.riddenWith,
            riddenNotes = old.riddenNotes,
            riddenBikeIds = old.riddenBikeIds,
            riddenSurface = old.riddenSurface,
            version = incoming,
            daysDone = if (SavedRide.from(ride, old.id, now).sameRouteAs(old)) old.daysDone else 0,
            begun = old.begun,
            update = diff.copy(
                oldShape = oldShape,
                oldKm = old.km.takeIf { old.hasRoadShape && it > 0 },
                newKm = fresh.km.takeIf { fresh.hasRoadShape && it > 0 },
            ),
            // A newer version from a link carries no bike: the rider's choice stays.
            bikeId = ride.bikeId ?: old.bikeId,
            // A link from an older app carries no day: the one already here stays.
            date = ride.date ?: old.date,
            forecast = old.forecast,
            // Who made it never changes; who sent this version replaces the previous sender.
            // A ride made here stays made here, whoever sent the newer version.
            creator = if (old.madeHere || old.isOwn) old.creator else ride.creator ?: old.creator,
            receivedFrom = ride.receivedFrom,
            madeHere = old.isOwn,
        )
        return copy(rides = listOf(saved) + rides.filter { it.id != old.id }) to old.id
    }

    /**
     * The version after a save (#11). Unchanged road: same version. Changed in the same editing
     * session as the last version (made after the ride was last opened): same number, new date.
     * Otherwise the number grows and the old note no longer applies.
     */
    private fun nextVersion(old: SavedRide, fresh: SavedRide, incoming: RideVersion?, now: Long): RideVersion {
        val base = old.version ?: incoming ?: RideVersion.first(now)
        return when {
            fresh.samePlanAs(old) -> base
            base.updatedAt >= old.lastOpened -> base.copy(updatedAt = now)
            else -> RideVersion(base.rideId, base.number + 1, "", now)
        }
    }

    /**
     * [incoming] is an older version of [old] with another road, and [old] was not edited in
     * this session: the map shows an old link or file, and the newer version wins.
     */
    private fun isStale(old: SavedRide, fresh: SavedRide, incoming: RideVersion?): Boolean {
        val v = old.version ?: return false
        return v.isNewerThan(incoming) && !fresh.samePlanAs(old) && v.updatedAt < old.lastOpened
    }

    /** Plan of stop [index] (#10); null removes it. A changed plan counts as a change of the ride. */
    fun setStopPlan(id: String, index: Int, plan: StopPlan?, now: Long): ProfileData = change(id) { r ->
        val stop = r.stops.getOrNull(index) ?: return@change r
        val p = plan?.normalized()
        val updated = SavedStop.of(stop.toStop().copy(plan = p)).let {
            // A stop with a plan is a real stop: the route reaches it.
            if (p != null && stop.kind == Stop.Kind.VIA.name) it.copy(kind = Stop.Kind.STOP.name) else it
        }
        val fresh = r.copy(stops = r.stops.toMutableList().also { it[index] = updated })
        if (fresh.sameRouteAs(r)) r else fresh.copy(version = nextVersion(r, fresh, null, now))
    }

    /**
     * Moves the planned time of each stop of [indices] by [minutes] (negative = earlier, wrapping
     * around midnight), as one change of the ride (#231). Stops without a planned time stay as
     * they are. Moving back by the opposite amount restores the times exactly.
     */
    fun shiftStopTimes(id: String, indices: Collection<Int>, minutes: Int, now: Long): ProfileData = change(id) { r ->
        val stops = r.stops.toMutableList()
        for (i in indices) {
            val stop = stops.getOrNull(i) ?: continue
            val plan = stop.toStop().plan ?: continue
            val time = plan.time ?: continue
            stops[i] = SavedStop.of(stop.toStop().copy(plan = plan.copy(time = io.github.nanunic9379.rideplan.ride.LeaveEarlier.shifted(time, minutes))))
        }
        val fresh = r.copy(stops = stops)
        if (fresh.sameRouteAs(r)) r else fresh.copy(version = nextVersion(r, fresh, null, now))
    }

    /**
     * Takes the shorter variant [variantId] of ride [id] (#768): its stops replace the stretch it
     * skips. The road is rebuilt from the stops, so the calculated shape goes; the kilometres,
     * riding time and leg times are the estimates the offer showed ([ShorterVariant.result], timed
     * at the same [Basis], so the sheet reads the same arrival). A ride with a recorded or imported
     * track is left alone: its road cannot be rebuilt from the stops. A new version for the group (#11).
     */
    fun takeShorterVariant(id: String, variantId: String, now: Long): ProfileData = change(id) { r ->
        if (r.track.isNotEmpty()) return@change r
        val v = r.variants.firstOrNull { it.id == variantId }?.toVariant() ?: return@change r
        val basis = io.github.nanunic9379.rideplan.ride.ShorterVariant.Basis(r.km, r.seconds?.toDouble(), r.legSeconds)
        val taken = io.github.nanunic9379.rideplan.ride.ShorterVariant.result(r.toRide(), v, basis) ?: return@change r
        val fresh = r.copy(
            stops = taken.stops.map(SavedStop::of), variants = taken.variants.map(SavedVariant::of), km = taken.km,
            seconds = taken.seconds?.let { kotlin.math.round(it).toLong() }, legSeconds = taken.legSeconds?.map { kotlin.math.round(it) },
            routeShape = null, tollKm = null, unpavedKm = null, forecast = null,
        )
        fresh.copy(version = nextVersion(r, fresh, null, now))
    }

    /**
     * Undo of [takeShorterVariant]: the stops, variants and road of [before] go back onto the ride
     * as it is now, as an ordinary edit with its own new version, so a group does not take it for an
     * old one and what changed elsewhere in the ride (notes, outings, day) stays.
     */
    fun undoShorterVariant(before: SavedRide, now: Long): ProfileData = change(before.id) { r ->
        val fresh = r.copy(
            stops = before.stops, variants = before.variants, km = before.km, seconds = before.seconds, legSeconds = before.legSeconds,
            track = before.track, routeShape = before.routeShape, tollKm = before.tollKm, unpavedKm = before.unpavedKm, forecast = before.forecast,
        )
        if (fresh == r) r else fresh.copy(version = nextVersion(r, fresh, null, now))
    }

    /** The day the rider plans to ride [id] (#167); a new day is a new version for the group (#79). */
    fun setRideDate(id: String, day: Int?, now: Long): ProfileData = change(id) { r ->
        val fresh = r.copy(date = day)
        if (fresh.samePlanAs(r)) r else fresh.copy(version = nextVersion(r, fresh, null, now))
    }

    /** Keeps the forecast just fetched for [id] (#167), for reading it again offline. */
    fun setForecast(id: String, forecast: io.github.nanunic9379.rideplan.ride.RideForecast?): ProfileData =
        change(id) { it.copy(forecast = forecast) }

    /** The leader's note for the current version ("v3: landslide on the SP12", #11). */
    fun setVersionNote(id: String, note: String, now: Long): ProfileData = change(id) { r ->
        val v = r.version ?: RideVersion.first(now)
        r.copy(version = v.copy(note = note.replace('\n', ' ').trim().take(RideVersion.MAX_NOTE)))
    }

    /** The "updated from vN to vM" note was read. */
    fun dismissUpdate(id: String): ProfileData = change(id) { it.copy(update = null) }

    /** Takes the grey old road off the map (#159): "Hide old route" or closing the banner; the card stays. */
    fun hideOldRoute(id: String): ProfileData = change(id) { s -> s.copy(update = s.update?.copy(oldShape = null, mapDismissed = true)) }

    /** Keeps a received ride among your own. */
    fun keep(id: String): ProfileData = change(id) { it.copy(received = null) }

    /**
     * An outing on [day], with its bike, short note and road surface. Riding a received ride keeps it.
     * [bike] is the name, kept as a fallback; [bikeId] links the garage bike (#296 D2) and, when not
     * given, is found from the only garage bike with that name.
     */
    fun markRidden(
        id: String,
        day: Long,
        bike: String? = defaultBike?.name,
        note: String? = null,
        track: OutingTrack? = null,
        bikeId: String? = null,
        surface: RoadSurface? = null,
    ): ProfileData = change(id) {
        OutingInfo(bike, bikeIdFor(bike, bikeId), note, surface).applyTo(it.copy(ridden = it.ridden + day, received = null), day)
    }.attachTrack(id, day, track)

    /** The garage bike of an outing: [bikeId] when it is in the garage, else the only bike called [name]. */
    private fun bikeIdFor(name: String?, bikeId: String?): String? {
        bikeId?.let { id -> if (bikes.any { it.id == id }) return id }
        val n = name?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return bikes.filter { it.name.trim().equals(n, ignoreCase = true) }.singleOrNull()?.id
    }

    /** The road surface of an outing already marked (#296 D1); null makes it "not specified" again. */
    fun setOutingSurface(id: String, day: Long, surface: RoadSurface?): ProfileData = change(id) { r ->
        if (day !in r.ridden) r
        else r.copy(riddenSurface = if (surface == null) r.riddenSurface - day else r.riddenSurface + (day to surface.name))
    }

    /** The days done of a multi-day trip after arriving at the end of [day] of [days] (#821), see [io.github.nanunic9379.rideplan.ride.DayProgress]. */
    fun markDayDone(id: String, day: Int, days: Int): ProfileData = change(id) {
        it.copy(daysDone = io.github.nanunic9379.rideplan.ride.DayProgress.afterArrival(it.daysDone, day, days))
    }

    /** Enough of the ride, or of its [day], was ridden to call it begun (#988). */
    fun markBegun(id: String, day: Int?, now: Long): ProfileData = change(id) { it.copy(begun = it.begun + ((day ?: 0) to now)) }

    /** The finish was reached (#988): the next time the ride starts from its beginning. */
    fun clearBegun(id: String): ProfileData = change(id) { it.copy(begun = emptyMap()) }

    /** Removes the last marked outing, for those who tapped by mistake. */
    fun undoRidden(id: String): ProfileData {
        val last = rides.firstOrNull { it.id == id }?.ridden?.lastOrNull() ?: return this
        return undoRiddenOnly(id).let { d -> if (last in d.rides.first { it.id == id }.ridden) d else d.deleteTrack(id, last) }
    }

    private fun undoRiddenOnly(id: String): ProfileData = change(id) { r ->
        val last = r.ridden.lastOrNull() ?: return@change r
        val left = r.ridden.dropLast(1)
        if (last in left) r.copy(ridden = left)
        else r.copy(
            ridden = left,
            riddenWith = r.riddenWith - last,
            riddenNotes = r.riddenNotes - last,
            riddenBikeIds = r.riddenBikeIds - last,
            riddenSurface = r.riddenSurface - last,
            riddenAuto = r.riddenAuto - last,
        )
    }

    /** Restores an outing removed with "Remove last ride" when the rider taps Undo. */
    fun restoreRidden(
        id: String,
        day: Long,
        bike: String?,
        note: String?,
        track: OutingTrack? = null,
        bikeId: String? = null,
        surface: RoadSurface? = null,
    ): ProfileData = change(id) { r ->
        if (day in r.ridden) r else OutingInfo(bike, bikeId, note, surface).applyTo(r.copy(ridden = r.ridden + day), day)
    }.attachTrack(id, day, track)

    /**
     * Adds a copy of the ride [id] named [copyName] (#632) and returns it with the new id; null if
     * there is no such ride. See [SavedRide.duplicate] for what the copy keeps.
     */
    fun duplicate(id: String, copyName: String, now: Long, newId: String = newId()): Pair<ProfileData, String>? {
        val original = rides.firstOrNull { it.id == id } ?: return null
        return copy(rides = listOf(original.duplicate(newId, copyName, now)) + rides) to newId
    }

    /**
     * Adds a copy of every ride of [ids] in one step (#849), each named by [copyName] and made like
     * [duplicate]. The copies go on top in the order of the list, so the first one is the copy of the
     * first picked ride; their ids come back in that order. Null if none of [ids] exists. Undo is
     * [deleteRides] of the returned ids: copies have no recorded tracks.
     */
    fun duplicateRides(ids: Set<String>, copyName: (SavedRide) -> String, now: Long, newId: () -> String = { Companion.newId() }): Pair<ProfileData, List<String>>? {
        val originals = rides.filter { it.id in ids }
        if (originals.isEmpty()) return null
        val copies = originals.map { it.duplicate(newId(), copyName(it), now) }
        return copy(rides = copies + rides) to copies.map { it.id }
    }

    fun rename(id: String, name: String): ProfileData = change(id) { it.copy(name = name.trim().ifEmpty { null }) }

    fun setFavourite(id: String, favourite: Boolean): ProfileData = change(id) { it.copy(favourite = favourite) }

    fun setNotes(id: String, notes: String): ProfileData = change(id) { it.copy(notes = notes.take(MAX_NOTES)) }

    fun opened(id: String, now: Long): ProfileData = change(id) { it.copy(openedAt = now) }

    fun delete(id: String): ProfileData = copy(rides = rides.filter { it.id != id }, tracks = tracks.filter { it.rideId != id })

    /** Deletes every ride of [ids] with its recorded tracks, the same as [delete] does for one (#614). */
    fun deleteRides(ids: Set<String>): ProfileData = copy(rides = rides.filter { it.id !in ids }, tracks = tracks.filter { it.rideId !in ids })

    /** Restores a ride removed from the list while its Undo snackbar was visible. */
    fun restoreDeletedRide(ride: SavedRide, index: Int, rideTracks: List<OutingTrack> = emptyList()): ProfileData {
        if (rides.any { it.id == ride.id }) return this
        return copy(
            rides = rides.toMutableList().apply { add(index.coerceIn(0, size), ride) },
            tracks = tracks + rideTracks.filter { t -> tracks.none { it.rideId == t.rideId && it.day == t.day } },
        )
    }

    /** The recorded road of an outing (#299), if navigation recorded one. */
    fun track(rideId: String, day: Long): OutingTrack? = tracks.firstOrNull { it.rideId == rideId && it.day == day }

    /**
     * The days of this ride that have a recorded outing, newest first. A track whose day is no
     * longer marked as ridden is not an outing page, so it is left out.
     */
    fun recordedDays(rideId: String): List<Long> {
        val ridden = rides.firstOrNull { it.id == rideId }?.ridden?.toSet() ?: return emptyList()
        return tracks.asSequence().filter { it.rideId == rideId && it.day in ridden }.map { it.day }.distinct().sortedDescending().toList()
    }

    /** Forgets the recorded road and keeps the outing. */
    fun deleteTrack(rideId: String, day: Long): ProfileData =
        copy(tracks = tracks.filterNot { it.rideId == rideId && it.day == day })

    /** Puts the recorded road on an outing already marked; replaces an older one of the same outing. */
    fun attachTrack(rideId: String, day: Long, track: OutingTrack?): ProfileData {
        if (track == null || rides.none { it.id == rideId && day in it.ridden }) return this
        val bikeId = rides.firstOrNull { it.id == rideId }?.riddenBikeIds?.get(day)
        return deleteTrack(rideId, day).let { it.copy(tracks = it.tracks + track.copy(rideId = rideId, day = day)) }
            .countOdometer(track, bikeId)
    }

    fun addZone(zone: PrivateZone): ProfileData = copy(privateZones = privateZones + zone)

    fun savePhotoSpot(spot: PhotoSpot): ProfileData = copy(
        photoSpots = if (photoSpots.any { it.id == spot.id }) photoSpots.map { if (it.id == spot.id) spot else it }
        else photoSpots + spot,
    )

    fun deletePhotoSpot(id: String): ProfileData = copy(photoSpots = photoSpots.filterNot { it.id == id })

    /** Adds a place, or replaces the one with the same id; the list is capped. */
    fun savePlace(place: SavedPlace): ProfileData {
        if (places.any { it.id == place.id }) return copy(places = places.map { if (it.id == place.id) place else it })
        if (places.size >= SavedPlace.MAX_PLACES) return this
        return copy(places = places + place)
    }

    fun deletePlace(id: String): ProfileData = copy(places = places.filterNot { it.id == id })

    /** Moves a place one step earlier; the first [SavedPlace.QUICK] are in the Explore row. */
    fun movePlaceUp(id: String): ProfileData {
        val i = places.indexOfFirst { it.id == id }
        if (i <= 0) return this
        return copy(places = places.toMutableList().apply { add(i - 1, removeAt(i)) })
    }

    fun deleteZone(id: String): ProfileData = copy(privateZones = privateZones.filter { it.id != id })

    /** Adds or replaces a bike. The first bike, or one marked [default], becomes the default. */
    fun saveBike(bike: Bike, default: Boolean): ProfileData {
        val defaults = defaultMaintenanceRules(bike.finalDrive, bike.cooling)
        // The reminders the rider added (spark plugs, battery...) are kept next to the standard ones (#611).
        val added = bike.maintenance.filter { r -> defaults.none { it.task == r.task } && r.task.appliesTo(bike.finalDrive, bike.cooling) }
        val configured = bike.copy(maintenance = defaults.map { base -> bike.maintenance.firstOrNull { it.task == base.task } ?: base } + added)
        val list = if (bikes.any { it.id == bike.id }) bikes.map { if (it.id == bike.id) configured else it } else bikes + configured
        val defaultId = when {
            default || list.size == 1 -> configured.id
            defaultBikeId == configured.id -> list.firstOrNull { it.id != configured.id }?.id ?: configured.id
            else -> defaultBikeId?.takeIf { id -> list.any { it.id == id } } ?: list.first().id
        }
        return copy(bikes = list, defaultBikeId = defaultId).withBikeInProfile()
    }

    /** Deletes several bikes at once; the default one, when it goes, is followed by the first that stays. */
    fun deleteBikes(ids: Set<String>): ProfileData = ids.fold(this) { data, id -> data.deleteBike(id) }

    fun deleteBike(id: String): ProfileData {
        val list = bikes.filter { it.id != id }
        val defaultId = if (defaultBikeId == id || defaultBikeId == null) list.firstOrNull()?.id else defaultBikeId
        return copy(bikes = list, defaultBikeId = defaultId).withBikeInProfile()
    }

    private fun withBikeInProfile(): ProfileData = copy(profile = profile.copy(bike = defaultBike?.name.orEmpty()))

    /**
     * Restore from a backup (#43): it merges, it does not replace, so nothing you already
     * have on this phone is lost. The same ride (same id) is not duplicated: the version
     * saved last wins and the outings add up without duplicates.
     * The backup's name, colour and picture are used only if they are not set here; whether the picture is
     * shown to the group stays as it is on this phone.
     * Private zones (#6) add up too: a zone is never lost by restoring.
     * Bikes add up as well; a bike with the same id or name is not doubled but merged into the local
     * one (#905), and the rides of the backup are pointed at the local bike. A same-name bike that
     * cannot be merged (another engine or drive) is kept with a numbered name, so names stay unique.
     * Also returns how many new rides arrived.
     */
    fun merge(backup: ProfileData): Pair<ProfileData, Int> {
        val parsed = backup.migrated()
        // Bikes first: a backup bike that matches a local one is merged into it, and its id is remapped everywhere.
        val bikeMerge = mergeBikes(bikes, parsed.bikes)
        val other = parsed.remapBikeIds(bikeMerge.idMap)
        val merged = rides.associateBy { it.id }.toMutableMap()
        var added = 0
        for (r in other.rides) {
            val old = merged[r.id]
            if (old == null) added++
            val newest = if (old == null || r.savedAt > old.savedAt) r else old
            val older = if (newest === r) old else r
            merged[r.id] = newest.copy(
                createdAt = minOf(r.created, old?.created ?: r.created),
                ridden = (old?.ridden.orEmpty() + r.ridden).distinct().sorted(),
                riddenWith = r.riddenWith + old?.riddenWith.orEmpty(),
                riddenNotes = r.riddenNotes + old?.riddenNotes.orEmpty(),
                riddenBikeIds = r.riddenBikeIds + old?.riddenBikeIds.orEmpty(),
                riddenSurface = r.riddenSurface + old?.riddenSurface.orEmpty(),
                favourite = r.favourite || old?.favourite == true,
                notes = newest.notes.ifBlank { older?.notes.orEmpty() },
                // Kept on either side means kept.
                received = if (old != null && (old.received == null || r.received == null)) null else newest.received,
            )
        }
        val p = profile.copy(
            name = profile.name.ifBlank { other.profile.name },
            color = if (profile.color == 0) other.profile.color else profile.color,
            picture = profile.picture ?: other.profile.picture,
            welcomed = true,
            createdAt = minOf(profile.createdAt, other.profile.createdAt),
        )
        val all = bikeMerge.bikes
        val result = copy(
            profile = p,
            rides = merged.values.sortedByDescending { it.savedAt },
            privateZones = (privateZones + other.privateZones).distinctBy { it.id },
            places = (places + other.places).distinctBy { it.id }.take(SavedPlace.MAX_PLACES),
            photoSpots = (photoSpots + other.photoSpots).distinctBy { it.id },
            tracks = (tracks + other.tracks).distinctBy { it.rideId to it.day },
            circuits = (circuits + other.circuits).distinctBy { it.id },
            // One price per station: the newer one wins (ISO dates compare as text), the phone's on a tie.
            riderStationPrices = (riderStationPrices + other.riderStationPrices)
                .groupBy { it.stationId }.values.map { same -> same.maxBy { it.date } },
            bikes = all,
            defaultBikeId = defaultBikeId?.takeIf { id -> all.any { it.id == id } }
                ?: other.defaultBikeId?.takeIf { id -> all.any { it.id == id } },
        )
        return result.withBikeInProfile() to added
    }

    /** A copy where every bike id of a ride (the bike of the ride and of each outing) goes through [idMap]. */
    private fun remapBikeIds(idMap: Map<String, String>): ProfileData {
        if (idMap.isEmpty()) return this
        return copy(
            rides = rides.map { r ->
                r.copy(
                    bikeId = r.bikeId?.let { idMap[it] ?: it },
                    riddenBikeIds = r.riddenBikeIds.mapValues { (_, id) -> idMap[id] ?: id },
                )
            },
            defaultBikeId = defaultBikeId?.let { idMap[it] ?: it },
        )
    }

    /**
     * Brings a file written by an older version up to date. Version 1 had a single bike, a name
     * in the profile: it becomes the first bike of the garage.
     */
    fun migrated(): ProfileData {
        if (version >= CURRENT_VERSION) return this
        var d = this
        if (bikes.isEmpty() && profile.bike.isNotBlank()) {
            val bike = Bike(id = newId(), name = profile.bike.trim())
            d = d.copy(bikes = listOf(bike), defaultBikeId = bike.id)
        }
        return d.copy(version = CURRENT_VERSION)
    }

    /**
     * Delete everything (#21): a brand-new profile, as on the first launch. The welcome comes back.
     */
    fun wiped(now: Long): ProfileData = fresh(now)

    private fun change(id: String, block: (SavedRide) -> SavedRide): ProfileData =
        copy(rides = rides.map { if (it.id == id) block(it) else it })

    companion object {
        const val CURRENT_VERSION = 2
        const val MAX_NOTES = 2000

        fun fresh(now: Long) = ProfileData(version = CURRENT_VERSION, profile = Profile(id = newId(), createdAt = now))

        @OptIn(ExperimentalStdlibApi::class)
        fun newId(): String = Random.nextBytes(16).toHexString()
    }
}

/**
 * The garage after a restore (#905): [bikes], [idMap] (backup id to local id, only for bikes that were
 * merged into a local one).
 */
private class BikeMerge(val bikes: List<Bike>, val idMap: Map<String, String>)

/**
 * Adds the bikes of a backup to the local garage. A backup bike with the same id or the same name
 * (ignoring case) as a local one is merged into it, so its log, odometer and rules are not lost.
 * Id matches come before name matches. When the two cannot be merged cleanly (another engine or drive),
 * both bikes are kept and the backup one gets a numbered name ("Name (2)"), so bike names stay unique.
 */
private fun mergeBikes(local: List<Bike>, backup: List<Bike>): BikeMerge {
    val result = local.toMutableList()
    val idMap = mutableMapOf<String, String>()
    val added = mutableSetOf<String>()
    // Local bikes that already took a backup bike: a second backup bike with the same name is another bike.
    val matched = mutableSetOf<String>()
    fun key(b: Bike) = b.name.trim().lowercase()
    // Same id first, so a bike that is also in the backup under its own id is never taken by a name match.
    val claimed = backup.map { it.id }.toSet()
    val byName = mutableListOf<Bike>()
    for (b in backup) {
        val i = result.indexOfFirst { it.id == b.id }
        if (i < 0) { byName.add(b); continue }
        matched.add(b.id)
        result[i] = result[i].mergedWith(b)
    }
    for (b in byName) {
        if (result.any { it.id == b.id }) continue // seen twice in the backup: not doubled
        val i = result.indexOfFirst {
            it.id !in added && it.id !in matched && it.id !in claimed && key(it) == key(b) && it.canMergeWith(b)
        }
        if (i < 0) {
            // Kept as its own bike; a name already in the garage gets a number, so names stay unique.
            result.add(b.copy(name = uniqueBikeName(b.name, result)))
            added.add(b.id)
            continue
        }
        val target = result[i]
        matched.add(target.id)
        idMap[b.id] = target.id
        result[i] = target.mergedWith(b)
    }
    return BikeMerge(result, idMap)
}

/** [name], or "name (2)", "name (3)"… when a bike of [garage] already has it (ignoring case). */
private fun uniqueBikeName(name: String, garage: List<Bike>): String {
    val taken = garage.map { it.name.trim().lowercase() }.toSet()
    if (name.trim().lowercase() !in taken) return name
    var n = 2
    while ("${name.trim()} ($n)".lowercase() in taken) n++
    return "${name.trim()} ($n)"
}

/** Whether [other] is the same bike as this one: no conflict in engine class, moped, final drive or cooling. */
private fun Bike.canMergeWith(other: Bike): Boolean =
    engine == other.engine && moped == other.moped &&
        (finalDrive == other.finalDrive || finalDrive == FinalDrive.UNKNOWN || other.finalDrive == FinalDrive.UNKNOWN) &&
        (cooling == other.cooling || cooling == Cooling.UNKNOWN || other.cooling == Cooling.UNKNOWN)

/** This bike (the local one) plus what [other] (the backup's) adds: the higher odometer, the union of the log and rules. */
private fun Bike.mergedWith(other: Bike): Bike {
    val log = (maintenanceLog + other.maintenanceLog).distinctBy { it.id }
    val rules = (maintenance.map { it.task } + other.maintenance.map { it.task }).distinct().mapNotNull { task ->
        val mine = maintenance.firstOrNull { it.task == task }
        val theirs = other.maintenance.firstOrNull { it.task == task }
        if (mine == null) return@mapNotNull theirs
        // The jobs of the backup's service come with their interval: another one could put them off.
        val interval = if (task == MaintenanceTask.GENERAL_SERVICE && serviceJobs == null && other.serviceJobs != null) theirs ?: mine else mine
        // The local interval settings stay; the last-done values are the newest of both rules and the merged log.
        val newest = log.filter { it.covers(task) }.minWithOrNull(MaintenanceRecordOrder)
        // "From the day the bike was added" is not a time it was done: anything real wins over it (#1043).
        val (guesses, done) = listOfNotNull(mine, theirs).partition { it.isGuess }
        val real = done.map { it.lastKm to it.lastAt } + listOfNotNull(newest?.let { it.odometerKm to it.completedAt })
        val guessed = guesses.map { it.lastKm to it.lastAt }.minByOrNull { it.second ?: Long.MAX_VALUE }
        // A date without km only says when the interval was set: the km of the last time win over it.
        val withKm = if (task.dateOnly) real else real.filter { it.first != null }
        val known = when {
            withKm.isNotEmpty() -> withKm
            interval.everyKm == null && real.any { it.second != null } -> real
            else -> listOfNotNull(guessed).ifEmpty { real }
        }
        // The km said when the bike was added have the date of that day, not of the service: then the km tell the newest.
        val byKm = done.any { it.start?.told == true && it.lastKm != null && it.lastKm == it.start.km && it.lastAt == it.start.at }
        // maxByOrNull keeps the first of equal values, so a tie stays with the local rule.
        val best = if (byKm) known.maxByOrNull { it.first ?: -1 } else known.maxByOrNull { it.second ?: Long.MIN_VALUE }
        val start = listOfNotNull(mine.start, theirs?.start).let { all ->
            all.firstOrNull { best == it.km to it.at } ?: all.firstOrNull { it.told } ?: all.firstOrNull()
        }
        val rule = mine.copy(everyKm = interval.everyKm, everyMonths = interval.everyMonths, source = interval.source, start = start)
        if (best == null) rule else rule.copy(lastKm = best.first, lastAt = best.second)
    }
    val fuelFromBackup = (other.lastRefuelAt ?: Long.MIN_VALUE) > (lastRefuelAt ?: Long.MIN_VALUE)
    return copy(
        odometerKm = maxOf(odometerKm, other.odometerKm),
        maintenance = rules,
        maintenanceStopped = (maintenanceStopped + other.maintenanceStopped).distinct(),
        maintenanceNotified = (maintenanceNotified + other.maintenanceNotified).distinct(),
        maintenanceSnoozedUntilKm = (maintenanceSnoozedUntilKm.keys + other.maintenanceSnoozedUntilKm.keys)
            .associateWith { maxOf(maintenanceSnoozedUntilKm[it] ?: 0, other.maintenanceSnoozedUntilKm[it] ?: 0) },
        maintenanceLog = log,
        serviceJobs = serviceJobs ?: other.serviceJobs,
        officialChecks = (officialChecks + other.officialChecks).distinctBy { it.id },
        tankLitres = tankLitres ?: other.tankLitres,
        kmPerLitre = kmPerLitre ?: other.kmPerLitre,
        electricRangeKm = electricRangeKm ?: other.electricRangeKm,
        cylinders = cylinders ?: other.cylinders,
        finalDrive = if (finalDrive == FinalDrive.UNKNOWN) other.finalDrive else finalDrive,
        cooling = if (cooling == Cooling.UNKNOWN) other.cooling else cooling,
        tyres = tyres.ifBlank { other.tyres },
        make = make.ifBlank { other.make },
        model = if (make.isBlank()) other.model else model,
        year = if (make.isBlank()) other.year else year,
        plate = plate.ifBlank { other.plate },
        vin = vin.ifBlank { other.vin },
        registeredIn = registeredIn ?: other.registeredIn,
        lastRefuelKm = if (fuelFromBackup) other.lastRefuelKm else lastRefuelKm,
        lastRefuelAt = if (fuelFromBackup) other.lastRefuelAt else lastRefuelAt,
        litresAfterRefuel = if (fuelFromBackup) other.litresAfterRefuel else litresAfterRefuel,
        previousRefuel = if (fuelFromBackup) other.previousRefuel else previousRefuel,
        lastFillUp = if (fuelFromBackup) other.lastFillUp else lastFillUp,
        previousFillUp = if (fuelFromBackup) other.previousFillUp else previousFillUp,
        reserveNotifiedFor = if (fuelFromBackup) other.reserveNotifiedFor else reserveNotifiedFor,
    )
}

/** What is said about one outing when it is marked: bike (name and garage id), note and road surface. */
private data class OutingInfo(val bike: String?, val bikeId: String?, val note: String?, val surface: RoadSurface?) {
    fun applyTo(r: SavedRide, day: Long): SavedRide {
        val shortNote = note?.replace('\n', ' ')?.trim()?.take(MAX_OUTING_NOTE).orEmpty()
        return r.copy(
            riddenWith = if (bike.isNullOrBlank()) r.riddenWith - day else r.riddenWith + (day to bike),
            riddenBikeIds = if (bikeId.isNullOrBlank()) r.riddenBikeIds - day else r.riddenBikeIds + (day to bikeId),
            riddenNotes = if (shortNote.isEmpty()) r.riddenNotes - day else r.riddenNotes + (day to shortNote),
            riddenSurface = if (surface == null) r.riddenSurface - day else r.riddenSurface + (day to surface.name),
        )
    }
}

data class Stats(
    val saved: Int,
    val ridden: Int,
    val kmRidden: Double,
    val longestKm: Double?,
    val lastRidden: Long?,
)

/**
 * Daily cap of a multi-day trip (#12). [unit] is the name of [DayCap.Unit], so the file stays
 * readable; an unknown unit (from a newer version) is ignored.
 */
@Serializable
data class SavedSentRoute(val km: Double, val dataId: String? = null, val noMotorways: Boolean = false)

@Serializable
data class SavedDayCap(val unit: String, val value: Double) {
    fun toDayCap(): DayCap? = DayCap.Unit.entries.firstOrNull { it.name == unit }?.let { DayCap(it, value) }?.takeIf { it.valid }

    companion object {
        fun from(cap: DayCap) = SavedDayCap(cap.unit.name, cap.value)
    }
}
