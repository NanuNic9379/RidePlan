package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.RideMotion
import io.github.nanunic9379.rideplan.nav.MotionThresholds
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.social.RelayTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource

/** Where the hub reads the rider's groups, relays and private zones; read again at each use. */
class LiveShareSource(
    /** The group of an id (#197, #835): a group's own id, or a saved ride's; null when there is none. */
    val groupFor: (savedRideId: String) -> RideGroup?,
    /** The rider's Nostr relays (#3). */
    val relays: () -> List<String>,
    /** The rider's private zones (#6). */
    val zones: () -> List<PrivateZone>,
    /** The profile picture to share with the group, null when there is none or its switch is off. */
    val picture: () -> RiderPicture? = { null },
    /** What to send inside a private zone (#866); read again at each fix. */
    val inZone: () -> PrivateZoneShare = { PrivateZoneShare.AREA },
    /** The ids ([RideGroup.groupId]) of every group the rider holds; null = unknown, nothing is pruned (#892). */
    val heldGroups: (() -> Set<String>)? = null,
)

/** Position sharing in progress (#199). [startedAtMs]: on the hub's monotonic clock. */
data class ShareStatus(
    val savedId: String,
    val startedAtMs: Long,
    /** The last fix was in a private zone: nothing is being sent. */
    val inPrivateZone: Boolean = false,
    /** [inPrivateZone] and the approximate area is being sent instead of nothing (#866). */
    val areaOnly: Boolean = false,
    /** No relay is connected right now. */
    val offline: Boolean = true,
    /** Positions also go over Bluetooth to bikes in range (#201). */
    val nearby: Boolean = false,
    /** Sharing in a room outside a ride (#617): it ends at [endsAtMs], not at the finish of a navigation. */
    val room: Boolean = false,
    /** [room] only: when it ends, on the hub's monotonic clock. */
    val endsAtMs: Long? = null,
    /** [room] only: when it ends, wall clock (epoch ms), to show as a time of day. */
    val endsAtWallMs: Long? = null,
    /** [room] only: the name of the room (the ride) shown while sharing. */
    val roomName: String? = null,
    val precision: SharePrecision = SharePrecision.EXACT,
    /** [room] only: the id of the group shared with (#835). */
    val groupId: String? = null,
    /** [room] only: it goes on from a navigation (#972), not started on its own. */
    val afterNavigation: Boolean = false,
)

/**
 * Live positions of ride groups during navigation (#16, #199, #200): one [LivePositions] per group,
 * shared by the friends on the map ([feed]) and by sending, so the rider's own positions are never
 * shown back as a friend's. Opened when the first user needs it, closed with the last one.
 *
 * Sending is the rider's choice for each navigation ([startSharing]), off by default, and stops by
 * itself at the finish ([arrived]), when navigation ends and after [SharePolicy.MAX_DURATION_MS].
 * Fixes come from the navigation ([onFix]), which keeps running with the screen off inside the
 * navigation foreground service (#65); a fix inside a private zone is never sent.
 *
 * Main thread only. Everything runs in [scope]; cancelling it closes every connection.
 */
@Stable
class LiveShareHub(
    private val transport: RelayTransport,
    private val scope: CoroutineScope,
    /** Monotonic ms. On a phone it must go on while the phone sleeps, or a sharing would outlast the end the rider was told. */
    private val clock: () -> Long = TimeSource.Monotonic.markNow().let { start -> { start.elapsedNow().inWholeMilliseconds } },
    /** This phone's throwaway keys (#864): one per group while the app runs, and the filter for its own echoes. */
    private val ownKeys: OwnKeys = OwnKeys(),
    private val open: (RideGroup, List<String>, RelayTransport, CoroutineScope) -> LivePositions = { group, relays, t, s ->
        LivePositions(group.secret, group.nickname, relays, t, s, keyStore = ownKeys, slot = group.id)
    },
    /** Where positions are encrypted and sent, off the main thread; tests pass their own dispatcher. */
    private val sendContext: CoroutineContext = Dispatchers.Default,
    /** Wall clock, epoch ms: only for times of day shown to the rider (#617). */
    private val wallClock: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() },
    /** Milliseconds from a wall-clock time to the end of that local day (#617). */
    private val msToDayEnd: (Long) -> Long = { RoomSharePolicy.msToEndOfDay(it, io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes(it)) },
    /** Where the pictures received from each group are kept between connections (#892); null = memory only. */
    private val pictureStore: GroupPictureStore? = null,
) {
    /** Set by the app as soon as the stores are open; null = nothing to share. */
    var source: LiveShareSource? = null

    private class Entry(val positions: LivePositions, var users: Int)

    private val entries = HashMap<String, Entry>()

    /** Sharing right now; null when not. */
    var status by mutableStateOf<ShareStatus?>(null)
        private set

    /** Why the last sharing ended; cleared when sharing starts again or the rider dismisses it. */
    var lastStop by mutableStateOf<ShareStop?>(null)

    /** Called when [status] changes, e.g. to update the navigation notification. */
    var onChange: (() -> Unit)? = null

    /**
     * Called when sharing in a room outside a ride starts or is extended (the status), and with
     * null when it ends, whatever the reason (#617). The platform keeps its location updates and
     * the visible notice in step with it, also while the app is in the background.
     */
    var onRoomChange: ((ShareStatus?) -> Unit)? = null

    /**
     * Called about [RoomSharePolicy.REMINDER_BEFORE_END_MS] before a room sharing ends (#617), with
     * the status and whether "+1 hour" would still give more time. The platform shows the notice,
     * and takes it down again when the sharing is prolonged or ends.
     */
    var onRoomReminder: ((ShareStatus, Boolean) -> Unit)? = null

    /** The last sharing that ended was a room sharing (#617): the app tells the rider once. */
    var lastStopWasRoom = false

    /**
     * "Keep sharing after navigation" (#972): how long a sharing started in navigation goes on as a
     * room sharing when navigation ends; null = it stops (#199). Set from Settings.
     */
    var keepAfterNavigation: RoomShareDuration? = null

    /** The name shown for the group of a saved ride while a sharing goes on after navigation (#972). */
    var roomNameOf: (String) -> String? = { null }

    /** Set when a sharing started in navigation went on as a room sharing (#972); the screen tells the rider, then clears it. */
    var continued by mutableStateOf<ShareStatus?>(null)

    /** Battery saver during navigation (#172): one position at the longest interval. */
    var batterySaver = false

    /**
     * Bluetooth between nearby bikes (#201), set by the navigation while the rider's switch is on
     * and the permissions are granted; null = off. Friends in range are heard at once; this
     * rider's position goes out over Bluetooth only while sharing.
     */
    var nearby: NearbyRadio? = null
        set(value) {
            if (field === value) return
            field = value
            entries.values.forEach { it.positions.nearby = value }
            status?.let { s -> (s.copy(nearby = value != null)).takeIf { it != s }?.let { status = it; onChange?.invoke() } }
        }

    private var schedule = ShareSchedule()
    private var sending: LivePositions? = null
    private var sendingGroup: String? = null
    private var timer: Job? = null
    private var reminder: Job? = null

    /** When the notice before the end is due, on [clock]; null once given, or when there is none. */
    private var remindAtMs: Long? = null

    /** The group of [savedId] when sharing with it is possible: it has a group and relays to reach. */
    fun groupFor(savedId: String?): RideGroup? {
        val src = source ?: return null
        if (savedId == null || src.relays().isEmpty()) return null
        return runCatching { src.groupFor(savedId) }.getOrNull()
    }

    /**
     * A "follow from home" link for the group of [savedId] (#453): the group's read key, this
     * rider's relays and [route] outside their private zones. Null when the ride has no group.
     */
    fun followLink(savedId: String?, name: String?, route: List<io.github.nanunic9379.rideplan.ride.LatLon>): String? {
        val src = source ?: return null
        val group = groupFor(savedId) ?: return null
        return FollowLink.build(group, src.relays(), name, route, src.zones())
    }

    /** Friends of the group of the ride being shown: the newest position of each (#200). */
    val feed: FriendsFeed = object : FriendsFeed {
        override fun positions(ride: io.github.nanunic9379.rideplan.ride.Ride, savedId: String?): Flow<List<FriendPosition>> = positionsOf(savedId)

        override fun renewed(ride: io.github.nanunic9379.rideplan.ride.Ride, savedId: String?): Flow<Boolean> = renewedOf(savedId)

        override fun pictures(ride: io.github.nanunic9379.rideplan.ride.Ride, savedId: String?): Flow<Map<String, RiderPicture>> = picturesOf(savedId)
    }

    /**
     * The members of a group on its own (#835), by the group's id: the newest position of each.
     * Opened with the first collector and closed with the last, like the ride's [feed].
     */
    fun positionsOf(id: String?): Flow<List<FriendPosition>> {
        if (groupFor(id) == null && source != null) return emptyFlow()
        return flow {
            val (group, positions) = acquireRetrying(id) ?: return@flow
            // A new listener asks who is sharing: positions are not replayed, and a rider who stands still sends once a minute (#861).
            val ask = scope.launch { delay(PRESENCE_ASK_DELAY_MS); positions.requestPresence() }
            try {
                val latest = LatestPositions()
                positions.friendPositions().collect { emit(latest.add(it)) }
            } finally {
                ask.cancel()
                release(group)
            }
        }
    }

    /** True while the group's organiser has made a new link (#835); see [FriendsFeed.renewed]. */
    fun renewedOf(id: String?): Flow<Boolean> {
        if (groupFor(id) == null && source != null) return emptyFlow()
        return flow {
            val (group, positions) = acquireRetrying(id) ?: return@flow
            try {
                emitAll(positions.renewed)
            } finally {
                release(group)
            }
        }
    }

    /** The pictures the members of the group share, by member id. */
    fun picturesOf(id: String?): Flow<Map<String, RiderPicture>> {
        if (groupFor(id) == null && source != null) return emptyFlow()
        return flow {
            val (group, positions) = acquireRetrying(id) ?: return@flow
            try {
                emitAll(positions.pictures)
            } finally {
                release(group)
            }
        }
    }

    /**
     * Before the organiser's link changes: tells the riders still on the old link that it was
     * renewed (best effort, over the same relays and proxy as every live message). Stops this
     * rider's own sharing on that group first. [group] is the group as it was; call this before
     * replacing its key. How many relays took the notice; 0 when none did or nothing can be sent.
     */
    suspend fun announceRenewal(group: RideGroup): Int {
        if (sendingGroup == group.id) stopSharing(ShareStop.BY_RIDER, remember = false)
        val positions = acquire(group) ?: return 0
        return try {
            positions.announceRenewal()
        } finally {
            release(group)
        }
    }

    /** Starts sending this rider's position to the group of [savedId]; false when it has none. */
    fun startSharing(savedId: String): Boolean {
        status?.let { endIfOver(it, clock()) }
        if (status?.savedId == savedId) return true
        stopSharing(ShareStop.BY_RIDER, remember = false)
        val group = groupFor(savedId) ?: return false
        val positions = acquire(group) ?: return false
        sending = positions
        sendingGroup = group.id
        positions.picture = currentPicture()
        schedule = ShareSchedule()
        lastStop = null
        val started = clock()
        status = ShareStatus(savedId, started, offline = positions.connected.value.isEmpty(), nearby = nearby != null)
        timer = scope.launch {
            waitFor(SharePolicy.MAX_DURATION_MS)
            stopSharing(ShareStop.MAX_TIME)
        }
        onChange?.invoke()
        return true
    }

    /**
     * Starts sending this rider's position to the group of [savedId] outside navigation (#617),
     * for [durationMs] (never more than [RoomSharePolicy.MAX_DURATION_MS]) with [precision].
     * It ends by itself ([ShareStop.EXPIRED]), with [stopSharing], or when Settings turn it off;
     * navigation starting or ending does not touch it. False when the ride has no group or relay.
     */
    fun startRoomSharing(savedId: String, roomName: String?, durationMs: Long, precision: SharePrecision): Boolean {
        stopSharing(ShareStop.BY_RIDER, remember = false)
        val group = groupFor(savedId) ?: return false
        val positions = acquire(group) ?: return false
        val length = durationMs.coerceIn(1L, RoomSharePolicy.MAX_DURATION_MS)
        sending = positions
        sendingGroup = group.id
        positions.picture = currentPicture()
        schedule = ShareSchedule(precision)
        lastStop = null
        lastStopWasRoom = false
        val started = clock()
        status = ShareStatus(
            savedId, started, offline = positions.connected.value.isEmpty(), nearby = nearby != null,
            room = true, endsAtMs = started + length, endsAtWallMs = wallClock() + length, roomName = roomName, precision = precision,
            groupId = group.groupId,
        )
        armExpiry(length)
        onChange?.invoke()
        onRoomChange?.invoke(status)
        return true
    }

    /** Stops a room sharing only (#617); a sharing started from a navigation is left alone. */
    fun stopRoomSharing(reason: ShareStop) {
        if (status?.room == true) stopSharing(reason)
    }

    /** Prolongs a room sharing by [stepMs] from now, within the day and the maximum; false when it cannot go further. */
    fun extendRoomSharing(stepMs: Long = RoomSharePolicy.EXTEND_STEPS_MS): Boolean {
        val current = status?.takeIf { it.room } ?: return false
        val end = current.endsAtMs ?: return false
        val now = clock()
        // Already over, only not noticed yet: it must not start again.
        if (endIfOver(current, now)) return false
        val wall = wallClock()
        val newEnd = RoomSharePolicy.extendedEnd(end, now, stepMs, msToDayEnd(wall))
        if (newEnd <= end) return false
        status = current.copy(endsAtMs = newEnd, endsAtWallMs = wall + (newEnd - now))
        armExpiry(newEnd - now)
        onChange?.invoke()
        onRoomChange?.invoke(status)
        return true
    }

    /** True when [extendRoomSharing] would give more time. */
    fun canExtendRoomSharing(stepMs: Long = RoomSharePolicy.EXTEND_STEPS_MS): Boolean {
        val end = status?.takeIf { it.room }?.endsAtMs ?: return false
        return RoomSharePolicy.canExtend(end, clock(), stepMs, msToDayEnd(wallClock()))
    }

    /** Milliseconds left of a room sharing; null when none is going. */
    fun roomRemainingMs(): Long? {
        val end = status?.takeIf { it.room }?.endsAtMs ?: return null
        return (end - clock()).coerceAtLeast(0)
    }

    private fun armExpiry(inMs: Long) {
        timer?.cancel()
        dropReminder()
        timer = scope.launch {
            waitFor(inMs)
            stopSharing(ShareStop.EXPIRED)
        }
        // A sharing that is room-only gets a heads-up shortly before the end, and only if there is time for one.
        val wait = if (status?.room == true) RoomSharePolicy.reminderDelayMs(inMs) else null
        if (wait != null) {
            remindAtMs = clock() + wait
            reminder = scope.launch {
                waitFor(wait)
                remind()
            }
        }
    }

    /**
     * Waits [ms] on [clock], which goes on while the phone sleeps; a plain delay stands still then, so the clock is read
     * again every [WAIT_STEP_MS]. Never longer than a delay of [ms].
     */
    private suspend fun waitFor(ms: Long) {
        val end = clock() + ms
        var left = ms
        while (left > 0) {
            val step = minOf(left, WAIT_STEP_MS)
            delay(step)
            left = minOf(left - step, end - clock())
        }
    }

    /** The notice before the end, once, and not when the time is over already. */
    private fun remind() {
        if (remindAtMs == null) return
        remindAtMs = null
        val current = status?.takeIf { it.room } ?: return
        if (endIfOver(current, clock())) return
        onRoomReminder?.invoke(current, canExtendRoomSharing())
    }

    private fun dropReminder() {
        reminder?.cancel()
        reminder = null
        remindAtMs = null
    }

    /** Stops sending; the friends on the map stay. [remember]: show [reason] to the rider. */
    fun stopSharing(reason: ShareStop, remember: Boolean = true) {
        val ending = status ?: return
        // A room sharing is not tied to a navigation (#617): only its own end stops it.
        when (SharePolicy.afterNavigation(reason, ending.room, keepAfterNavigation != null)) {
            AfterNavigation.UNTOUCHED -> return
            AfterNavigation.CONVERT -> { continueAsRoom(ending, keepAfterNavigation ?: return); return }
            AfterNavigation.STOP -> {}
        }
        timer?.cancel()
        timer = null
        dropReminder()
        val id = sendingGroup
        // Whoever was told that this rider comes to them is told that they do not any more (nothing in a private zone).
        // The clear goes out before the connection may close (it is the last user), so release waits for it.
        val closing = sending?.let { p ->
            if (!schedule.inPrivateZone) ridingSender.end()?.let { p to it } else { ridingSender.forget(); null }
        }
        sending?.stopNearby()
        // Not sent any more: the next sharing reads the switch again.
        sending?.picture = null
        sending = null
        lastFix = null
        lastAnswerMs = null
        sendingGroup = null
        status = null
        if (remember) {
            lastStop = reason
            lastStopWasRoom = ending.room
        }
        if (id != null) {
            if (closing != null) sendRiding(closing.first, listOf(closing.second)) { release(id) } else release(id)
        }
        onChange?.invoke()
        if (ending.room) onRoomChange?.invoke(null)
    }

    /** A sharing started in navigation goes on as a room sharing with the same group and precision (#972). */
    private fun continueAsRoom(ending: ShareStatus, duration: RoomShareDuration) {
        val length = RoomSharePolicy.continueDurationMs(duration, msToDayEnd(wallClock()))
        val started = clock()
        val next = ending.copy(
            room = true, endsAtMs = started + length, endsAtWallMs = wallClock() + length,
            roomName = roomNameOf(ending.savedId), groupId = groupFor(ending.savedId)?.groupId, afterNavigation = true,
        )
        status = next
        lastStop = null
        armExpiry(length)
        continued = next
        onChange?.invoke()
        onRoomChange?.invoke(next)
    }

    /**
     * The ride of [savedId] begins right after the way to its start (#990): a sharing that went on
     * after that navigation belongs to this one again, and does not run out in the middle of the ride.
     * One the rider started for a time of their choice is left alone.
     */
    fun resumeNavigationSharing(savedId: String) {
        val current = status?.takeIf { it.room && it.savedId == savedId && it.afterNavigation } ?: return
        if (endIfOver(current, clock())) return
        dropReminder()
        timer?.cancel()
        timer = scope.launch {
            waitFor(SharePolicy.MAX_DURATION_MS)
            stopSharing(ShareStop.MAX_TIME)
        }
        continued = null
        status = current.copy(
            startedAtMs = clock(), room = false, endsAtMs = null, endsAtWallMs = null, roomName = null, groupId = null, afterNavigation = false,
        )
        onChange?.invoke()
        onRoomChange?.invoke(null)
    }

    /** The finish of the ride was reached. */
    fun arrived() = stopSharing(ShareStop.ARRIVED)

    /** A GPS fix from the navigation: sent when due and outside every private zone. */
    fun onFix(fix: Fix, motion: RideMotion = MotionThresholds.of(fix.speedMps), ridingTo: RidingTo? = null) {
        val current = status ?: return
        val positions = sending ?: return
        val now = clock()
        if (endIfOver(current, now)) return
        remindAtMs?.let { if (now >= it) remind() }
        val connected = positions.connected.value.isNotEmpty()
        // Fail closed: if the zones cannot be read nothing is known about where the rider is
        // allowed to be seen, so nothing is sent (shown as being in a private zone).
        val zones = try {
            source?.zones?.invoke().orEmpty()
        } catch (e: Exception) {
            if (!current.inPrivateZone || current.areaOnly) status = current.copy(inPrivateZone = true, areaOnly = false)
            return
        }
        // Bikes in range hear every position too: no reason to slow down without a relay (#201).
        val reachable = connected || nearby != null
        val out = schedule.next(fix, now, zones, reachable, saver = batterySaver, motion = motion, inZone = inZoneShare())
        // The switch may have changed while sharing: the next position brings the change along.
        positions.picture = currentPicture()
        val next = current.copy(inPrivateZone = schedule.inPrivateZone, areaOnly = schedule.areaOnly, offline = !connected, nearby = nearby != null)
        if (next != current) status = next
        lastFix = fix
        tellRidingTo(positions, ridingTo, now)
        if (out != null) scope.launch(sendContext) { runCatching { positions.send(out) } }
    }

    /** The time of [current] is over: the timer may be late, as it stands still while the phone sleeps. */
    private fun endIfOver(current: ShareStatus, now: Long): Boolean {
        val over = if (current.room) RoomSharePolicy.stopReason(current.endsAtMs, now)
        else SharePolicy.stopReason(current.startedAtMs, now, arrived = false)
        if (over != null) stopSharing(over)
        return over != null
    }

    private fun inZoneShare(): PrivateZoneShare = runCatching { source?.inZone?.invoke() }.getOrNull() ?: PrivateZoneShare.AREA

    private var lastFix: Fix? = null

    /** What this rider told the member they navigate to (#893). */
    private val ridingSender = RidingToSender()

    /** Set by the app: false when the rider turned "Let the rider know I'm coming" off. Read at each fix. */
    var tellRiding: () -> Boolean = { true }

    /**
     * Tells the member the rider navigates to, in a message only that member can read (#893): at a bounded rate while
     * the detour lasts, and once when it ends or the switch is turned off. In a private zone nothing is sent at all.
     */
    private fun tellRidingTo(positions: LivePositions, ridingTo: RidingTo?, now: Long) {
        if (schedule.inPrivateZone) { ridingSender.forget(); return }
        val allowed = ridingTo != null && runCatching { tellRiding() }.getOrDefault(true)
        val to = if (allowed && ridingTo != null) ridingTo.memberId to RidingToMe(ridingTo.etaSeconds, ridingTo.distanceM) else null
        ridingSender.next(to, now).takeIf { it.isNotEmpty() }?.let { sendRiding(positions, it) }
    }

    /** The last queued notice send: each batch waits for it, so notices leave in the order they were made (and get their sequence in that order). */
    private var ridingTail: Job? = null

    /** Sends [acts] one after the other, after every earlier batch; [then] runs once they are sent (or after a short timeout). */
    private fun sendRiding(positions: LivePositions, acts: List<RidingToSender.Act>, then: (() -> Unit)? = null) {
        val previous = ridingTail
        ridingTail = scope.launch {
            previous?.join()
            try {
                withContext(sendContext) {
                    withTimeoutOrNull(RIDING_SEND_TIMEOUT_MS) {
                        for (act in acts) runCatching {
                            when (act) {
                                is RidingToSender.Act.Notify -> positions.sendRidingTo(act.target, act.riding)
                                is RidingToSender.Act.Clear -> positions.sendRidingTo(act.target, null)
                            }
                        }
                    }
                }
            } finally {
                then?.invoke()
            }
        }
    }
    private var lastAnswerMs: Long? = null

    /**
     * Someone in the group asked who is sharing (#861): answer at once with the current position,
     * through the normal path (same schedule: private zones and precision), at most once per
     * [PRESENCE_ANSWER_GAP_MS]. Nothing is sent when not sharing or with no fix yet; in a private zone only the area, or nothing (#866).
     */
    private fun answerPresence(group: String, newRider: Boolean) {
        if (sendingGroup != group) return
        val positions = sending ?: return
        val fix = lastFix ?: return
        val now = clock()
        if (status?.let { endIfOver(it, now) } != false) return
        lastAnswerMs?.let { if (now - it < PRESENCE_ANSWER_GAP_MS) return }
        // Fail closed like onFix: unreadable zones send nothing.
        val zones = try { source?.zones?.invoke().orEmpty() } catch (e: Exception) { return }
        val out = schedule.now(fix, now, zones, inZone = inZoneShare()) ?: return
        lastAnswerMs = now
        // Read again: the switch may have been turned off or the picture removed since sharing started (#892).
        val picture = currentPicture()
        positions.picture = picture
        scope.launch(sendContext) {
            runCatching { positions.send(out) }
            // Only with an answer actually sent, so zones, "nothing in a private zone" and the gap all apply to the picture too.
            if (newRider) runCatching { positions.sendPictureNow() }
        }
    }

    private fun currentPicture(): RiderPicture? = runCatching { source?.picture?.invoke() }.getOrNull()

    /**
     * The id of the key [id] resolves to now (see [RideGroup.id]), null when it resolves to nothing. It changes when the
     * organiser makes a new link: whoever listens to the group must start again with it (#856).
     */
    fun keyIdOf(id: String?): String? = groupFor(id)?.id

    /**
     * Where the "GroupShare" diagnostics go (the app logs them). Counts and short ids only: never a
     * position, a nickname, a key or a relay address.
     */
    var diagnostics: ((String) -> Unit)? = null

    private fun acquire(group: RideGroup): LivePositions? {
        entries[group.id]?.let { it.users++; return it.positions }
        val relays = GroupRelays.forGroup(source?.relays?.invoke().orEmpty())
        if (relays.isEmpty()) {
            diagnostics?.invoke("group ${group.id}: not opened, no relay set")
            return null
        }
        val positions = runCatching { open(group, relays, transport, scope) }.getOrNull() ?: return null
        positions.ownKeys = ownKeys
        positions.nearby = nearby
        pictureStore?.let { positions.keepPictures(it, group.groupId) }
        positions.onPresenceRequest = { newRider -> answerPresence(group.id, newRider) }
        positions.answerPresenceRequests()
        positions.diagnostics = diagnostics?.let { log -> { text -> log("group ${group.id}: $text") } }
        diagnostics?.invoke("group ${group.id}: opened on ${relays.distinct().size} relays")
        entries[group.id] = Entry(positions, 1)
        return positions
    }

    /**
     * The group of [id] and its connection, resolved when the collection starts. The app may ask before the stores are read
     * or before a relay is set (the map listens from the start): then it waits a little instead of ending for good, which
     * left the listener dead until the page was opened again (#856). Null when there is no such group.
     */
    private suspend fun acquireRetrying(id: String?): Pair<RideGroup, LivePositions>? {
        repeat(ACQUIRE_TRIES) {
            val group = groupFor(id)
            if (group != null) acquire(group)?.let { return group to it }
            else if (source != null && source?.relays?.invoke()?.isNotEmpty() == true) return null
            delay(ACQUIRE_RETRY_MS)
        }
        return null
    }

    private fun release(group: RideGroup) = release(group.id)

    private fun release(id: String) {
        val e = entries[id] ?: return
        e.users--
        if (e.users <= 0) {
            entries.remove(id)
            e.positions.close()
            // Not at once: the rider may Undo a leave, so the check waits and then reads the groups held at that time.
            scope.launch(sendContext) { delay(PICTURE_PRUNE_DELAY_MS); pruneGroupPictures() }
        }
    }

    /** Forgets the kept pictures of groups the rider left (#892); done at start and a while after a connection closes, so an Undo of a leave finds them. */
    fun pruneGroupPictures() {
        val store = pictureStore ?: return
        val held = runCatching { source?.heldGroups?.invoke() }.getOrNull() ?: return
        store.retain(held)
    }

    private companion object {
        /** How long a stopping sharing waits for its last notice before the connection may close. */
        const val RIDING_SEND_TIMEOUT_MS = 5_000L

        /** Longer than any Undo of a leave. */
        const val PICTURE_PRUNE_DELAY_MS = 120_000L
        /** How often a waiting timer looks at the clock again. */
        const val WAIT_STEP_MS = 30_000L
        const val ACQUIRE_TRIES = 40
        const val ACQUIRE_RETRY_MS = 3_000L
        /** Lets the listener's own subscription settle before it asks. */
        const val PRESENCE_ASK_DELAY_MS = 300L
        /** At most one answer to "who is there?" per this long. */
        const val PRESENCE_ANSWER_GAP_MS = 20_000L
    }
}
