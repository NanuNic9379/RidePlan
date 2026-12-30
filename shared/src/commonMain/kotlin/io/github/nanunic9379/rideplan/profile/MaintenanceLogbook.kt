package io.github.nanunic9379.rideplan.profile

import kotlinx.serialization.Serializable

/**
 * The service logbook of a bike: every entry says what was done (jobs, each with what was done
 * to it), when, at which km and by whom, like the service booklet of a car. Saving, editing and
 * deleting an entry keeps the reminders ([MaintenanceRule]) in step with the newest entry that
 * covers them.
 */

/** Where a job is listed in the form: the tiles are grouped like the pages of a service booklet. */
enum class JobGroup { ENGINE, CHASSIS, OTHER }

/** One job of the logbook, drawn as a tile in the form. */
@Serializable
enum class MaintenanceJob(val group: JobGroup) {
    OIL(JobGroup.ENGINE),
    OIL_FILTER(JobGroup.ENGINE),
    AIR_FILTER(JobGroup.ENGINE),
    SPARK_PLUGS(JobGroup.ENGINE),
    VALVES(JobGroup.ENGINE),
    COOLANT(JobGroup.ENGINE),
    CHAIN(JobGroup.CHASSIS),
    SHAFT(JobGroup.CHASSIS),

    /** The oil of a gearbox apart from the engine (Moto Guzzi, BMW boxers, Harley-Davidson). */
    GEARBOX(JobGroup.CHASSIS),
    BELT(JobGroup.CHASSIS),
    CLUTCH(JobGroup.CHASSIS),
    BRAKE_PADS(JobGroup.CHASSIS),
    BRAKE_FLUID(JobGroup.CHASSIS),
    BRAKE_DISCS(JobGroup.CHASSIS),
    TYRES(JobGroup.CHASSIS),
    FORK(JobGroup.OTHER),
    BATTERY(JobGroup.OTHER),
    INSPECTION(JobGroup.OTHER),
    INSURANCE(JobGroup.OTHER),
    ROAD_TAX(JobGroup.OTHER),
}

/**
 * What can be done to a job (the chips of the form). Gendered Italian words are separate entries
 * so every language can write them right; [replacement] is what the logbook colours as "replaced".
 */
@Serializable
enum class MaintenanceAction(val replacement: Boolean) {
    CHANGED(true), TOPPED_UP(false), CLEANED(false),
    CHANGED_PL(true), CHECKED_PL(false), CHECKED_M_PL(false), NEW_M_PL(true),
    VALVES_ADJUSTED(false), CHECKED(false), CHECKED_F(false), ADJUSTED_F(false), NEW_F(true),
    NEW_KIT(true), GREASED(false), TENSIONED(false), OIL_CHANGED(true),
    NEW_FRONT(true), NEW_REAR(true), FRONT(true), REAR(true), PRESSURE(false),
    SEALS(true), PASSED(false), RENEWED(false),
}

/** The chips of a job, in the order of the form; the first one is preselected. */
val MaintenanceJob.options: List<MaintenanceAction>
    get() = when (this) {
        MaintenanceJob.OIL -> listOf(MaintenanceAction.CHANGED, MaintenanceAction.TOPPED_UP)
        MaintenanceJob.OIL_FILTER -> listOf(MaintenanceAction.CHANGED)
        MaintenanceJob.AIR_FILTER -> listOf(MaintenanceAction.CHANGED, MaintenanceAction.CLEANED)
        MaintenanceJob.SPARK_PLUGS -> listOf(MaintenanceAction.CHANGED_PL, MaintenanceAction.CHECKED_PL)
        MaintenanceJob.VALVES -> listOf(MaintenanceAction.VALVES_ADJUSTED, MaintenanceAction.CHECKED)
        MaintenanceJob.COOLANT -> listOf(MaintenanceAction.CHANGED, MaintenanceAction.TOPPED_UP)
        MaintenanceJob.CHAIN -> listOf(MaintenanceAction.NEW_KIT, MaintenanceAction.GREASED, MaintenanceAction.TENSIONED)
        MaintenanceJob.SHAFT, MaintenanceJob.GEARBOX -> listOf(MaintenanceAction.OIL_CHANGED)
        MaintenanceJob.BELT -> listOf(MaintenanceAction.CHECKED_F, MaintenanceAction.NEW_F)
        MaintenanceJob.CLUTCH -> listOf(MaintenanceAction.CHECKED_F, MaintenanceAction.ADJUSTED_F, MaintenanceAction.NEW_F)
        MaintenanceJob.BRAKE_PADS -> listOf(MaintenanceAction.CHECKED_PL, MaintenanceAction.NEW_FRONT, MaintenanceAction.NEW_REAR)
        MaintenanceJob.BRAKE_FLUID -> listOf(MaintenanceAction.CHANGED, MaintenanceAction.TOPPED_UP)
        MaintenanceJob.BRAKE_DISCS -> listOf(MaintenanceAction.CHECKED_M_PL, MaintenanceAction.NEW_M_PL)
        MaintenanceJob.TYRES -> listOf(MaintenanceAction.FRONT, MaintenanceAction.REAR, MaintenanceAction.PRESSURE)
        MaintenanceJob.FORK -> listOf(MaintenanceAction.OIL_CHANGED, MaintenanceAction.SEALS)
        MaintenanceJob.BATTERY -> listOf(MaintenanceAction.CHECKED_F, MaintenanceAction.NEW_F)
        MaintenanceJob.INSPECTION -> listOf(MaintenanceAction.PASSED)
        MaintenanceJob.INSURANCE, MaintenanceJob.ROAD_TAX -> listOf(MaintenanceAction.RENEWED)
    }

/** A job of an entry with what was done to it: at least one action, all from [MaintenanceJob.options]. */
@Serializable
data class MaintenanceItem(val job: MaintenanceJob, val actions: List<MaintenanceAction>)

/** Who did the work. */
@Serializable
enum class DoneBy { SELF, SHOP }

/** Quick starts of the form: they select the usual jobs for the rider. */
@Serializable
enum class MaintenancePreset { SERVICE, TYRES, CHAIN, SHAFT, BELT }

private fun MaintenanceJob.firstItem() = MaintenanceItem(this, listOf(options.first()))

/** Electric bikes have no engine, so no engine jobs and no clutch. */
private fun isElectric(drive: FinalDrive, cooling: Cooling) = drive == FinalDrive.ELECTRIC || cooling == Cooling.ELECTRIC

/**
 * Whether the job exists on a bike with this final drive and cooling. An unknown drive or cooling
 * shows the jobs of every kind: the rider knows which one the bike has.
 */
fun MaintenanceJob.appliesTo(drive: FinalDrive, cooling: Cooling): Boolean {
    val electric = isElectric(drive, cooling)
    return when (this) {
        MaintenanceJob.OIL, MaintenanceJob.OIL_FILTER, MaintenanceJob.AIR_FILTER, MaintenanceJob.SPARK_PLUGS,
        MaintenanceJob.VALVES, MaintenanceJob.CLUTCH -> !electric
        MaintenanceJob.COOLANT -> !electric && (cooling == Cooling.LIQUID || cooling == Cooling.UNKNOWN)
        MaintenanceJob.CHAIN -> drive == FinalDrive.CHAIN || drive == FinalDrive.UNKNOWN
        MaintenanceJob.SHAFT -> drive == FinalDrive.SHAFT || drive == FinalDrive.UNKNOWN
        // With a chain the gearbox shares the oil of the engine.
        MaintenanceJob.GEARBOX -> !electric && drive != FinalDrive.CHAIN
        MaintenanceJob.BELT -> drive == FinalDrive.BELT || drive == FinalDrive.UNKNOWN
        else -> true
    }
}

/** The jobs offered for a bike, in the order of the form. */
fun jobsFor(drive: FinalDrive, cooling: Cooling): List<MaintenanceJob> =
    MaintenanceJob.entries.filter { it.appliesTo(drive, cooling) }

/** The quick starts offered for a bike: the "chain" one follows the final drive, none on an electric bike. */
fun presetsFor(drive: FinalDrive, cooling: Cooling): List<MaintenancePreset> {
    val driveJob = when {
        isElectric(drive, cooling) -> null
        drive == FinalDrive.SHAFT -> MaintenancePreset.SHAFT
        drive == FinalDrive.BELT -> MaintenancePreset.BELT
        else -> MaintenancePreset.CHAIN
    }
    return listOfNotNull(MaintenancePreset.SERVICE, MaintenancePreset.TYRES, driveJob)
}

/** The jobs a quick start selects, each with its actions, leaving out the jobs the bike does not have. */
fun MaintenancePreset.items(drive: FinalDrive, cooling: Cooling): List<MaintenanceItem> = when (this) {
    MaintenancePreset.SERVICE -> listOf(
        MaintenanceItem(MaintenanceJob.OIL, listOf(MaintenanceAction.CHANGED)),
        MaintenanceItem(MaintenanceJob.OIL_FILTER, listOf(MaintenanceAction.CHANGED)),
        MaintenanceItem(MaintenanceJob.AIR_FILTER, listOf(MaintenanceAction.CHANGED)),
        MaintenanceItem(MaintenanceJob.BRAKE_PADS, listOf(MaintenanceAction.CHECKED_PL)),
        MaintenanceItem(MaintenanceJob.BATTERY, listOf(MaintenanceAction.CHECKED_F)),
    )
    MaintenancePreset.TYRES -> listOf(MaintenanceItem(MaintenanceJob.TYRES, listOf(MaintenanceAction.FRONT, MaintenanceAction.REAR)))
    MaintenancePreset.CHAIN -> listOf(MaintenanceItem(MaintenanceJob.CHAIN, listOf(MaintenanceAction.GREASED, MaintenanceAction.TENSIONED)))
    MaintenancePreset.SHAFT -> listOf(MaintenanceItem(MaintenanceJob.SHAFT, listOf(MaintenanceAction.OIL_CHANGED)))
    MaintenancePreset.BELT -> listOf(MaintenanceItem(MaintenanceJob.BELT, listOf(MaintenanceAction.CHECKED_F)))
}.filter { it.job.appliesTo(drive, cooling) }

/** Items in the order of the form (not of the taps), so the lists always read the same. */
private fun List<MaintenanceItem>.inFormOrder() = sortedBy { it.job.ordinal }

/** Adds the items of [preset] to [current]; a job already chosen keeps what was chosen for it. */
fun mergePreset(current: List<MaintenanceItem>, preset: MaintenancePreset, drive: FinalDrive, cooling: Cooling): List<MaintenanceItem> =
    mergeItems(current, preset.items(drive, cooling))

/** Adds [more] to [current]; a job already chosen keeps what was chosen for it. */
fun mergeItems(current: List<MaintenanceItem>, more: List<MaintenanceItem>): List<MaintenanceItem> {
    val have = current.map { it.job }.toSet()
    return (current + more.filter { it.job !in have }).inFormOrder()
}

/** Taps a tile: the job is added with its first chip, or removed. */
fun List<MaintenanceItem>.toggleJob(job: MaintenanceJob): List<MaintenanceItem> =
    if (any { it.job == job }) filterNot { it.job == job } else (this + job.firstItem()).inFormOrder()

/** Taps a chip: it is added or removed, but a job always keeps at least one. */
fun List<MaintenanceItem>.toggleAction(job: MaintenanceJob, action: MaintenanceAction): List<MaintenanceItem> = map { item ->
    if (item.job != job) item
    else if (action in item.actions) {
        if (item.actions.size == 1) item else item.copy(actions = item.actions - action)
    } else item.copy(actions = (item.actions + action).sortedBy { job.options.indexOf(it) })
}

// ---- entries and reminders ------------------------------------------------------------------

/**
 * What an old record (one reminder marked "Done") says, as items of the logbook. "General
 * service" has no job: it is the [MaintenancePreset.SERVICE] title alone.
 */
private fun legacyItems(task: MaintenanceTask): List<MaintenanceItem> = when (task) {
    MaintenanceTask.ENGINE_OIL -> listOf(MaintenanceItem(MaintenanceJob.OIL, listOf(MaintenanceAction.CHANGED)))
    MaintenanceTask.CHAIN_LUBE -> listOf(MaintenanceItem(MaintenanceJob.CHAIN, listOf(MaintenanceAction.GREASED)))
    MaintenanceTask.CHAIN_TENSION -> listOf(MaintenanceItem(MaintenanceJob.CHAIN, listOf(MaintenanceAction.TENSIONED)))
    MaintenanceTask.SHAFT_OIL -> listOf(MaintenanceItem(MaintenanceJob.SHAFT, listOf(MaintenanceAction.OIL_CHANGED)))
    MaintenanceTask.BELT_CHECK -> listOf(MaintenanceItem(MaintenanceJob.BELT, listOf(MaintenanceAction.CHECKED_F)))
    MaintenanceTask.TIRES -> listOf(MaintenanceItem(MaintenanceJob.TYRES, listOf(MaintenanceAction.FRONT, MaintenanceAction.REAR)))
    MaintenanceTask.BRAKE_PADS -> listOf(MaintenanceItem(MaintenanceJob.BRAKE_PADS, listOf(MaintenanceAction.CHECKED_PL)))
    MaintenanceTask.BRAKE_FLUID -> listOf(MaintenanceItem(MaintenanceJob.BRAKE_FLUID, listOf(MaintenanceAction.CHANGED)))
    MaintenanceTask.COOLANT -> listOf(MaintenanceItem(MaintenanceJob.COOLANT, listOf(MaintenanceAction.CHANGED)))
    MaintenanceTask.GENERAL_SERVICE -> emptyList()
    MaintenanceTask.SPARK_PLUGS -> listOf(MaintenanceItem(MaintenanceJob.SPARK_PLUGS, listOf(MaintenanceAction.CHANGED_PL)))
    MaintenanceTask.AIR_FILTER -> listOf(MaintenanceItem(MaintenanceJob.AIR_FILTER, listOf(MaintenanceAction.CHANGED)))
    MaintenanceTask.VALVES -> listOf(MaintenanceItem(MaintenanceJob.VALVES, listOf(MaintenanceAction.VALVES_ADJUSTED)))
    MaintenanceTask.FORK_OIL -> listOf(MaintenanceItem(MaintenanceJob.FORK, listOf(MaintenanceAction.OIL_CHANGED)))
    MaintenanceTask.BATTERY -> listOf(MaintenanceItem(MaintenanceJob.BATTERY, listOf(MaintenanceAction.NEW_F)))
    MaintenanceTask.INSPECTION -> listOf(MaintenanceItem(MaintenanceJob.INSPECTION, listOf(MaintenanceAction.PASSED)))
    MaintenanceTask.INSURANCE -> listOf(MaintenanceItem(MaintenanceJob.INSURANCE, listOf(MaintenanceAction.RENEWED)))
    MaintenanceTask.ROAD_TAX -> listOf(MaintenanceItem(MaintenanceJob.ROAD_TAX, listOf(MaintenanceAction.RENEWED)))
}

/** The jobs of an entry; an old single-task record reads as an entry of one job. */
val MaintenanceRecord.entryItems: List<MaintenanceItem>
    get() = items.ifEmpty { task?.let(::legacyItems).orEmpty() }

/** The quick start of an entry; an old "general service" record is a service. */
val MaintenanceRecord.entryPreset: MaintenancePreset?
    get() = preset ?: if (task == MaintenanceTask.GENERAL_SERVICE) MaintenancePreset.SERVICE else null

private fun MaintenanceRecord.did(job: MaintenanceJob, vararg actions: MaintenanceAction): Boolean =
    entryItems.any { it.job == job && it.actions.any { a -> a in actions } }

/** Whether this entry resets the reminder [forTask]: what the logbook says about each reminder. */
fun MaintenanceRecord.covers(forTask: MaintenanceTask): Boolean = when (forTask) {
    MaintenanceTask.ENGINE_OIL -> did(MaintenanceJob.OIL, MaintenanceAction.CHANGED)
    MaintenanceTask.CHAIN_LUBE -> did(MaintenanceJob.CHAIN, MaintenanceAction.GREASED, MaintenanceAction.NEW_KIT)
    MaintenanceTask.CHAIN_TENSION -> did(MaintenanceJob.CHAIN, MaintenanceAction.TENSIONED, MaintenanceAction.NEW_KIT)
    MaintenanceTask.SHAFT_OIL -> did(MaintenanceJob.SHAFT, *MaintenanceJob.SHAFT.options.toTypedArray())
    MaintenanceTask.BELT_CHECK -> did(MaintenanceJob.BELT, *MaintenanceJob.BELT.options.toTypedArray())
    MaintenanceTask.TIRES -> did(MaintenanceJob.TYRES, MaintenanceAction.FRONT, MaintenanceAction.REAR)
    MaintenanceTask.BRAKE_PADS -> did(MaintenanceJob.BRAKE_PADS, *MaintenanceJob.BRAKE_PADS.options.toTypedArray())
    MaintenanceTask.BRAKE_FLUID -> did(MaintenanceJob.BRAKE_FLUID, MaintenanceAction.CHANGED)
    MaintenanceTask.COOLANT -> did(MaintenanceJob.COOLANT, MaintenanceAction.CHANGED)
    MaintenanceTask.GENERAL_SERVICE -> entryPreset == MaintenancePreset.SERVICE
    MaintenanceTask.SPARK_PLUGS -> did(MaintenanceJob.SPARK_PLUGS, MaintenanceAction.CHANGED_PL)
    MaintenanceTask.AIR_FILTER -> did(MaintenanceJob.AIR_FILTER, MaintenanceAction.CHANGED, MaintenanceAction.CLEANED)
    MaintenanceTask.VALVES -> did(MaintenanceJob.VALVES, MaintenanceAction.VALVES_ADJUSTED, MaintenanceAction.CHECKED)
    MaintenanceTask.FORK_OIL -> did(MaintenanceJob.FORK, MaintenanceAction.OIL_CHANGED)
    MaintenanceTask.BATTERY -> did(MaintenanceJob.BATTERY, MaintenanceAction.NEW_F)
    MaintenanceTask.INSPECTION -> did(MaintenanceJob.INSPECTION, MaintenanceAction.PASSED)
    MaintenanceTask.INSURANCE -> did(MaintenanceJob.INSURANCE, MaintenanceAction.RENEWED)
    MaintenanceTask.ROAD_TAX -> did(MaintenanceJob.ROAD_TAX, MaintenanceAction.RENEWED)
}

/** The reminders this entry resets. */
val MaintenanceRecord.resets: Set<MaintenanceTask>
    get() = MaintenanceTask.entries.filterTo(mutableSetOf()) { covers(it) }

/** The reminder an old "Done" button maps to, as an entry's starting point. */
fun taskStart(task: MaintenanceTask): Pair<List<MaintenanceItem>, MaintenancePreset?> =
    legacyItems(task) to if (task == MaintenanceTask.GENERAL_SERVICE) MaintenancePreset.SERVICE else null

/** Newest first: by day, then by odometer for two entries of the same day. */
val MaintenanceRecordOrder: Comparator<MaintenanceRecord> =
    compareByDescending<MaintenanceRecord> { localDay(it.completedAt) }.thenByDescending { it.odometerKm }.thenByDescending { it.completedAt }

/** The logbook, newest entry first. */
val Bike.logbook: List<MaintenanceRecord> get() = maintenanceLog.sortedWith(MaintenanceRecordOrder)

/** The last time by the logbook: its [newest] entry, or what the rider said when the bike was added if that came after it. */
private fun MaintenanceRule.lastDone(newest: MaintenanceRecord?): MaintenanceRule {
    val told = start?.takeIf { it.told && it.km != null }
    val before = newest != null && told?.km != null && newest.odometerKm < told.km && newest.completedAt < (told.at ?: Long.MIN_VALUE)
    return if (newest == null || before) copy(lastKm = start?.km, lastAt = start?.at)
    else copy(lastKm = newest.odometerKm, lastAt = newest.completedAt)
}

/** Sets the last-done values of [tasks] from the newest entry that covers each (none: as when the bike was added). */
private fun Bike.refreshReminders(tasks: Set<MaintenanceTask>): Bike {
    var rules = maintenance
    for (t in tasks) {
        val newest = maintenanceLog.filter { it.covers(t) }.minWithOrNull(MaintenanceRecordOrder)
        val known = rules.any { it.task == t }
        rules = when {
            known -> rules.map { if (it.task == t) it.lastDone(newest) else it }
            newest != null && t.appliesTo(finalDrive, cooling) ->
                rules + (defaultMaintenanceRules(finalDrive, cooling).firstOrNull { it.task == t } ?: genericRule(t) ?: MaintenanceRule(t))
                    .copy(lastKm = newest.odometerKm, lastAt = newest.completedAt)
            else -> rules
        }
    }
    return copy(maintenance = rules)
}

/**
 * Adds [record] to the logbook, or replaces the entry with the same id: the reminders it resets
 * (and those the replaced entry reset) follow the newest entry, and the odometer rises to the
 * entry's km when that is higher.
 */
fun Bike.withRecord(record: MaintenanceRecord): Bike {
    val old = maintenanceLog.firstOrNull { it.id == record.id }
    val log = if (old != null) maintenanceLog.map { if (it.id == record.id) record else it } else maintenanceLog + record
    return copy(maintenanceLog = log, odometerKm = maxOf(odometerKm, record.odometerKm))
        .refreshReminders(record.resets + old?.resets.orEmpty())
}

/** Removes an entry; the reminders it reset go back to the newest remaining entry that covers them. */
fun Bike.withoutRecord(id: String): Bike {
    val old = maintenanceLog.firstOrNull { it.id == id } ?: return this
    return copy(maintenanceLog = maintenanceLog.filterNot { it.id == id }).refreshReminders(old.resets)
}
