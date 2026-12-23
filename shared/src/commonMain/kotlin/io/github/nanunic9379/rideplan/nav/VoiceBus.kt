package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.HairpinWarningMode

/** What the phone's voice does; the bus decides what is said, this only says it. */
interface VoiceSpeaker {
    fun speak(text: String)

    /** Says [text], then calls [onDone] once the voice has finished it. */
    fun speakThen(text: String, onDone: () -> Unit)
}

/** How urgent a line is: the queue speaks the lowest ordinal first. */
enum class VoicePriority { CRITICAL, TURN, SAFETY, TRIP, INFO }

/**
 * Every kind of line the navigation says. The kind gives the priority and tells the central
 * policy ([VoiceSettings.allows], mute) which switch applies.
 */
enum class VoiceKind(val priority: VoicePriority, val ignoresMute: Boolean = false) {
    TURN(VoicePriority.TURN),
    CAMERA(VoicePriority.CRITICAL),
    AVERAGE_SPEED(VoicePriority.CRITICAL),
    ZTL(VoicePriority.CRITICAL),
    /** The crash countdown and its all-clear: also when muted, the voice may be the only thing heard. */
    EMERGENCY(VoicePriority.CRITICAL, ignoresMute = true),
    CONDITION(VoicePriority.SAFETY),
    HAIRPIN(VoicePriority.SAFETY),
    LOW_RANGE(VoicePriority.SAFETY),
    COLD(VoicePriority.TRIP),
    SUNSET(VoicePriority.TRIP),
    BREAK(VoicePriority.TRIP),
    /** The next planned fuel stop of the Ride plan, 10 km before it. */
    PLANNED_FUEL(VoicePriority.TRIP),
    GROUP(VoicePriority.TRIP),
    /** The answer to a command the rider gave: spoken even when guidance is muted. */
    REPLY(VoicePriority.TURN, ignoresMute = true),
}

/** The rider's voice switches, in one place. */
data class VoiceSettings(
    /** Sunset and cold hints. */
    val rideHints: Boolean = true,
    val roadCondition: Boolean = false,
    val groupWarnings: Boolean = true,
    val hairpin: HairpinWarningMode = HairpinWarningMode.SOUND,
) {
    fun allows(kind: VoiceKind): Boolean = when (kind) {
        VoiceKind.COLD, VoiceKind.SUNSET -> rideHints
        VoiceKind.CONDITION -> roadCondition
        VoiceKind.GROUP -> groupWarnings
        VoiceKind.HAIRPIN -> hairpin == HairpinWarningMode.VOICE
        else -> true
    }
}

/**
 * The one queue behind every spoken line of a navigation. Priority orders the lines, a stale line
 * is dropped rather than said late (passed along the route, or too old), trip and info lines keep
 * a minimum gap, a once-per-ride key is remembered here, in the session, and one policy decides
 * mute and switches. The platform voice just speaks what comes out.
 *
 * [alongM] is the rider's position along the route (null when unknown), [muted] the mute button.
 */
class VoiceBus(
    private val speaker: VoiceSpeaker,
    private val clock: () -> Long,
    private val alongM: () -> Double? = { null },
    private val muted: () -> Boolean = { false },
    var settings: VoiceSettings = VoiceSettings(),
    private val minGapMs: Long = MIN_GAP_MS,
) {
    private class Line(val text: String, val kind: VoiceKind, val seq: Long, val validUntilAlongM: Double?, val expiresAt: Long?)

    private val queue = ArrayList<Line>()
    private val once = HashSet<String>()
    private var seq = 0L
    private var lastSpokenAt: Long? = null

    /** Lines waiting for their turn. */
    val pending: Int get() = queue.size

    /**
     * Says [text]. [key]: said once per ride, also across a re-route; the key is used up even when
     * the line is muted or its switch is off, like the old "announced" flags. [validUntilAlongM]:
     * dropped if the rider passed that point before it is its turn; [maxAgeMs]: dropped when it
     * waited longer (trip and info lines default to [DEFAULT_MAX_AGE_MS]).
     * Returns false when the line was refused (mute, switch, already said).
     */
    fun say(text: String, kind: VoiceKind, key: String? = null, validUntilAlongM: Double? = null, maxAgeMs: Long? = null): Boolean {
        if (key != null && !once.add(key)) return false
        if (!permitted(kind)) return false
        val age = maxAgeMs ?: DEFAULT_MAX_AGE_MS.takeIf { kind.priority >= VoicePriority.TRIP }
        queue += Line(text, kind, seq++, validUntilAlongM, age?.let { clock() + it })
        pump()
        return true
    }

    /** Says [text] now, then calls [onDone]; for an answer that waits for the next words of the rider. */
    fun sayThen(text: String, kind: VoiceKind = VoiceKind.REPLY, onDone: () -> Unit) {
        if (!permitted(kind)) { onDone(); return }
        lastSpokenAt = clock()
        speaker.speakThen(text, onDone)
    }

    /** Speaks what is due: called after every say and on every GPS fix. */
    fun pump() {
        val now = clock()
        val along = alongM()
        queue.removeAll { (it.expiresAt != null && now > it.expiresAt) || (it.validUntilAlongM != null && along != null && along > it.validUntilAlongM) }
        while (true) {
            val next = queue.filter { eligible(it, now) }.minWithOrNull(compareBy<Line>({ it.kind.priority }, { it.seq })) ?: return
            queue.remove(next)
            if (!permitted(next.kind)) continue
            lastSpokenAt = now
            speaker.speak(next.text)
        }
    }

    /** Forgets what waits (the rider muted the voice). */
    fun clear() = queue.clear()

    /** Allows the keys that start with [prefix] to be said again ("Refuelled" clears the fuel ones). */
    fun clearOnce(prefix: String) = once.removeAll { it.startsWith(prefix) }

    private fun permitted(kind: VoiceKind) = (kind.ignoresMute || !muted()) && settings.allows(kind)

    private fun eligible(line: Line, now: Long): Boolean {
        if (line.kind.priority < VoicePriority.TRIP) return true
        val last = lastSpokenAt ?: return true
        return now - last >= minGapMs
    }

    companion object {
        const val MIN_GAP_MS = 6_000L
        const val DEFAULT_MAX_AGE_MS = 60_000L
    }
}
