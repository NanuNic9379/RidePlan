package io.github.nanunic9379.rideplan.profile

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The maintenance list of a bike (#611): how far each item is from its next service, and which
 * notices are due. Everything is computed on the phone from the odometer and the dates the rider
 * wrote or the logbook recorded; nothing leaves the device and nothing is fetched.
 */
enum class ReminderLevel { OK, SOON, DUE }

/**
 * One item of the list. [kmLeft] and [daysLeft] are negative once overdue; null when the item
 * has no interval of that kind (or, for days, no date to count from). [progress] is how much of
 * the interval is used, 0 to 1, by whichever of km and time is closer.
 */
data class ReminderStatus(
    val rule: MaintenanceRule,
    val level: ReminderLevel,
    val kmLeft: Int?,
    val daysLeft: Int?,
    val progress: Float,
)

private const val DAY_MS = 86_400_000.0
private const val DAYS_PER_MONTH = 30.4375

/** How long [months] are, for the intervals. */
internal fun monthsMs(months: Int): Long = (months * DAYS_PER_MONTH * DAY_MS).toLong()

/** The warning distance before an interval ends: 10% of it, at least 100 km and at most 500 km. */
fun soonKm(intervalKm: Int): Int = (intervalKm / 10).coerceIn(100, 500).coerceAtMost(maxOf(1, intervalKm / 2))

/** The warning time before a calendar interval ends: 10% of it, between a week and a month. */
fun soonDays(intervalMonths: Int): Int = (intervalMonths * DAYS_PER_MONTH * 0.1).roundToInt().coerceIn(7, 30)

/** The status of a reminder, or null when it has no interval (nothing to count). */
fun MaintenanceRule.status(odometerKm: Int, now: Long): ReminderStatus? {
    if (everyKm == null && everyMonths == null) return null
    val kmLeft = everyKm?.let { (lastKm ?: 0) + it - odometerKm }
    val daysLeft = everyMonths?.let { months ->
        val start = lastAt ?: return@let null
        floor((start + months * DAYS_PER_MONTH * DAY_MS - now) / DAY_MS).toInt()
    }
    val due = isDue(odometerKm, now)
    val soon = !due && (
        (kmLeft != null && everyKm != null && kmLeft <= soonKm(everyKm)) ||
            (daysLeft != null && everyMonths != null && daysLeft <= soonDays(everyMonths))
        )
    val usedByKm = if (everyKm != null && kmLeft != null) 1f - kmLeft.toFloat() / everyKm else 0f
    val usedByTime = if (everyMonths != null && daysLeft != null) 1f - daysLeft / (everyMonths * DAYS_PER_MONTH.toFloat()) else 0f
    val progress = if (due) 1f else maxOf(usedByKm, usedByTime).coerceIn(0f, 1f)
    return ReminderStatus(this, if (due) ReminderLevel.DUE else if (soon) ReminderLevel.SOON else ReminderLevel.OK, kmLeft, daysLeft, progress)
}

/**
 * The reminders a bike follows: the standard ones for its final drive and cooling, with what the
 * rider changed, plus the ones the rider added, minus the ones the rider stopped following. A
 * reminder without any interval is only a remembered date, not followed.
 */
val Bike.followedRules: List<MaintenanceRule>
    get() {
        val saved = maintenance.associateBy { it.task }
        val standard = defaultMaintenanceRules(finalDrive, cooling).map { saved[it.task] ?: it }
        val extra = maintenance.filter { r -> standard.none { it.task == r.task } && r.task.appliesTo(finalDrive, cooling) }
        val inService = serviceTasks
        return (standard + extra).filter { it.task !in maintenanceStopped && it.task !in inService && (it.everyKm != null || it.everyMonths != null) }
    }

/** The list of the bike, the most urgent first. */
fun Bike.reminderStatuses(now: Long): List<ReminderStatus> =
    followedRules.mapNotNull { it.status(odometerKm, now) }
        .sortedWith(compareByDescending<ReminderStatus> { it.level.ordinal }.thenByDescending { it.progress })

/** How many items the Garage card of a bike shows. */
const val NEXT_SERVICES_SHOWN = 3

/** The closest services of the bike for its Garage card (#611): nothing when its reminders are off. */
fun Bike.nextServices(now: Long, limit: Int = NEXT_SERVICES_SHOWN): List<ReminderStatus> =
    if (!maintenanceReminders) emptyList() else reminderStatuses(now).take(limit)

/**
 * The one service the bike's surfaces name (Garage card, widget, cockpit): the first of [nextServices].
 * Null when reminders are off, nothing is followed, or the bike has no odometer reading.
 */
fun Bike.nextService(now: Long): ReminderStatus? = nextServices(now, 1).firstOrNull()

/** What the badge counts: overdue and coming up. Zero when this bike's reminders are off. */
data class ReminderCounts(val due: Int, val soon: Int) {
    val total: Int get() = due + soon
}

fun Bike.reminderCounts(now: Long): ReminderCounts {
    if (!maintenanceReminders) return ReminderCounts(0, 0)
    val all = reminderStatuses(now)
    return ReminderCounts(all.count { it.level == ReminderLevel.DUE }, all.count { it.level == ReminderLevel.SOON })
}

/** The bike with [rule] followed (added, or its intervals changed). */
fun Bike.withRule(rule: MaintenanceRule): Bike {
    val known = maintenance.any { it.task == rule.task }
    return copy(
        maintenance = if (known) maintenance.map { if (it.task == rule.task) rule else it } else maintenance + rule,
        maintenanceStopped = maintenanceStopped - rule.task,
        maintenanceSnoozedUntilKm = maintenanceSnoozedUntilKm - rule.task.name,
    )
}

/** The bike no longer follows [task]: the list drops it, its intervals and the logbook stay. */
fun Bike.withoutRule(task: MaintenanceTask): Bike =
    copy(maintenanceStopped = (maintenanceStopped + task).distinct())

/**
 * "Done" from the list: an entry of the logbook at the current odometer and [now], with what the
 * item usually means. The logbook then moves the starting point (see [withRecord]); undo is [undoDone].
 */
fun Bike.markedDone(task: MaintenanceTask, id: String, now: Long): Bike {
    val (items, preset) = taskStart(task)
    val all = if (preset != null) presetItems(preset) else items
    return withRecord(MaintenanceRecord(id = id, odometerKm = odometerKm, completedAt = now, items = all, preset = preset, savedAt = now))
}

/** The item as it will be after "Done today": the new starting point, to preview what changes. Null when it is not followed. */
fun Bike.afterDone(task: MaintenanceTask, now: Long): MaintenanceRule? =
    markedDone(task, "preview", now).followedRules.firstOrNull { it.task == task }

/** The rule with the suggested interval back, keeping the last time it was done; unchanged when there is no suggestion. */
fun MaintenanceRule.resetToSuggested(): MaintenanceRule =
    genericRule(task)?.copy(lastKm = lastKm, lastAt = lastAt, source = IntervalSource.GENERIC, start = start) ?: this

/**
 * "Use suggested values" on an empty list: the standard items are followed again with their
 * suggested intervals. What was done (km and dates) and the logbook are kept, and the jobs the rider chose for the
 * service too, with an interval short enough for them.
 */
fun Bike.withSuggestedValues(): Bike {
    val standard = defaultMaintenanceRules(finalDrive, cooling).map { it.task }.toSet()
    val reset = copy(
        maintenanceStopped = emptyList(),
        maintenance = maintenance.map { if (it.task in standard) it.resetToSuggested() else it },
    )
    return if (serviceJobs == null) reset else reset.withRule(reset.serviceRuleFor(activeServiceJobs))
}

/** Takes back [markedDone]: the intervals and the logbook as in [before]. The odometer stays: "Done" does not move it, a ride may have (#1006). */
fun Bike.undoDone(before: Bike): Bike =
    copy(maintenance = before.maintenance, maintenanceLog = before.maintenanceLog)

/** "Remind me after [km] km": the item stays quiet until the odometer has moved that far. */
fun Bike.snoozed(task: MaintenanceTask, km: Int = SNOOZE_KM): Bike =
    copy(maintenanceSnoozedUntilKm = maintenanceSnoozedUntilKm + (task.name to odometerKm + km))

const val SNOOZE_KM = 500

fun ProfileData.snoozeMaintenance(bikeId: String, task: MaintenanceTask): ProfileData =
    copy(bikes = bikes.map { if (it.id == bikeId) it.snoozed(task) else it })

/** One notice to send: [level] is SOON or DUE. */
data class MaintenanceNotice(
    val bikeId: String,
    val bikeName: String,
    val task: MaintenanceTask,
    val level: ReminderLevel,
    val kmLeft: Int?,
    val daysLeft: Int?,
    val odometerKm: Int,
)

private fun MaintenanceRule.baseline(): String = "${lastKm ?: 0}:${lastAt ?: 0}"
private fun noticeKey(rule: MaintenanceRule, level: ReminderLevel): String = "${rule.task.name}:${level.name}:${rule.baseline()}"

/**
 * The notices to send now, and the profile with them remembered so none is sent twice: one for
 * "coming up" and one for "overdue" per item and starting point; doing the item starts again.
 * Nothing when the switch is off, for a bike whose reminders are off, or for an item snoozed.
 */
fun ProfileData.pendingMaintenanceNotices(now: Long): Pair<List<MaintenanceNotice>, ProfileData> {
    if (!settings.maintenanceNotifications) return emptyList<MaintenanceNotice>() to this
    val notices = mutableListOf<MaintenanceNotice>()
    val updated = bikes.map { bike ->
        if (!bike.maintenanceReminders) return@map bike
        val statuses = bike.reminderStatuses(now)
        val live = statuses.map { it.rule.task.name to it.rule.baseline() }.toSet()
        // Marks of an old starting point or of an item no longer followed are forgotten.
        var marks = bike.maintenanceNotified.filter { m ->
            val parts = m.split(':')
            parts.size == 4 && (parts[0] to "${parts[2]}:${parts[3]}") in live
        }
        for (s in statuses) {
            if (s.level == ReminderLevel.OK) continue
            val snoozedUntil = bike.maintenanceSnoozedUntilKm[s.rule.task.name]
            if (snoozedUntil != null && bike.odometerKm < snoozedUntil) continue
            val key = noticeKey(s.rule, s.level)
            if (key in marks) continue
            marks = marks + key
            notices += MaintenanceNotice(bike.id, bike.name, s.rule.task, s.level, s.kmLeft, s.daysLeft, bike.odometerKm)
        }
        bike.copy(
            maintenanceNotified = marks,
            maintenanceSnoozedUntilKm = bike.maintenanceSnoozedUntilKm.filterValues { it > bike.odometerKm },
        )
    }
    return notices to copy(bikes = updated)
}

/**
 * What every surface says about one item (widget, Ride Display): one limit, whichever comes first.
 * Overdue is [Km.left] of zero or less, or [Days.left] below zero ("due today" is zero days).
 */
sealed interface ServiceLimit {
    data class Km(val left: Int) : ServiceLimit
    data class Days(val left: Int) : ServiceLimit

    val overdue: Boolean
        get() = when (this) {
            is Km -> left <= 0
            is Days -> left < 0
        }
}

/**
 * The limit of [this] to show: the one of which more of the interval is used, so an item that
 * is late by date says days even when its km are far. [useKm] false (no odometer reading) leaves the km out.
 * Null when there is nothing to count (a date item with no date yet).
 */
fun ReminderStatus.limit(useKm: Boolean = true): ServiceLimit? {
    val km = if (useKm) kmLeft else null
    val days = daysLeft
    if (km == null) return days?.let { ServiceLimit.Days(it) }
    if (days == null) return ServiceLimit.Km(km)
    val everyKm = rule.everyKm ?: return ServiceLimit.Km(km)
    val everyMonths = rule.everyMonths ?: return ServiceLimit.Km(km)
    val usedByKm = 1f - km.toFloat() / everyKm
    val usedByTime = 1f - days / (everyMonths * DAYS_PER_MONTH.toFloat())
    return if (usedByTime > usedByKm) ServiceLimit.Days(days) else ServiceLimit.Km(km)
}

/** The next service of the bike with the limit to show; km items count only with an odometer reading (0 = never entered). Null: nothing to say. */
data class NextServiceLeft(val status: ReminderStatus, val limit: ServiceLimit)

fun Bike.nextServiceLeft(now: Long): NextServiceLeft? {
    val status = nextService(now) ?: return null
    return status.limit(useKm = odometerKm > 0)?.let { NextServiceLeft(status, it) }
}
