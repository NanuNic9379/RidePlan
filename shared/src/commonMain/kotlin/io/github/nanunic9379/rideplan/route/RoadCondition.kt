package io.github.nanunic9379.rideplan.route

import kotlinx.serialization.Serializable

/**
 * What is wrong with the road (#731, epic #623 Road Intelligence). [defaultExpiryDays]: how long a
 * report of this kind is believed when nobody confirms it again; a hazard that weather or a
 * sweeper removes fast expires fast, a pothole stays until the council fixes it.
 */
@Serializable
enum class ConditionCategory(val defaultExpiryDays: Int) {
    /** One tap while riding: details are filled in when stopped ("to complete"). */
    UNSPECIFIED(7),
    POTHOLE(90),

    /** Gravel, sand, mud or leaves on a paved road. Moves with traffic and rain. */
    LOOSE_MATERIAL(14),
    DAMAGED_ASPHALT(90),

    /** Oil, diesel or a wet/slippery patch. Cleaned up or dried quickly. */
    OIL_WET(3),
    ROADWORKS(30),
    OTHER(14),
}

@Serializable
enum class ConditionSeverity { LOW, MEDIUM, HIGH }

/** Where the report comes from. Only [MANUAL] exists in step 1; [IMPORTED] is reserved for later data. */
@Serializable
enum class ConditionSource { MANUAL, IMPORTED }

/** Lifecycle: PENDING -> ACTIVE -> CONFIRMED/DISPUTED -> RESOLVED/EXPIRED. */
@Serializable
enum class ConditionStatus {
    /** Saved with one tap, category/severity still to complete. */
    PENDING,
    ACTIVE,
    CONFIRMED,
    DISPUTED,
    RESOLVED,
    EXPIRED;

    /** Still worth warning about (before the expiry time is considered). */
    val isLive: Boolean get() = this != RESOLVED && this != EXPIRED
}

/** One rider's opinion on a report: [agrees] = still there, otherwise gone/wrong. */
@Serializable
data class ConditionReview(val riderId: String, val agrees: Boolean, val atMs: Long)

/**
 * A reported road condition. Position in degrees; [headingDeg] is the direction of travel the
 * report is for (0 = north), null when it applies to both directions or is not known.
 * [authorId] is a local pseudonymous rider id (never an account); null for imported data.
 * Everything a rider reads is derived: source ([source]), [confidence] and expiry ([expiresAt]).
 */
@Serializable
data class RoadCondition(
    val id: String,
    val category: ConditionCategory,
    val severity: ConditionSeverity,
    val lat: Double,
    val lon: Double,
    val headingDeg: Double? = null,
    val createdAt: Long,
    val expiresAt: Long,
    val source: ConditionSource = ConditionSource.MANUAL,
    val status: ConditionStatus = ConditionStatus.ACTIVE,
    val authorId: String? = null,
    val note: String? = null,
    val reviews: List<ConditionReview> = emptyList(),
    /** When it was resolved; null otherwise. */
    val closedAt: Long? = null,
) {
    /**
     * Live and not past its expiry at [nowMs]. The one answer to "is this report still valid":
     * the sheet, the navigation alerts, the Ride Display, the exports and the counts all ask it
     * (never [ConditionStatus.isLive] alone, which ignores the expiry time).
     */
    fun isLive(nowMs: Long): Boolean = status.isLive && nowMs < expiresAt

    /** The status a rider sees at [nowMs]: a live report past its expiry reads as EXPIRED. */
    fun statusAt(nowMs: Long): ConditionStatus = if (status.isLive && nowMs >= expiresAt) ConditionStatus.EXPIRED else status

    /** Other riders' latest opinions: the author's own are ignored, one per rider. */
    private val independent: List<ConditionReview>
        get() = reviews.filter { it.riderId != authorId }.groupBy { it.riderId }.map { (_, l) -> l.maxBy { it.atMs } }

    val confirmations: Int get() = independent.count { it.agrees }
    val disputes: Int get() = independent.count { !it.agrees }

    /**
     * How much to trust the report, 0..1. Starts at [BASE_MANUAL]/[BASE_IMPORTED] (a pending
     * report is lower: details missing), +[PER_CONFIRMATION] per other rider who confirms,
     * -[PER_DISPUTE] per other rider who disputes. The author confirming their own report
     * changes nothing.
     */
    val confidence: Double
        get() {
            val base = when {
                status == ConditionStatus.PENDING -> BASE_PENDING
                source == ConditionSource.IMPORTED -> BASE_IMPORTED
                else -> BASE_MANUAL
            }
            return (base + PER_CONFIRMATION * confirmations - PER_DISPUTE * disputes).coerceIn(0.0, 1.0)
        }

    /** Whether the lifecycle allows going from this status to [to]. */
    fun canMoveTo(to: ConditionStatus): Boolean = to in allowedFrom(status)

    /** PENDING -> ACTIVE: the rider filled in the details; expiry counts from when it was reported. Null if not pending, expired, or still UNSPECIFIED. */
    fun complete(
        category: ConditionCategory,
        severity: ConditionSeverity,
        nowMs: Long,
        note: String? = this.note,
        headingDeg: Double? = this.headingDeg,
    ): RoadCondition? {
        if (status != ConditionStatus.PENDING || nowMs >= expiresAt || category == ConditionCategory.UNSPECIFIED) return null
        return copy(
            category = category,
            severity = severity,
            note = note?.trim()?.take(MAX_NOTE)?.ifBlank { null },
            headingDeg = headingDeg,
            status = ConditionStatus.ACTIVE,
            expiresAt = createdAt + category.defaultExpiryDays * MS_PER_DAY,
        )
    }

    /**
     * Another rider says the report is still there ([agrees]) or is not. The author's own review
     * is ignored (returns this): it must not raise confidence. Only ACTIVE/CONFIRMED/DISPUTED
     * reports take reviews. A confirmation renews the expiry. The status follows the balance of
     * independent opinions: more confirmations -> CONFIRMED, more disputes -> DISPUTED, level -> ACTIVE.
     */
    fun review(riderId: String, agrees: Boolean, nowMs: Long): RoadCondition {
        if (riderId == authorId || status !in REVIEWABLE || nowMs >= expiresAt) return this
        val updated = copy(reviews = reviews.filter { it.riderId != riderId } + ConditionReview(riderId, agrees, nowMs))
        val net = updated.confirmations - updated.disputes
        val next = when {
            net > 0 -> ConditionStatus.CONFIRMED
            net < 0 -> ConditionStatus.DISPUTED
            else -> ConditionStatus.ACTIVE
        }
        val renewed = if (agrees) maxOf(expiresAt, nowMs + category.defaultExpiryDays * MS_PER_DAY) else expiresAt
        return updated.copy(status = next, expiresAt = renewed)
    }

    /** Anyone live -> RESOLVED (fixed, cleaned up, or withdrawn by the author). Null if already finished. */
    fun resolve(nowMs: Long): RoadCondition? = if (status.isLive) copy(status = ConditionStatus.RESOLVED, closedAt = nowMs) else null

    /** When it stopped being live: the resolve time, or the expiry; null while live. */
    val finishedAt: Long? get() = if (status.isLive) null else closedAt ?: expiresAt

    /** Live and past its expiry -> EXPIRED (stored); this when still before. */
    fun expireIfDue(nowMs: Long): RoadCondition =
        if (status.isLive && nowMs >= expiresAt) copy(status = ConditionStatus.EXPIRED) else this

    companion object {
        /** The reports of [all] that [isLive] at [nowMs]. */
        fun liveAt(all: List<RoadCondition>, nowMs: Long): List<RoadCondition> = all.filter { it.isLive(nowMs) }

        const val MS_PER_DAY = 86_400_000L
        const val MAX_NOTE = 280
        const val BASE_MANUAL = 0.5
        const val BASE_IMPORTED = 0.4
        const val BASE_PENDING = 0.3
        const val PER_CONFIRMATION = 0.15
        const val PER_DISPUTE = 0.2

        private val REVIEWABLE = setOf(ConditionStatus.ACTIVE, ConditionStatus.CONFIRMED, ConditionStatus.DISPUTED)

        private fun allowedFrom(s: ConditionStatus): Set<ConditionStatus> = when (s) {
            ConditionStatus.PENDING -> setOf(ConditionStatus.ACTIVE, ConditionStatus.RESOLVED, ConditionStatus.EXPIRED)
            ConditionStatus.ACTIVE -> setOf(ConditionStatus.CONFIRMED, ConditionStatus.DISPUTED, ConditionStatus.RESOLVED, ConditionStatus.EXPIRED)
            ConditionStatus.CONFIRMED -> setOf(ConditionStatus.ACTIVE, ConditionStatus.DISPUTED, ConditionStatus.RESOLVED, ConditionStatus.EXPIRED)
            ConditionStatus.DISPUTED -> setOf(ConditionStatus.ACTIVE, ConditionStatus.CONFIRMED, ConditionStatus.RESOLVED, ConditionStatus.EXPIRED)
            ConditionStatus.RESOLVED, ConditionStatus.EXPIRED -> emptySet()
        }

        /**
         * One-tap report (#731): category [ConditionCategory.UNSPECIFIED], status PENDING, medium
         * severity, to be completed later with [complete].
         */
        fun pending(id: String, lat: Double, lon: Double, headingDeg: Double?, nowMs: Long, authorId: String?): RoadCondition =
            RoadCondition(
                id = id, category = ConditionCategory.UNSPECIFIED, severity = ConditionSeverity.MEDIUM,
                lat = lat, lon = lon, headingDeg = headingDeg?.let { ((it % 360.0) + 360.0) % 360.0 },
                createdAt = nowMs, expiresAt = nowMs + ConditionCategory.UNSPECIFIED.defaultExpiryDays * MS_PER_DAY,
                status = ConditionStatus.PENDING, authorId = authorId,
            )
    }
}
