package io.github.nanunic9379.rideplan.route

/** How much to trust a condition, in words (#737). */
enum class ConfidenceLevel {
    LOW, MEDIUM, HIGH;

    companion object {
        const val MEDIUM_FROM = 0.4
        const val HIGH_FROM = 0.7

        fun of(confidence: Double): ConfidenceLevel = when {
            confidence >= HIGH_FROM -> HIGH
            confidence >= MEDIUM_FROM -> MEDIUM
            else -> LOW
        }
    }
}

/** What a rider can do on a reported condition's detail view (#737). */
enum class ConditionAction { CONFIRM, DISPUTE, RESOLVE }

/** The eight points of the compass a direction of travel is read as. */
enum class Compass {
    NORTH, NORTH_EAST, EAST, SOUTH_EAST, SOUTH, SOUTH_WEST, WEST, NORTH_WEST;

    companion object {
        fun of(bearingDeg: Double): Compass {
            val normal = ((bearingDeg % 360.0) + 360.0) % 360.0
            return entries[((normal + 22.5) / 45.0).toInt() % 8]
        }
    }
}

/**
 * Everything the detail view of a reported condition says, derived from the model at [nowMs]
 * (#737): no numbers are made up here, only read.
 */
data class ReportDetail(
    val category: ConditionCategory,
    val severity: ConditionSeverity,
    /** Reported by this phone's rider: their own confirmations are not evidence. */
    val own: Boolean,
    val confidence: ConfidenceLevel,
    val confirmations: Int,
    val disputes: Int,
    /** Whole days until expiry, at least 1 while live; 0 once it is not live. */
    val daysLeft: Int,
    val expiresAt: Long,
    /** Whole days since it was reported. */
    val ageDays: Int,
    val status: ConditionStatus,
    /** Confirm / dispute are offered: not for the author, whose opinion would count for nothing. */
    val canReview: Boolean,
    val canResolve: Boolean,
)

object RoadConditionDetails {
    /** Describes [c] for the rider [riderId] at [nowMs]. */
    fun of(c: RoadCondition, riderId: String, nowMs: Long): ReportDetail {
        val live = c.isLive(nowMs)
        val own = c.authorId != null && c.authorId == riderId
        val left = if (live) ((c.expiresAt - nowMs + RoadCondition.MS_PER_DAY - 1) / RoadCondition.MS_PER_DAY).toInt().coerceAtLeast(1) else 0
        return ReportDetail(
            category = c.category,
            severity = c.severity,
            own = own,
            confidence = ConfidenceLevel.of(c.confidence),
            confirmations = c.confirmations,
            disputes = c.disputes,
            daysLeft = left,
            expiresAt = c.expiresAt,
            ageDays = ((nowMs - c.createdAt).coerceAtLeast(0) / RoadCondition.MS_PER_DAY).toInt(),
            status = c.statusAt(nowMs),
            canReview = live && !own && c.status != ConditionStatus.PENDING,
            canResolve = live,
        )
    }

    /**
     * The condition after [riderId] does [action] at [nowMs]; null when the change is not allowed
     * (already finished). The author's own confirmation or dispute leaves the report as it is
     * ([RoadCondition.review] ignores it), so it never raises confidence.
     */
    fun apply(c: RoadCondition, action: ConditionAction, riderId: String, nowMs: Long): RoadCondition? = when (action) {
        ConditionAction.CONFIRM -> c.review(riderId, true, nowMs).takeIf { c.isLive(nowMs) }
        ConditionAction.DISPUTE -> c.review(riderId, false, nowMs).takeIf { c.isLive(nowMs) }
        ConditionAction.RESOLVE -> c.takeIf { it.isLive(nowMs) }?.resolve(nowMs)
    }
}
