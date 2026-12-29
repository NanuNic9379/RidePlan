package io.github.nanunic9379.rideplan.profile

import kotlin.math.roundToInt

/**
 * Changing a maintenance limit (#1043): the minus and plus steps, the three quick values and the rule that comes out
 * of what the rider set. Numbers are typed in the rider's units and stored in km.
 */

/** The longest interval in months. */
const val MAX_LIMIT_MONTHS = 240

private const val MIN_LIMIT = 100
private const val MAX_LIMIT = 999_999

/** How much one tap moves a distance of [value]. */
private fun limitStepSize(value: Int): Int = when {
    value < 2_000 -> 100
    value < 10_000 -> 500
    else -> 1_000
}

/** [value] after one tap: to the next multiple of the step, never below 100. */
fun limitStep(value: Int, up: Boolean): Int {
    val next = if (up) {
        val step = limitStepSize(value)
        (value / step + 1) * step
    } else {
        val step = limitStepSize(value - 1)
        (value - 1) / step * step
    }
    return next.coerceIn(MIN_LIMIT, MAX_LIMIT)
}

/** [months] after one tap. */
fun monthsStep(months: Int, up: Boolean): Int = (months + if (up) 1 else -1).coerceIn(1, MAX_LIMIT_MONTHS)

private fun roundLimit(value: Double): Int {
    val step = if (value < 1_000) 50 else limitStepSize(value.roundToInt())
    return maxOf(step, (value / step).roundToInt() * step)
}

/** The quick values of a distance: half, the suggested one, one and a half times it. */
fun distancePresets(suggested: Int): List<Int> =
    listOf(roundLimit(suggested / 2.0), suggested, roundLimit(suggested * 1.5)).distinct()

/** The same for an item that goes by months only. */
fun monthPresets(suggested: Int): List<Int> =
    listOf(maxOf(1, suggested / 2), suggested, (suggested * 3 / 2).coerceAtMost(MAX_LIMIT_MONTHS)).distinct()

/** A stored distance as the number of the field where it is typed. */
private fun shownDistance(km: Int, units: Units): String = units.of(km.toDouble()).roundToInt().toString()

/**
 * What the limit editor holds, as typed. [kmOn] and [monthsOn] say which limits count; [monthsFirst] is for an item
 * that goes by months, where the distance is the extra one. [fromToday] is "Start from today".
 */
data class LimitForm(
    val km: String,
    val months: String,
    val last: String,
    val kmOn: Boolean,
    val monthsOn: Boolean,
    val monthsFirst: Boolean = false,
    val fromToday: Boolean = false,
) {
    /**
     * The rule as set. What was left as it was keeps its stored value, so opening and saving never moves a number
     * through the units. A new "last time" is today; a changed interval is the rider's own.
     */
    fun rule(start: MaintenanceRule, units: Units, now: Long, odometerKm: Int): MaintenanceRule {
        val dateOnly = start.task.dateOnly
        val suggested = genericRule(start.task)?.everyKm
        val typedKm = km.toIntOrNull()?.takeIf { it > 0 && kmOn && !dateOnly }
        val everyKm = typedKm?.let { shown ->
            listOfNotNull(start.everyKm, suggested).firstOrNull { intervalShown(it, units) == shown }
                ?: units.toKm(shown.toDouble()).roundToInt()
        }
        val everyMonths = months.toIntOrNull()?.takeIf { monthsOn && it in 1..MAX_LIMIT_MONTHS }
        val lastKm = when {
            dateOnly -> start.lastKm
            fromToday && odometerKm > 0 -> odometerKm
            last == start.lastKm?.let { shownDistance(it, units) }.orEmpty() -> start.lastKm
            else -> last.toIntOrNull()?.takeIf { it >= 0 }?.let { units.toKm(it.toDouble()).roundToInt() }
        }
        val lastAt = when {
            fromToday -> now
            lastKm == start.lastKm -> start.lastAt
            lastKm != null -> now
            else -> null
        } ?: now.takeIf { everyMonths != null }
        val changed = everyKm != start.everyKm || everyMonths != start.everyMonths
        return start.copy(
            everyKm = everyKm,
            everyMonths = everyMonths,
            lastKm = lastKm,
            lastAt = lastAt,
            source = if (changed) IntervalSource.OWN else start.source,
        )
    }

    /** "Start from today": the odometer of today, when it is known, and today's date. */
    fun startedToday(units: Units, odometerKm: Int): LimitForm =
        copy(fromToday = true, last = if (odometerKm > 0) shownDistance(odometerKm, units) else last)

    companion object {
        fun of(start: MaintenanceRule, units: Units): LimitForm {
            val monthsFirst = start.task.dateOnly || start.everyKm == null && start.everyMonths != null
            return LimitForm(
                km = start.everyKm?.let { intervalShown(it, units).toString() }.orEmpty(),
                months = start.everyMonths?.toString().orEmpty(),
                last = start.lastKm?.let { shownDistance(it, units) }.orEmpty(),
                kmOn = !monthsFirst && !start.task.dateOnly || start.everyKm != null,
                monthsOn = monthsFirst || start.everyMonths != null,
                monthsFirst = monthsFirst,
            )
        }
    }
}
