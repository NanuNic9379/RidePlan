package io.github.nanunic9379.rideplan.live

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
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource

/** Where the hub reads the rider's groups, relays and private zones; read again at each use. */
class LiveShareSource(
    /** The group of a saved ride (#197), null when the ride has none. */
    val groupFor: (savedRideId: String) -> RideGroup?,
    /** The rider's Nostr relays (#3). */
    val relays: () -> List<String>,
    /** The rider's private zones (#6). */
    val zones: () -> List<PrivateZone>,
    /** The profile picture to share with the group, null when there is none or its switch is off. */
    val picture: () -> RiderPicture? = { null },
)

/** Position sharing in progress (#199). [startedAtMs]: on the hub's monotonic clock. */
data class ShareStatus(
    val savedId: String,
    val startedAtMs: Long,
    /** The last fix was in a private zone: nothing is being sent. */
    val inPrivateZone: Boolean = false,
    /** No relay is connected right now. */
    val offline: Boolean = true,
    /** Positions also go over Bluetooth to bikes in range (#201). */
    val nearby: Boolean = false,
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
    private val clock: () -> Long = TimeSource.Monotonic.markNow().let { start -> { start.elapsedNow().inWholeMilliseconds } },
    private val open: (RideGroup, List<String>, RelayTransport, CoroutineScope) -> LivePositions = { group, relays, t, s ->
        LivePositions(group.secret, group.nickname, relays, t, s)
    },
    /** Where positions are encrypted and sent, off the main thread; tests pass their own dispatcher. */
    private val sendContext: CoroutineContext = Dispatchers.Default,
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
        override fun positions(ride: io.github.nanunic9379.rideplan.ride.Ride, savedId: String?): Flow<List<FriendPosition>> {
            val group = groupFor(savedId) ?: return emptyFlow()
            return flow {
                val positions = acquire(group) ?: return@flow
                try {
                    val latest = LatestPositions()
                    positions.friendPositions().collect { emit(latest.add(it)) }
                } finally {
                    release(group)
                }
            }
        }

        override fun pictures(ride: io.github.nanunic9379.rideplan.ride.Ride, savedId: String?): Flow<Map<String, RiderPicture>> {
            val group = groupFor(savedId) ?: return emptyFlow()
            return flow {
                val positions = acquire(group) ?: return@flow
                try {
                    emitAll(positions.pictures)
                } finally {
                    release(group)
                }
            }
        }
    }

    /** Starts sending this rider's position to the group of [savedId]; false when it has none. */
    fun startSharing(savedId: String): Boolean {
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
            delay(SharePolicy.MAX_DURATION_MS)
            stopSharing(ShareStop.MAX_TIME)
        }
        onChange?.invoke()
        return true
    }

    /** Stops sending; the friends on the map stay. [remember]: show [reason] to the rider. */
    fun stopSharing(reason: ShareStop, remember: Boolean = true) {
        if (status == null) return
        timer?.cancel()
        timer = null
        val id = sendingGroup
        sending?.stopNearby()
        // Not sent any more: the next sharing reads the switch again.
        sending?.picture = null
        sending = null
        sendingGroup = null
        status = null
        if (remember) lastStop = reason
        if (id != null) release(id)
        onChange?.invoke()
    }

    /** The finish of the ride was reached. */
    fun arrived() = stopSharing(ShareStop.ARRIVED)

    /** A GPS fix from the navigation: sent when due and outside every private zone. */
    fun onFix(fix: Fix) {
        val current = status ?: return
        val positions = sending ?: return
        val now = clock()
        SharePolicy.stopReason(current.startedAtMs, now, arrived = false)?.let { stopSharing(it); return }
        val connected = positions.connected.value.isNotEmpty()
        val zones = runCatching { source?.zones?.invoke() }.getOrNull().orEmpty()
        // Bikes in range hear every position too: no reason to slow down without a relay (#201).
        val reachable = connected || nearby != null
        val out = schedule.next(fix, now, zones, reachable, saver = batterySaver)
        // The switch may have changed while sharing: the next position brings the change along.
        positions.picture = currentPicture()
        val next = current.copy(inPrivateZone = schedule.inPrivateZone, offline = !connected, nearby = nearby != null)
        if (next != current) status = next
        if (out != null) scope.launch(sendContext) { runCatching { positions.send(out) } }
    }

    private fun currentPicture(): RiderPicture? = runCatching { source?.picture?.invoke() }.getOrNull()

    private fun acquire(group: RideGroup): LivePositions? {
        entries[group.id]?.let { it.users++; return it.positions }
        val relays = source?.relays?.invoke().orEmpty()
        if (relays.isEmpty()) return null
        val positions = runCatching { open(group, relays, transport, scope) }.getOrNull() ?: return null
        positions.nearby = nearby
        entries[group.id] = Entry(positions, 1)
        return positions
    }

    private fun release(group: RideGroup) = release(group.id)

    private fun release(id: String) {
        val e = entries[id] ?: return
        e.users--
        if (e.users <= 0) {
            entries.remove(id)
            e.positions.close()
        }
    }
}
