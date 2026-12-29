package io.github.nanunic9379.rideplan.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.resources.Res
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The file with the models of the catalogue (#1043): composeResources/files/bike-models.json, collected by this project
 * from the manuals of the manufacturers (docs/DATA-SOURCES.md). It ships with the app, and the app downloads the newer
 * one of the main branch, so new models need no new version: keep its path and its schema.
 */
object BikeModelsFile {
    const val SCHEMA = 1
    const val MAX_BYTES = 4_000_000
    private const val PATH = "files/bike-models.json"
    private const val WEEK_MS = 7 * 86_400_000L
    private const val RETRY_MS = 6 * 3_600_000L

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private class Entry(
        val make: String,
        val name: String,
        val years: List<Int>,
        val type: BikeType,
        val cc: Int,
        val cylinders: Int,
        val layout: EngineLayout,
        val drive: FinalDrive,
        val cooling: Cooling,
        val tank: Double? = null,
        val reserve: Double? = null,
        val everyKm: Int? = null,
        val everyMonths: Int? = null,
        val jobs: Map<MaintenanceJob, Int> = emptyMap(),
        val others: List<Other> = emptyList(),
        val source: Source,
        val halvedWhenHard: Boolean = false,
        val twoStroke: Boolean = false,
    )

    @Serializable
    private class Other(val task: MaintenanceTask, val km: Int? = null, val months: Int? = null)

    @Serializable
    private class Source(val title: String, val edition: String? = null, val page: Int, val url: String? = null)

    private fun Entry.model(): BikeModel? {
        if (years.size != 2 || make.isBlank() || name.isBlank()) return null
        return BikeModel(
            make, name, years[0]..years[1], type, cc, cylinders, layout, drive, cooling, tank, reserve,
            ModelLimits(
                everyKm, everyMonths,
                jobs.map { (job, every) -> ServiceJob(job, every) },
                others.map { MaintenanceRule(it.task, everyKm = it.km, everyMonths = it.months) },
                ManualSource(source.title, source.edition, source.page, source.url),
                halvedWhenHard,
            ),
            twoStroke,
        ).takeIf { it.isSound() }
    }

    /**
     * The catalogue in [text]; null for a file this version cannot read. A model with a figure that cannot be true, or
     * with something only a newer version knows, is left out: a wrong limit is worse than none.
     */
    fun parse(text: String): BikeCatalog? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        return runCatching {
            if (root["version"]?.jsonPrimitive?.intOrNull != SCHEMA) return null
            val revision = root["revision"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: return null
            val models = root.getValue("models").jsonArray.mapNotNull { runCatching { json.decodeFromJsonElement<Entry>(it).model() }.getOrNull() }
            if (models.isEmpty()) null else BikeCatalog(models, revision)
        }.getOrNull()
    }

    /** The models that came with the app, once [builtIn] has read them. */
    var shipped: BikeCatalog? = null
        private set

    /** The models that came with the app. */
    suspend fun builtIn(): BikeCatalog =
        shipped ?: (parse(Res.readBytes(PATH).decodeToString()) ?: BikeCatalog(emptyList())).also { shipped = it }

    /** The [downloaded] file, unless the app has come with a newer one, or updates are off. */
    fun newest(builtIn: BikeCatalog, downloaded: BikeCatalog?, auto: Boolean): BikeCatalog =
        if (auto && downloaded != null && downloaded.revision > builtIn.revision) downloaded else builtIn

    /** Whether to ask for the file again: once a week, and not at once after a try that failed. */
    fun isDue(now: Long, lastSuccess: Long?, lastAttempt: Long?): Boolean =
        (lastSuccess == null || now - lastSuccess >= WEEK_MS || now < lastSuccess) &&
            (lastAttempt == null || now - lastAttempt >= RETRY_MS || now < lastAttempt)
}

private val EDITION = Regex("""\d{4}(-(0[1-9]|1[0-2]))?""")

/** Whether the figures can be true: the file comes from the network, and a slip in it must not reach a rider. */
internal fun BikeModel.isSound(): Boolean {
    val electric = cooling == Cooling.ELECTRIC
    val limits = limits ?: return false
    return !years.isEmpty() && years.first >= 1980 && years.last <= 2100 &&
        (if (electric) cc == 0 && cylinders == 0 else cc in 49..2_500 && cylinders in 1..6) &&
        finalDrive != FinalDrive.UNKNOWN && cooling != Cooling.UNKNOWN &&
        (tankLitres == null || tankLitres in 1.0..50.0) &&
        (reserveLitres == null || (tankLitres != null && reserveLitres > 0 && reserveLitres < tankLitres)) &&
        (limits.everyKm != null || limits.everyMonths != null) &&
        (limits.everyKm == null || limits.everyKm in 1_000..60_000) &&
        (limits.everyMonths == null || limits.everyMonths in 1..60) &&
        limits.jobs.all { it.job.appliesTo(finalDrive, cooling) && it.every in SERVICE_JOB_EVERY } &&
        limits.others.all { rule ->
            rule.task.appliesTo(finalDrive, cooling) && (rule.everyKm != null || rule.everyMonths != null) &&
                (rule.everyKm == null || rule.everyKm in 100..200_000) && (rule.everyMonths == null || rule.everyMonths in 1..120)
        } &&
        limits.others.map { it.task }.let { it.size == it.toSet().size } &&
        limits.source.page > 0 && limits.source.edition?.let { EDITION.matches(it) } != false &&
        limits.source.url?.startsWith("https://") != false
}

/**
 * The models file on this phone (#1043): [downloaded] is the last good copy, null before the first download. [refresh]
 * asks for a new one when it is due; it never throws.
 */
class BikeModelUpdates(private val refreshNow: suspend () -> Unit) {
    var downloaded by mutableStateOf<BikeCatalog?>(null)

    suspend fun refresh() = refreshNow()
}
