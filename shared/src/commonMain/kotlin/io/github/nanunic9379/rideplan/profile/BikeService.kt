package io.github.nanunic9379.rideplan.profile

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * The service of a bike (#1043): one interval ([MaintenanceTask.GENERAL_SERVICE]) and the jobs done at it, some every
 * time and some every 2, 3 or 4 services, as a manual plans them. A job of the service has no reminder of its own.
 */
@Serializable
data class ServiceJob(val job: MaintenanceJob, val every: Int = 1)

/** The choices of "every N services". */
val SERVICE_JOB_EVERY = 1..6

/** What is done to a job at a service. */
private fun MaintenanceJob.atService(): MaintenanceItem = MaintenanceItem(
    this,
    listOf(
        when (this) {
            MaintenanceJob.CHAIN -> MaintenanceAction.TENSIONED
            MaintenanceJob.TYRES -> MaintenanceAction.PRESSURE
            else -> options.first()
        },
    ),
)

/** The reminder that stops counting by itself while its job is in the service. Lubing the chain and new tires never do. */
private val MaintenanceJob.task: MaintenanceTask?
    get() = when (this) {
        MaintenanceJob.OIL -> MaintenanceTask.ENGINE_OIL
        MaintenanceJob.AIR_FILTER -> MaintenanceTask.AIR_FILTER
        MaintenanceJob.SPARK_PLUGS -> MaintenanceTask.SPARK_PLUGS
        MaintenanceJob.VALVES -> MaintenanceTask.VALVES
        MaintenanceJob.COOLANT -> MaintenanceTask.COOLANT
        MaintenanceJob.CHAIN -> MaintenanceTask.CHAIN_TENSION
        MaintenanceJob.SHAFT -> MaintenanceTask.SHAFT_OIL
        MaintenanceJob.BELT -> MaintenanceTask.BELT_CHECK
        MaintenanceJob.BRAKE_PADS -> MaintenanceTask.BRAKE_PADS
        MaintenanceJob.BRAKE_FLUID -> MaintenanceTask.BRAKE_FLUID
        MaintenanceJob.FORK -> MaintenanceTask.FORK_OIL
        MaintenanceJob.BATTERY -> MaintenanceTask.BATTERY
        MaintenanceJob.OIL_FILTER, MaintenanceJob.GEARBOX, MaintenanceJob.CLUTCH, MaintenanceJob.BRAKE_DISCS, MaintenanceJob.TYRES,
        MaintenanceJob.INSPECTION, MaintenanceJob.INSURANCE, MaintenanceJob.ROAD_TAX -> null
    }

/** The jobs a service can hold on this bike: not the ones that are papers. */
fun Bike.serviceJobChoices(): List<MaintenanceJob> = jobsFor(finalDrive, cooling)
    .filter { it != MaintenanceJob.INSPECTION && it != MaintenanceJob.INSURANCE && it != MaintenanceJob.ROAD_TAX }

/** The service of the bike is followed: only then do its jobs count with it. */
private val Bike.serviceFollowed: Boolean
    get() = MaintenanceTask.GENERAL_SERVICE !in maintenanceStopped &&
        maintenance.firstOrNull { it.task == MaintenanceTask.GENERAL_SERVICE }.let { it == null || it.everyKm != null || it.everyMonths != null }

/** The jobs of the service that this bike has. */
val Bike.activeServiceJobs: List<ServiceJob>
    get() = serviceJobs.orEmpty().filter { it.job.appliesTo(finalDrive, cooling) }

/** The reminders that count with the service; none when it is not followed, so that no job is forgotten. */
val Bike.serviceTasks: Set<MaintenanceTask>
    get() = if (serviceFollowed) activeServiceJobs.mapNotNullTo(mutableSetOf()) { it.job.task } else emptySet()

/** The rule of the service: the rider's, or the suggested one. */
val Bike.serviceRule: MaintenanceRule
    get() = maintenance.firstOrNull { it.task == MaintenanceTask.GENERAL_SERVICE } ?: genericRule(MaintenanceTask.GENERAL_SERVICE)!!

/**
 * The jobs of the next service. A job in the logbook is due when enough services have passed since; one never
 * recorded follows the km of the bike, as in the manual: at 20,000 km with a service every 10,000 it is the second one.
 * Whoever rides little has the service by months: then the ones in the logbook count. A job never recorded that was
 * left out of the service it was due at stays due.
 */
fun Bike.nextServiceJobs(): List<ServiceJob> {
    val services = logbook.filter { it.entryPreset == MaintenancePreset.SERVICE }
    val rule = serviceRule
    fun byKm(km: Int) = rule.everyKm?.takeIf { it > 0 }?.let { (km.toDouble() / it).roundToInt() } ?: 0
    // A bike added with its km and no service written is not at its first one.
    val number = maxOf(1, services.size + 1, byKm(maxOf((rule.lastKm ?: 0) + (rule.everyKm ?: 0), odometerKm)))
    // The number of the last service in the logbook.
    val last = services.firstOrNull()?.let { maxOf(services.size, byKm(it.odometerKm)) } ?: 0
    return activeServiceJobs.filter { planned ->
        val every = planned.every.coerceAtLeast(1)
        val done = maintenanceLog.filter { it.didAtService(planned.job) }.minWithOrNull(MaintenanceRecordOrder)
        if (done == null) number % every == 0 || (number / every * every).let { it > 0 && last >= it }
        // The entry itself, when it is a service, is not one that has passed since.
        else services.count { MaintenanceRecordOrder.compare(it, done) < 0 } + 1 >= every
    }
}

/** Whether the entry did [job] the way a service does it (a battery is checked), or more: topping up the oil is not a change. */
private fun MaintenanceRecord.didAtService(job: MaintenanceJob): Boolean {
    val task = job.task ?: return entryItems.any { it.job == job }
    val usual = job.atService().actions
    return covers(task) || entryItems.any { it.job == job && it.actions.any(usual::contains) }
}

/** The items the "Service done" entry gets. */
fun Bike.nextServiceItems(): List<MaintenanceItem> = nextServiceJobs().map { it.job.atService() }.sortedBy { it.job.ordinal }

/** The jobs a quick start of the logbook fills in: for a service, the ones the rider chose, when they did. */
fun Bike.presetItems(preset: MaintenancePreset): List<MaintenanceItem> =
    if (preset == MaintenancePreset.SERVICE && serviceJobs != null) nextServiceItems() else preset.items(finalDrive, cooling)

/**
 * What the app proposes the first time the rider opens the service: the usual jobs, with their usual rhythm. Not the chain:
 * it is checked between two services, and its short interval would make every service as frequent.
 */
fun Bike.suggestedServiceJobs(): List<ServiceJob> = listOf(
    ServiceJob(MaintenanceJob.OIL), ServiceJob(MaintenanceJob.OIL_FILTER), ServiceJob(MaintenanceJob.AIR_FILTER),
    ServiceJob(MaintenanceJob.BELT), ServiceJob(MaintenanceJob.BRAKE_PADS), ServiceJob(MaintenanceJob.BATTERY),
).filter { it.job in jobsFor(finalDrive, cooling) && (it.job != MaintenanceJob.BELT || finalDrive == FinalDrive.BELT) }

/**
 * The interval to propose with [jobs]: no job may become due later than its own reminder says today, so the shortest
 * one wins, shared by the services between two times of the job. It starts early enough for the jobs of the next
 * service: the oil changed before the last service is not put off to a whole interval after it. The rider can still change it.
 */
fun Bike.serviceRuleFor(jobs: List<ServiceJob>): MaintenanceRule {
    val own = copy(serviceJobs = null).followedRules.associateBy { it.task }
    val base = serviceRule
    val rules = jobs.mapNotNull { j -> own[j.job.task]?.let { it to j.every.coerceAtLeast(1) } }
    val km = rules.mapNotNull { (rule, every) -> rule.everyKm?.div(every) } + listOfNotNull(base.everyKm)
    val months = rules.mapNotNull { (rule, every) -> rule.everyMonths?.div(every) } + listOfNotNull(base.everyMonths)
    val everyKm = km.minOrNull()
    val everyMonths = months.minOrNull()?.coerceAtLeast(1)
    val nextTime = rules.filter { (_, every) -> every == 1 }.map { it.first }
    val lastKm = everyKm?.let { interval ->
        val due = nextTime.mapNotNull { r -> r.everyKm?.let { (r.lastKm ?: 0) + it } }.minOrNull()
        due?.minus(interval)?.takeIf { it < (base.lastKm ?: 0) }
    }
    val lastAt = everyMonths?.let { interval ->
        val due = nextTime.mapNotNull { r -> r.everyMonths?.let { m -> r.lastAt?.plus(monthsMs(m)) } }.minOrNull()
        due?.minus(monthsMs(interval))?.takeIf { start -> base.lastAt.let { it == null || start < it } }
    }
    return base.copy(everyKm = everyKm, everyMonths = everyMonths, lastKm = lastKm ?: base.lastKm, lastAt = lastAt ?: base.lastAt)
}

/** The bike with its service set by the rider: the jobs and the interval. */
fun Bike.withService(rule: MaintenanceRule, jobs: List<ServiceJob>): Bike =
    withRule(rule.copy(task = MaintenanceTask.GENERAL_SERVICE)).copy(serviceJobs = jobs.distinctBy { it.job })
