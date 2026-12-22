package io.github.nanunic9379.rideplan.profile

/** Plain-number helpers for a photographer's time window (#607): no time zone database needed. */
object SpotTime {
    private const val MINUTE = 60_000L

    /** "14:05" or "2:05 pm" for an instant, given the phone's UTC offset in minutes. */
    fun clock(epochMs: Long, offsetMinutes: Int, is24h: Boolean): String {
        val minutes = (((epochMs / MINUTE + offsetMinutes) % (24 * 60) + 24 * 60) % (24 * 60)).toInt()
        val h = minutes / 60
        val m = minutes % 60
        val mm = m.toString().padStart(2, '0')
        return if (is24h) "${h.toString().padStart(2, '0')}:$mm" else "${if (h % 12 == 0) 12 else h % 12}:$mm ${if (h < 12) "am" else "pm"}"
    }

    /** "2 h 10 min", "45 min" or "1 h": the rounded-up time left, never negative. */
    fun span(ms: Long): String {
        val total = ((ms.coerceAtLeast(0) + MINUTE - 1) / MINUTE).toInt()
        val h = total / 60
        val m = total % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h h"
            else -> "$h h $m min"
        }
    }

    /** The window a rider picks with the chips: [startInHours] from now, lasting [hours]. */
    fun window(nowMs: Long, startInHours: Int, hours: Int): Pair<Long, Long> {
        val from = nowMs + startInHours * 60 * MINUTE
        return from to from + hours * 60 * MINUTE
    }
}
