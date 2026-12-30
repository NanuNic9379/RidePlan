package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.RouteLine
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/** Thresholds of the friends on the map (#200). The defaults suit updates every 15-60 s. */
data class FriendsConfig(
    /** No news for this long: the marker fades and the list says so. */
    val staleAfterMs: Long = 2 * 60_000L,
    /** No news for this long: the friend is no longer shown. */
    val hideAfterMs: Long = 15 * 60_000L,
    /** "X stopped" once the friend has been standing still this long. */
    val stoppedWarnAfterMs: Long = 150_000L,
    /** A friend stopped this close to you is with you: no "stopped" warning. */
    val togetherM: Double = 250.0,
    /** A gap along the route larger than this splits the group: "fell behind". */
    val behindGapM: Double = 2_000.0,
    /** A "fell behind" can be said again only once the gap went under this share of [behindGapM]. */
    val rearmRatio: Double = 0.5,
    /** A gap must last this long before it is said: a red light must not split the group. */
    val holdMs: Long = 30_000L,
    /** The same warning is never said twice within this time. */
    val repeatAfterMs: Long = 10 * 60_000L,
    /** Farther than this from the route, a friend has no distance along it, only a straight one. */
    val maxOffRouteM: Double = 500.0,
    /** "X is moving again" (#621): the rider must have stood still this long before. */
    val stationaryBeforeMs: Long = 60_000L,
    /** ... and then show this many moving fixes in a row, so GPS jitter does not count. */
    val movingFixesNeeded: Int = 2,
    /** The same rider is announced as moving again at most once in this time. */
    val startedRepeatMs: Long = 5 * 60_000L,
)

/** A friend as the screen shows them. */
data class FriendView(
    val id: String,
    val nickname: String,
    val point: LatLon,
    val speedKmh: Int?,
    val stopped: Boolean,
    /** Time since the position arrived. */
    val ageMs: Long,
    /** No news for a while: shown faded, with its age. */
    val stale: Boolean,
    /** Straight distance from you; null when your position is unknown, or theirs is only an area. */
    val straightM: Double?,
    /** Distance along the route, positive when the friend is ahead of you; null when either is off the route, or theirs is only an area. */
    val gapM: Double?,
    /** Typical speed while riding, from the speeds they shared (#433); null until there is enough riding. */
    val cruiseKmh: Int? = null,
    /** The profile picture they share with the group; null = none, drawn with [initial]. */
    val picture: RiderPicture? = null,
    /** Shared as "only the area" (#617): [point] is the middle of a cell of about 5 km, not where they are. */
    val approximate: Boolean = false,
    /** Colours the marker by this instead of the nickname: a group of its own has one colour (#835). */
    val colorSeed: String? = null,
    /** They navigate to you (#967); only fresh news counts, see [stale]. */
    val ridingToMe: RidingToMe? = null,
) {
    /** One or two letters from the nickname, for a friend without a picture. */
    val initial: String get() = riderInitials(nickname)

    /** About how fast they ride now, the middle of the shared speed bucket; null when stopped, unknown or stale. */
    val nowKmh: Double?
        get() = speedKmh?.takeIf { !stopped && !stale && it >= CruisingSpeed.MIN_MOVING_KMH }?.let(CruisingSpeed::bucketMidKmh)
}

/** A warning to show (and maybe say) once. */
sealed interface FriendWarning {
    /** [id] stopped [forMs] ago and is not with you. */
    data class Stopped(val id: String, val nickname: String, val forMs: Long) : FriendWarning

    /** You are the last one and [gapM] metres behind the others along the route. */
    data class YouFellBehind(val gapM: Double) : FriendWarning

    /** You lead and [id] is [gapM] metres behind the group along the route. */
    data class FellBehind(val id: String, val nickname: String, val gapM: Double) : FriendWarning

    /** [id] was standing still and is moving again (#621). */
    data class Started(val id: String, val nickname: String) : FriendWarning
}

/** The friends after one update: [warnings] are new, to be shown once. */
data class FriendsSnapshot(val friends: List<FriendView>, val warnings: List<FriendWarning>)

/**
 * Friends on the map (#200), without any platform: feed it the positions received ([receive]) and,
 * every few seconds, where you are ([update]). It keeps the latest position of each friend, ages
 * and hides them, measures how far they are ahead or behind along the route and decides when to
 * warn, each warning once and never in bursts.
 */
class FriendsState(private val config: FriendsConfig = FriendsConfig()) {
    private val latest = LinkedHashMap<String, FriendPosition>()
    /** When the current stop of each friend began (first "stopped" received). */
    private val stoppedSince = HashMap<String, Long>()
    /** Last known metres along the route of each friend: the next search starts near it. */
    private val alongHint = HashMap<String, Double>()
    private val latches = HashMap<String, Latch>()
    /** "Moving again" detection per friend (#621), and the ones detected but not yet reported. */
    private val movement = HashMap<String, MovingAgain>()
    private val startedPending = LinkedHashSet<String>()
    /** Cruising speed of each friend (#433), from the speeds received. */
    private val cruise = HashMap<String, CruisingSpeed>()
    /** The pictures the friends share, by id: kept apart from the positions, they arrive rarely. */
    private var pictures: Map<String, RiderPicture> = emptyMap()

    /** The pictures of the group as they are now ([FriendsFeed.pictures]). */
    fun pictures(byId: Map<String, RiderPicture>) {
        pictures = byId
    }

    /**
     * Merges positions as they arrive, from the relays and over Bluetooth alike (#201): the most
     * recent one per friend wins ([FriendPosition.newerThan]); the same position again is ignored.
     */
    fun receive(positions: Collection<FriendPosition>) {
        for (p in positions) {
            val old = latest[p.id]
            // A notice (#893) said the same position again: only the notice changes, nothing else is counted twice.
            if (old != null && p.sameFixAs(old)) { if (p.ridingToMe != old.ridingToMe) latest[p.id] = p; continue }
            if (old != null && (old == p || !p.newerThan(old))) continue
            latest[p.id] = p
            cruise.getOrPut(p.id) { CruisingSpeed() }.add(p.speedKmh, p.stopped, p.receivedAtMs)
            if (movement.getOrPut(p.id) { MovingAgain(config) }.fix(p.receivedAtMs, p.speedKmh, p.stopped)) startedPending += p.id
            if (p.stopped) stoppedSince.getOrPut(p.id) { p.receivedAtMs } else stoppedSince.remove(p.id)
        }
    }

    /** Forgets everything: the sharing ended. */
    fun clear() {
        latest.clear()
        stoppedSince.clear()
        alongHint.clear()
        latches.clear()
        cruise.clear()
        movement.clear()
        startedPending.clear()
        pictures = emptyMap()
    }

    /**
     * The friends now. [me]: your position, null when unknown. [myAlongM]: your metres along
     * [route], null when you are off it. [nowMs]: the same wall clock as [FriendPosition.receivedAtMs].
     */
    fun update(me: LatLon?, myAlongM: Double?, route: RouteLine?, nowMs: Long): FriendsSnapshot {
        val gone = latest.values.filter { nowMs - it.receivedAtMs > config.hideAfterMs }.map { it.id }
        gone.forEach(::forget)
        val friends = latest.values.map { p ->
            val age = (nowMs - p.receivedAtMs).coerceAtLeast(0)
            // Only the area (#617): the point is the middle of a cell of about 5 km, so no distance is known, nor who is behind.
            val approximate = RoomSharePolicy.isApproximate(p.lat, p.lon, p.speedKmh)
            val along = if (approximate) null else route?.let { alongOf(p, it) }
            FriendView(
                id = p.id,
                nickname = p.nickname,
                point = p.point,
                speedKmh = p.speedKmh,
                stopped = p.stopped,
                ageMs = age,
                stale = age > config.staleAfterMs,
                straightM = me?.takeIf { !approximate }?.let { distanceKm(it, p.point) * 1000 },
                gapM = if (along != null && myAlongM != null) along - myAlongM else null,
                cruiseKmh = cruise[p.id]?.kmh(nowMs),
                picture = pictures[p.id],
                approximate = approximate,
                ridingToMe = p.ridingToMe,
            )
        }.sortedWith(compareByDescending<FriendView> { it.gapM ?: Double.NEGATIVE_INFINITY }.thenBy { it.straightM ?: Double.MAX_VALUE })
        val warnings = ArrayList<FriendWarning>()
        stoppedWarnings(friends, nowMs, warnings)
        startedWarnings(friends, warnings)
        if (myAlongM != null) behindWarnings(friends, nowMs, warnings)
        return FriendsSnapshot(friends, warnings)
    }

    /** Reports each rider detected as moving again, unless their news went stale meanwhile. */
    private fun startedWarnings(friends: List<FriendView>, out: MutableList<FriendWarning>) {
        if (startedPending.isEmpty()) return
        for (f in friends) {
            if (f.id in startedPending && !f.stale) out += FriendWarning.Started(f.id, f.nickname)
        }
        startedPending.clear()
    }

    private fun stoppedWarnings(friends: List<FriendView>, now: Long, out: MutableList<FriendWarning>) {
        for (f in friends) {
            val since = stoppedSince[f.id]
            val forMs = since?.let { now - it } ?: 0L
            val together = f.straightM != null && f.straightM <= config.togetherM
            val stoppedLong = f.stopped && !f.stale && forMs >= config.stoppedWarnAfterMs && !together
            // Once per stop: armed again only when the friend moves.
            if (latch("stop:${f.id}").step(stoppedLong, rearm = !f.stopped, now, holdMs = 0)) {
                out += FriendWarning.Stopped(f.id, f.nickname, forMs)
            }
        }
    }

    /**
     * The riders in order along the route; the first gap larger than [FriendsConfig.behindGapM]
     * from the front splits the group. Only fresh friends on the route count: a lost signal is
     * not a rider left behind.
     */
    private fun behindWarnings(friends: List<FriendView>, now: Long, out: MutableList<FriendWarning>) {
        val known = friends.filter { !it.stale && it.gapM != null }
        val rearmBelow = config.behindGapM * config.rearmRatio
        // Gaps relative to you: you are at 0.
        val riders = (known.map { it.id to it.gapM!! } + (ME to 0.0)).sortedByDescending { it.second }
        var split = -1
        for (i in 1 until riders.size) {
            if (riders[i - 1].second - riders[i].second > config.behindGapM) { split = i; break }
        }
        val frontTail = if (split > 0) riders[split - 1].second else null
        val meIndex = riders.indexOfFirst { it.first == ME }
        // You: the last one, behind the split.
        val youLast = meIndex == riders.lastIndex && riders.size > 1
        val youGap = if (youLast) riders[riders.lastIndex - 1].second else 0.0
        val youBehind = youLast && split in 1..meIndex
        if (latch("behind:$ME").step(youBehind, rearm = !youLast || youGap < rearmBelow, now, config.holdMs)) {
            out += FriendWarning.YouFellBehind(frontTail ?: youGap)
        }
        // Friends: only the leader view, you in the front group.
        val leading = meIndex == 0 && riders.size > 1
        for (f in known) {
            val index = riders.indexOfFirst { it.first == f.id }
            val behind = leading && split > 0 && index >= split
            val gap = (frontTail ?: 0.0) - f.gapM!!
            val nearFront = riders.getOrNull(index - 1)?.let { it.second - f.gapM < rearmBelow } ?: true
            if (latch("behind:${f.id}").step(behind, rearm = nearFront, now, config.holdMs)) {
                out += FriendWarning.FellBehind(f.id, f.nickname, gap)
            }
        }
    }

    private fun alongOf(p: FriendPosition, route: RouteLine): Double? {
        val hint = alongHint[p.id]
        val snap = (hint?.let { route.snap(p.point, from = (it - HINT_BACK_M).coerceAtLeast(0.0)) }
            ?.takeIf { it.offset <= config.maxOffRouteM })
            ?: route.snap(p.point)
        if (snap == null || snap.offset > config.maxOffRouteM) return null
        alongHint[p.id] = snap.along
        return snap.along
    }

    private fun forget(id: String) {
        latest.remove(id)
        stoppedSince.remove(id)
        alongHint.remove(id)
        cruise.remove(id)
        movement.remove(id)
        startedPending.remove(id)
        latches.keys.removeAll { it.endsWith(":$id") }
    }

    private fun latch(key: String) = latches.getOrPut(key) { Latch() }

    /**
     * Debounce of one warning: it fires once the condition held for the hold time, then stays
     * quiet until re-armed and never twice within [FriendsConfig.repeatAfterMs].
     */
    private inner class Latch {
        private var since: Long? = null
        private var fired = false
        private var lastFiredAt: Long? = null

        fun step(condition: Boolean, rearm: Boolean, now: Long, holdMs: Long): Boolean {
            if (!condition) {
                since = null
                if (rearm) fired = false
                return false
            }
            val start = since ?: now.also { since = it }
            if (fired || now - start < holdMs) return false
            if (lastFiredAt?.let { now - it < config.repeatAfterMs } == true) return false
            fired = true
            lastFiredAt = now
            return true
        }
    }

    private companion object {
        const val ME = "\u0000me"
        /** The next search along the route starts this far behind the last known point. */
        const val HINT_BACK_M = 2_000.0
    }
}

/**
 * What the rider chose for the group warnings (#200): [shown] as a banner, and [spoken] aloud too.
 * Spoken only when shown: turning the warnings off silences them as well.
 */
data class GroupWarningPrefs(val shown: Boolean = true, val spoken: Boolean = true, val moving: Boolean = true) {
    /** The warnings to put on screen out of [new]; "moving again" (#621) has its own switch. */
    fun toShow(new: List<FriendWarning>): List<FriendWarning> =
        if (shown) new.filter { moving || it !is FriendWarning.Started } else emptyList()

    /** A warning shown is also said (the navigation voice still has to be on). */
    val speaks: Boolean get() = shown && spoken
}

/**
 * The label of a friend's marker. In navigation ([detailed] false) only the name, plus [age] once
 * the news is old: glanceable. On the ride map ([detailed] true) also the age and the [distance]
 * from you when known: "Anna · 2 min ago · 3.4 km".
 */
fun friendMarkerLabel(f: FriendView, detailed: Boolean, age: String, distance: String?, approximate: String? = null): String {
    // Only the area (#617): say so, and no distance: it would be to the middle of the area.
    val area = approximate?.takeIf { f.approximate }
    return when {
        detailed -> listOfNotNull(f.nickname, area, age, distance.takeIf { area == null }).joinToString(" · ")
        area != null -> listOfNotNull(f.nickname, area, age.takeIf { f.stale }).joinToString(" · ")
        f.stale -> "${f.nickname} · $age"
        else -> f.nickname
    }
}

/** Whole minutes in [ageMs], for "2 min ago". */
fun ageMinutes(ageMs: Long): Long = (ageMs.coerceAtLeast(0) / 60_000L)
