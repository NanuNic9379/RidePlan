package io.github.nanunic9379.rideplan.route

/**
 * Automatic removal of downloaded map and road data that has not been used for a while (#266).
 * The period is in days; 0 means never. Only data that can be downloaded again is ever removed.
 */
@OptIn(kotlin.time.ExperimentalTime::class)
object MapRetention {
    fun now(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

    /** Choices offered in Settings, in days; 0 = never. */
    val CHOICES = listOf(0, 30, 60, 90)

    const val DAY_MS = 24L * 60 * 60 * 1000

    /** True when data last used at [lastUsed] has been idle for the whole [days] period at [now]. */
    fun isDue(lastUsed: Long?, now: Long, days: Int): Boolean =
        days > 0 && lastUsed != null && lastUsed > 0 && now - lastUsed >= days * DAY_MS

    /** Whole days since [lastUsed], never negative. */
    fun idleDays(lastUsed: Long, now: Long): Int = ((now - lastUsed).coerceAtLeast(0) / DAY_MS).toInt()

    /** Bytes of the items that are due now and not in use: what the next cleanup would free. */
    fun reclaimable(items: List<io.github.nanunic9379.rideplan.personal.MapDataItem>, now: Long, days: Int): Long =
        items.filter { !it.inUse && isDue(it.lastUsed, now, days) }.sumOf { it.bytes }
}
