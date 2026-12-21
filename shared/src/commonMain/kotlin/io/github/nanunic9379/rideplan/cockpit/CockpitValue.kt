package io.github.nanunic9379.rideplan.cockpit

/** How much a cockpit value can be trusted right now (#636). */
enum class CockpitState {
    /** Known and fresh. */
    AVAILABLE,

    /** There is no source, or nothing was ever measured: shown as "—", never as zero. */
    UNAVAILABLE,

    /** Known once but older than its max age: shown with its age ("seen 3 min ago"), never as current. */
    STALE,

    /** The source failed. */
    ERROR,
}

/** Where a value comes from. A value with no source is unavailable. */
enum class CockpitSource {
    /** The phone's GPS, through the running navigation. */
    GPS,

    /** The route and its road data (turns, limits, remaining distance and time). */
    ROUTE,

    /** The garage: the bike the rider entered. */
    GARAGE,

    /** The ride group (friends' shared positions). */
    GROUP,

    /** The phone itself (battery). */
    DEVICE,
}

/**
 * One value of the cockpit with the honesty every surface needs (#636): [state], [source],
 * [atMs] (when it was known, on the clock of the snapshot) and whether it is [estimated] rather
 * than measured. Build it only with the factories: they keep the rules in one place.
 *
 * - [AVAILABLE] and [STALE] always have a [value] and a [source]; [STALE] also has [atMs].
 * - [UNAVAILABLE] and [ERROR] never carry a value, so a placeholder number cannot leak out.
 */
class CockpitValue<out T> private constructor(
    val value: T?,
    val state: CockpitState,
    val source: CockpitSource?,
    val atMs: Long?,
    val estimated: Boolean,
) {
    val isAvailable: Boolean get() = state == CockpitState.AVAILABLE
    val isStale: Boolean get() = state == CockpitState.STALE

    /** Milliseconds since the value was known at [nowMs]; null when it has no time. */
    fun ageMs(nowMs: Long): Long? = atMs?.let { (nowMs - it).coerceAtLeast(0L) }

    /** The value only while it is current: a stale value is never returned. */
    val current: T? get() = if (state == CockpitState.AVAILABLE) value else null

    /** The same value, now known to be older than allowed. */
    internal fun toStale(): CockpitValue<T> =
        if (value == null || source == null || atMs == null) unavailable() else CockpitValue(value, CockpitState.STALE, source, atMs, estimated)

    override fun equals(other: Any?): Boolean =
        other is CockpitValue<*> && value == other.value && state == other.state && source == other.source &&
            atMs == other.atMs && estimated == other.estimated

    override fun hashCode(): Int {
        var h = value.hashCode()
        h = 31 * h + state.hashCode()
        h = 31 * h + source.hashCode()
        h = 31 * h + atMs.hashCode()
        return 31 * h + estimated.hashCode()
    }

    override fun toString(): String = "CockpitValue($value, $state, $source, at=$atMs, estimated=$estimated)"

    companion object {
        private val none = CockpitValue<Nothing>(null, CockpitState.UNAVAILABLE, null, null, false)

        /** No data: no source, no number. */
        fun <T> unavailable(): CockpitValue<T> = none

        /** The source failed ([source]), for a surface that wants to say so. */
        fun <T> error(source: CockpitSource): CockpitValue<T> = CockpitValue(null, CockpitState.ERROR, source, null, false)

        /**
         * A value read from [source] at [atMs]. Without a [value] or without a [source] it is
         * unavailable. [estimated]: calculated, not measured (it is shown with "~").
         */
        fun <T : Any> of(value: T?, source: CockpitSource?, atMs: Long?, estimated: Boolean = false): CockpitValue<T> =
            if (value == null || source == null) unavailable() else CockpitValue(value, CockpitState.AVAILABLE, source, atMs, estimated)
    }
}
