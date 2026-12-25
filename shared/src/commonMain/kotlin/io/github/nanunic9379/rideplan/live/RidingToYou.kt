package io.github.nanunic9379.rideplan.live

import kotlin.math.ceil

/**
 * What a rider who navigates to a group member tells that member (#967): who they ride to, how
 * long it takes and how far it is. It travels only inside the encrypted position message.
 * [memberId]: the throwaway key (hex) the target signs positions with in this group.
 */
data class RidingTo(val memberId: String, val etaSeconds: Int?, val distanceM: Int)

/** What a received position says about a rider who is on the way to this phone's own rider. */
data class RidingToMe(val etaSeconds: Int?, val distanceM: Int)

/** The rules of "riding to you" (#967), without any platform. */
object RidingToYou {
    /** Closer than this the rider has arrived. */
    const val ARRIVED_M = 150

    /** An estimate under this many seconds counts as arrived. */
    const val ARRIVED_ETA_S = 60

    /** How long "has arrived" stays before the notice goes. */
    const val ARRIVED_HOLD_MS = 10_000L

    private const val MAX_ETA_S = 3 * 24 * 3600
    private const val MAX_DISTANCE_M = 3_000_000

    /** The member id inside a marker id: markers of a group on its own are prefixed with "group:". */
    fun memberOf(markerId: String): String = markerId.substringAfterLast(':')

    /** A throwaway key as sent: 64 lower-case hex characters. */
    fun isMemberId(text: String): Boolean = text.length == 64 && text.all { it in '0'..'9' || it in 'a'..'f' }

    /** True when [target], as read from a position, names [myId]. A missing target is for nobody. */
    fun forMe(target: String?, myId: String): Boolean = target != null && myId.isNotEmpty() && target == myId

    /** The figures of a message when they are plausible, else null: a wrong figure never makes a notice. */
    fun sane(etaSeconds: Int?, distanceM: Int?): RidingToMe? {
        if (distanceM == null || distanceM !in 0..MAX_DISTANCE_M) return null
        if (etaSeconds != null && etaSeconds !in 0..MAX_ETA_S) return null
        return RidingToMe(etaSeconds, distanceM)
    }

    /** Whole minutes to show for [etaSeconds], at least 1; null when there is no estimate. */
    fun etaMinutes(etaSeconds: Int?): Int? = etaSeconds?.let { maxOf(1, ceil(it / 60.0).toInt()) }

    fun arrived(distanceM: Int, etaSeconds: Int?): Boolean =
        distanceM <= ARRIVED_M || (etaSeconds != null && etaSeconds < ARRIVED_ETA_S)

    /** The nearest in time first, the ones without an estimate by distance after them. */
    /** The zoom at which both points fit on a phone-wide map with some air around them, 4..16. */
    fun fitZoom(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val midLat = (aLat + bLat) / 2
        val dLon = kotlin.math.abs(aLon - bLon).let { if (it > 180) 360 - it else it } * kotlin.math.cos(midLat * kotlin.math.PI / 180)
        val span = maxOf(kotlin.math.abs(aLat - bLat), dLon, 0.0005)
        return (kotlin.math.ln(360.0 / span) / kotlin.math.ln(2.0)).coerceIn(4.0, 16.0)
    }

    internal fun nearestFirst(): Comparator<RidingNotice> =
        compareBy<RidingNotice> { it.etaSeconds ?: Int.MAX_VALUE }.thenBy { it.distanceM }
}

/** A rider heard riding to this phone's rider, as the tracker takes it. */
data class RidingRider(
    val key: String,
    val name: String,
    val etaSeconds: Int?,
    val distanceM: Int,
    /** No news for [FriendsConfig.staleAfterMs]. */
    val stale: Boolean,
)

enum class NoticePhase { RIDING, ARRIVED }

/** One notification: [progress] is the part of the first distance already covered, 0..1. */
data class RidingNotice(
    val key: String,
    val name: String,
    val phase: NoticePhase,
    val etaSeconds: Int?,
    val distanceM: Int,
    val progress: Float,
)

/** The chip on the map: [name] is the nearest rider, [others] how many more ride to you, [etaSeconds] the nearest estimate. */
data class RidingChip(val key: String, val name: String, val others: Int, val etaSeconds: Int?)

data class RidingSnapshot(val notices: List<RidingNotice>, val chip: RidingChip?) {
    companion object { val NONE = RidingSnapshot(emptyList(), null) }
}

/**
 * Turns the riders heard riding to you into the notifications and the chip (#967). A rider who is
 * not heard any more, or whose news is stale, is dropped at once with everything held for them
 * (mute, chip dismissal, arrival), so a later ride to you starts clean.
 */
class RidingToYouTracker(private val arrivedHoldMs: Long = RidingToYou.ARRIVED_HOLD_MS) {
    private class State(var startM: Int, var arrivedAtMs: Long? = null)

    private val states = LinkedHashMap<String, State>()
    private val muted = HashSet<String>()
    private val chipHidden = HashSet<String>()

    /** Silences the notification of [key] until they stop riding to you. */
    fun mute(key: String) { muted += key }

    /** Hides the chip for the riders heard now; one who starts riding to you later shows it again. */
    fun hideChip() { chipHidden += states.keys }

    fun update(riders: List<RidingRider>, nowMs: Long): RidingSnapshot {
        val live = riders.filter { !it.stale }.associateBy { it.key }
        states.keys.retainAll(live.keys)
        muted.retainAll(live.keys)
        chipHidden.retainAll(live.keys)
        val all = ArrayList<RidingNotice>()
        for ((key, r) in live) {
            val s = states.getOrPut(key) { State(r.distanceM) }
            if (r.distanceM > s.startM) s.startM = r.distanceM
            if (s.arrivedAtMs == null && RidingToYou.arrived(r.distanceM, r.etaSeconds)) s.arrivedAtMs = nowMs
            val progress = if (s.startM <= 0) 1f else (1f - r.distanceM.toFloat() / s.startM).coerceIn(0f, 1f)
            val phase = if (s.arrivedAtMs != null) NoticePhase.ARRIVED else NoticePhase.RIDING
            all += RidingNotice(key, r.name, phase, r.etaSeconds, r.distanceM, progress)
        }
        val notices = all.filter { n ->
            val at = states[n.key]?.arrivedAtMs
            n.key !in muted && (at == null || nowMs - at < arrivedHoldMs)
        }
        val coming = all.filter { it.phase == NoticePhase.RIDING && it.key !in chipHidden }.sortedWith(RidingToYou.nearestFirst())
        val chip = coming.firstOrNull()?.let { RidingChip(it.key, it.name, coming.size - 1, it.etaSeconds) }
        return RidingSnapshot(notices.sortedWith(RidingToYou.nearestFirst()), chip)
    }
}

/** What the platform shows for the riders coming to you: [post] gets the current notices each time, an empty list removes them all. */
class RidingNoticeActions(val post: (List<RidingNotice>) -> Unit)

/**
 * Asks that come from outside the composition, e.g. the buttons of the notification (#967).
 * Process-wide: the notification and the app are one process.
 */
object RidingToYouBus {
    /** Riders whose notification the rider muted ("Mute for this ride"). */
    val muted = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())

    /** A rider to show on the map, set by "Show on map"; the map takes it and sets null. */
    val show = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    fun mute(key: String) { muted.value = muted.value + key }
}
