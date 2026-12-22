package io.github.nanunic9379.rideplan.social

import kotlinx.serialization.Serializable

/** What a report is about, for the choices of the report sheet. Each maps to a NIP-56 report type. */
enum class ReportReason(val nip56Type: String, val note: String) {
    SPAM("spam", ""),
    ABUSE("profanity", ""),
    FALSE_INFO("other", "false-or-dangerous"),
    PRIVATE_PLACE("other", "private-place-or-personal-data"),
    OTHER("other", ""),
}

/** What kind of content is being moderated, so the texts say "ride", "comment" or "rating". */
enum class ModerationSubject { RIDE, COMMENT, RATING }

/** NIP-56 reports (kind 1984): public, signed by the reporter, kept by relays. */
object Nip56 {
    const val KIND = 1984

    /**
     * A report of one event ([eventId], an `e` tag) or one addressable event ([coordinate], an `a`
     * tag, e.g. a ride) written by [author] (`p` tag, required by NIP-56). The report type is the
     * third entry of the tags, as the NIP asks. Needs at least one of [eventId] and [coordinate].
     */
    fun draft(author: String, reason: ReportReason, eventId: String? = null, coordinate: String? = null): NostrDraft {
        require(author.unhex(32) != null) { "Bad author key" }
        require(eventId != null || coordinate != null) { "Nothing to report" }
        val tags = buildList {
            eventId?.takeIf { it.unhex(32) != null }?.let { add(listOf("e", it, reason.nip56Type)) }
            coordinate?.takeIf { it.isNotBlank() }?.let { add(listOf("a", it, reason.nip56Type)) }
            add(listOf("p", author))
        }
        require(tags.size > 1) { "Nothing to report" }
        return NostrDraft(KIND, tags, reason.note)
    }

    /** The targets (event ids and ride coordinates) a signed report event points at. */
    fun targets(event: NostrEvent): List<String> {
        if (event.kind != KIND) return emptyList()
        return event.tags.asSequence()
            .filter { it.size >= 2 && (it[0] == "e" || it[0] == "a") }
            .map { it[1] }
            .filter { it.isNotBlank() && it.length <= MAX_TARGET }
            .distinct().take(MAX_TARGETS).toList()
    }

    /** The reports in [events] by people in [follows], signature checked: what the filter counts. */
    fun seen(events: List<NostrEvent>, follows: Set<String>, verifier: SchnorrVerifier): List<ReportSeen> =
        events.asSequence()
            .filter { it.kind == KIND && it.pubkey in follows }
            .filter { it.verify(verifier) }
            .flatMap { e -> targets(e).map { ReportSeen(it, e.pubkey, e.createdAt) } }
            .toList()

    private const val MAX_TARGET = 200
    private const val MAX_TARGETS = 4
}

/** NIP-02 contact list (kind 3): the people the user follows, read only, never written by RidePlan. */
object Nip02 {
    const val KIND = 3
    private const val MAX = 2000

    fun follows(event: NostrEvent): List<String> {
        if (event.kind != KIND) return emptyList()
        return event.tags.asSequence()
            .filter { it.size >= 2 && it[0] == "p" }
            .map { it[1].lowercase() }
            .filter { it.unhex(32) != null }
            .distinct().take(MAX).toList()
    }
}

/** A person muted on this phone. The name is only what the user saw when they muted. */
@Serializable
data class MutedPerson(val pubkey: String, val name: String = "", val at: Long = 0)

/** A report by [reporter] about [target] (an event id or a ride coordinate) seen on a relay. */
@Serializable
data class ReportSeen(val target: String, val reporter: String, val at: Long = 0)

/**
 * Everything the moderation keeps (#196), in the Nostr file next to the rest, never in the
 * backup and never sent anywhere. The muted list is local only.
 */
@Serializable
data class ModerationData(
    /** The switch: hide what [ContentFilter.HIDE_AT] people you follow reported. Mute works either way. */
    val hideReported: Boolean = true,
    /** The second switch: hide the comments a ride's author hid under their own ride. */
    val followAuthors: Boolean = true,
    /** The comments you hid under your own rides, by ride coordinate: the list you published. */
    val ownHidden: Map<String, List<String>> = emptyMap(),
    val muted: List<MutedPerson> = emptyList(),
    /** Single items hidden by the user alone ("Hide only this comment"). */
    val hiddenHere: List<String> = emptyList(),
    /** Who the user follows (NIP-02), read from relays. */
    val follows: List<String> = emptyList(),
    /** Reports by people in [follows], read from relays. */
    val reports: List<ReportSeen> = emptyList(),
    /** Last time follows and reports were refreshed, milliseconds. */
    val refreshedAt: Long = 0,
) {
    fun isMuted(pubkey: String) = muted.any { it.pubkey == pubkey }
}

/** Why something is hidden; the placeholder says it. */
enum class HiddenReason { MUTED, REPORTED, HIDDEN_BY_YOU, HIDDEN_BY_AUTHOR }

/** The rules, pure, so they can be tested without a phone or a relay. */
object ContentFilter {
    /** Reports from different people you follow that hide something. Fixed, not a setting (#196). */
    const val HIDE_AT = 3

    /** How many reports are kept; the newest win. */
    const val KEEP_REPORTS = 1000

    /** The people you follow who reported [target], each counted once; the author's own report does not count. */
    fun reporters(data: ModerationData, target: String, author: String? = null): Set<String> {
        val follows = data.follows.toHashSet()
        return data.reports.asSequence()
            .filter { it.target == target && it.reporter in follows && it.reporter != author }
            .mapTo(HashSet()) { it.reporter }
    }

    /**
     * Whether the item is hidden for this user, and why; null when it shows. [target] is the
     * event id or ride coordinate, [author] the pubkey that wrote it; [self] is never hidden.
     */
    fun verdict(data: ModerationData, target: String?, author: String?, self: String? = null): HiddenReason? {
        if (author != null && author == self) return null
        if (author != null && data.isMuted(author)) return HiddenReason.MUTED
        if (target != null && target in data.hiddenHere) return HiddenReason.HIDDEN_BY_YOU
        if (target != null && data.hideReported && reporters(data, target, author).size >= HIDE_AT) return HiddenReason.REPORTED
        return null
    }

    /** Adds [fresh] to [old] without doubles, keeping the newest [KEEP_REPORTS]. */
    fun mergeReports(old: List<ReportSeen>, fresh: List<ReportSeen>): List<ReportSeen> =
        (fresh + old).distinctBy { it.target to it.reporter }.sortedByDescending { it.at }.take(KEEP_REPORTS)
}

/**
 * The small API the rest of the app calls (rides now, comments and ratings next): ask
 * [isHidden], and use [mute], [unmute] and [hideHere]; reporting to relays is
 * [NostrService.report]. State is Compose state because it lives in the [SocialStore].
 */
class Moderation(private val store: SocialStore, private val now: () -> Long) {
    val data: ModerationData get() = store.data.moderation

    private val self: String? get() = store.data.signer?.pubkey

    /** Null when the item shows; else why it is hidden. [target]: event id or ride coordinate. */
    fun isHidden(target: String?, author: String?): HiddenReason? = ContentFilter.verdict(data, target, author, self)

    fun isMuted(pubkey: String) = data.isMuted(pubkey)

    /** How many different people you follow reported [target]; shown in the placeholder. */
    fun reportCount(target: String, author: String? = null): Int = ContentFilter.reporters(data, target, author).size

    fun mute(pubkey: String, name: String = "") {
        if (pubkey == self || pubkey.unhex(32) == null || data.isMuted(pubkey)) return
        update { it.copy(muted = listOf(MutedPerson(pubkey, name.take(60), now())) + it.muted) }
    }

    fun unmute(pubkey: String) = update { it.copy(muted = it.muted.filter { m -> m.pubkey != pubkey }) }

    /** "Hide only this one": gone from this phone, nobody is told. */
    fun hideHere(target: String) = update {
        if (target in it.hiddenHere) it else it.copy(hiddenHere = (listOf(target) + it.hiddenHere).take(500))
    }

    fun setHideReported(on: Boolean) = update { it.copy(hideReported = on) }

    fun setFollowAuthors(on: Boolean) = update { it.copy(followAuthors = on) }

    /** The comments you hid under your own ride [coordinate]. */
    fun ownHiddenFor(coordinate: String): List<String> = data.ownHidden[coordinate].orEmpty()

    internal fun setOwnHidden(coordinate: String, ids: List<String>) = update {
        it.copy(ownHidden = if (ids.isEmpty()) it.ownHidden - coordinate else it.ownHidden + (coordinate to ids))
    }

    internal fun saveRefresh(follows: List<String>?, reports: List<ReportSeen>, at: Long) = update {
        it.copy(
            follows = follows ?: it.follows,
            reports = ContentFilter.mergeReports(it.reports.filter { r -> follows == null || r.reporter in follows }, reports),
            refreshedAt = at,
        )
    }

    private fun update(change: (ModerationData) -> ModerationData) = store.update { it.copy(moderation = change(it.moderation)) }
}
