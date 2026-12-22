package io.github.nanunic9379.rideplan.social

/**
 * The rules of the daily check of followed rides (#160), kept apart from WorkManager so they can
 * be tested. The platform schedules the work (once a day, unmetered network only) and asks
 * [decide] each time it wakes up.
 */
object DailyCheck {
    /** One day, in hours. */
    const val PERIOD_HOURS = 24L

    /** The system may move a run anywhere in the last [FLEX_HOURS] of each period. */
    const val FLEX_HOURS = 6L

    /** The first run waits a random time on top of a day, so phones do not all ask at the same minute. */
    const val JITTER_MINUTES = 180

    enum class Decision {
        /** Ask the relays. */
        RUN,

        /** Not now (navigating): try again later. */
        LATER,

        /** The rider turned it off, or there is nothing to do it with: stop scheduling. */
        STOP,
    }

    fun decide(data: SocialData, navigating: Boolean, notificationsAllowed: Boolean): Decision = when {
        !data.dailyCheck || !data.enabled -> Decision.STOP
        !notificationsAllowed -> Decision.STOP
        navigating -> Decision.LATER
        else -> Decision.RUN
    }

    /** Minutes to wait before the first run, from a random number in [0, 1). */
    fun initialDelayMinutes(random: Double): Long = PERIOD_HOURS * 60 + (random.coerceIn(0.0, 0.999999) * JITTER_MINUTES).toLong()

    /**
     * Which of [found] to tell the rider about: a version not yet notified for that ride.
     * [notified] maps a saved ride id to the highest version already notified.
     */
    fun toNotify(found: List<FollowedCheck>, notified: Map<String, Int>): List<FollowedCheck> =
        found.filter { it.version > (notified[it.savedId] ?: 0) }
}
