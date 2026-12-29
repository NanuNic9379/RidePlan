package io.github.nanunic9379.rideplan.profile

/**
 * Where the figures of a model were read (#1043): the manual of the manufacturer, never a collection by others. The
 * rider sees it next to the limits.
 */
data class ManualSource(
    val title: String,
    /** Year and month printed on the manual, "2012-07"; only the year when there is no month. Null when it has no date. */
    val edition: String?,
    val page: Int,
    /** The page of the manufacturer with the manual; null when there is none to link. */
    val url: String? = null,
)

/** The limits of the manual: the service with its jobs, and what is done between two services. */
data class ModelLimits(
    val everyKm: Int?,
    val everyMonths: Int?,
    val jobs: List<ServiceJob>,
    val others: List<MaintenanceRule>,
    val source: ManualSource,
    /** The manual halves the intervals with rain, dust, bad roads or sporty riding. */
    val halvedWhenHard: Boolean = false,
)

/** A model of the catalogue. Only what a document of the manufacturer says; null where it says nothing. */
data class BikeModel(
    val make: String,
    val name: String,
    val years: IntRange,
    val type: BikeType,
    val cc: Int,
    val cylinders: Int,
    val layout: EngineLayout,
    val finalDrive: FinalDrive,
    val cooling: Cooling,
    val tankLitres: Double? = null,
    val reserveLitres: Double? = null,
    val limits: ModelLimits? = null,
    /** It burns its oil: there is none to change. */
    val twoStroke: Boolean = false,
) {
    val engine: Engine get() = when {
        cooling == Cooling.ELECTRIC -> Engine.ELECTRIC
        cc <= 150 -> Engine.UP_TO_150
        else -> Engine.OVER_150
    }

    /** A 50 cc: the restricted zones have rules of their own for it (#287). */
    val moped: Boolean get() = cc in 1..50
}

/** The makes, models and years to choose from when a bike is added (#1043). */
class BikeCatalog(private val models: List<BikeModel>, /** Grows with every change of the file. */ val revision: Int = 0) {
    val makes: List<String> = models.map { it.make }.distinct().sortedBy { it.lowercase() }

    /** The names of the models of [make], each once, however many entries its years have. */
    fun models(make: String): List<String> = models.filter { it.make == make }.map { it.name }.distinct().sortedBy { it.lowercase() }

    /** The years of a model, the newest first. */
    fun years(make: String, name: String): List<Int> =
        models.filter { it.make == make && it.name == name }.flatMap { it.years }.distinct().sortedDescending()

    fun find(make: String, name: String, year: Int): BikeModel? =
        models.firstOrNull { it.make == make && it.name == name && year in it.years }

    fun hasLimits(make: String, name: String): Boolean = models.any { it.make == make && it.name == name && it.limits != null }
}

/** What the rider says of the last service when a bike is added. */
sealed interface LastService {
    data class AtKm(val km: Int) : LastService
    data object Never : LastService
    data object Unknown : LastService
}

/** The jobs done between two services, by the rider: they do not follow the last service. */
private val BETWEEN_SERVICES = setOf(MaintenanceTask.CHAIN_LUBE, MaintenanceTask.CHAIN_TENSION, MaintenanceTask.TIRES)

/**
 * The bike with its reminders ready (#1043): the ones of the manual ([limits]) or the suggested ones. They count from
 * [last]; when it is not known they count from today, so that a bike with many km does not start with everything overdue.
 */
fun Bike.withFirstReminders(limits: ModelLimits?, last: LastService, now: Long): Bike {
    fun start(rule: MaintenanceRule): MaintenanceRule {
        val start = when {
            rule.task in BETWEEN_SERVICES || last == LastService.Unknown -> RuleStart(odometerKm.takeIf { it > 0 }, now)
            last is LastService.AtKm -> RuleStart(last.km.coerceIn(0, maxOf(0, odometerKm)), now, told = true)
            else -> RuleStart(null, now, told = true)
        }
        return rule.copy(lastKm = start.km, lastAt = start.at, start = start)
    }
    val standard = defaultMaintenanceRules(finalDrive, cooling)
    if (limits == null) return copy(maintenance = standard.map(::start), serviceJobs = null)
    val service = MaintenanceRule(
        MaintenanceTask.GENERAL_SERVICE, everyKm = limits.everyKm, everyMonths = limits.everyMonths, source = IntervalSource.MANUAL,
    )
    val manual = limits.others.map { it.copy(source = IntervalSource.MANUAL) } + service
    val rules = standard.map { s -> manual.firstOrNull { it.task == s.task } ?: s } + manual.filter { m -> standard.none { it.task == m.task } }
    return copy(maintenance = rules.map(::start), serviceJobs = limits.jobs)
}
