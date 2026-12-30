package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.profile.localDate
import io.github.nanunic9379.rideplan.ride.ShareScrub
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What goes into an export file (#739). The defaults are the safe ones. */
data class ExportOptions(
    /** Also reports that are resolved or expired. */
    val includeFinished: Boolean = false,
    /** Also reports that came from a file, not made by this rider. */
    val includeImported: Boolean = false,
    /** Free text can say more than the rider means to: off by default. */
    val includeNotes: Boolean = false,
)

/** A file ready to share or save: [bytes] is its size, [count] the reports in it. */
data class ExportFile(val name: String, val text: String, val count: Int, val bytes: Int)

/** Why a file cannot be imported; nothing changes when it happens. */
sealed interface ImportProblem {
    /** Not JSON, not ours, too big. */
    data object NotReportsFile : ImportProblem

    /** Written by a newer RidePlan, with this [version] of the format. */
    data class NewerFormat(val version: Int) : ImportProblem
}

/**
 * What an import would do, computed without writing anything. [toAdd] are ready to store
 * (source IMPORTED, no author, no reviews). [duplicates]: same id or the same kind of report
 * within [RoadConditionExchange.NEAR_M]; [expired]: finished or past expiry; [unreadable]: not a
 * valid report; [overCap]: no room left in the store.
 */
data class ImportPreview(
    val exportedAt: Long?,
    val total: Int,
    val toAdd: List<RoadCondition>,
    val duplicates: Int,
    val expired: Int,
    val unreadable: Int,
    val overCap: Int,
) {
    val added: Int get() = toAdd.size
}

sealed interface ImportParse {
    data class Ready(val preview: ImportPreview) : ImportParse
    data class Failed(val problem: ImportProblem) : ImportParse
}

/**
 * Local export and import of road reports (#739): one versioned JSON file, the shape of the local
 * store plus a format marker. No rider id, no reviews and no ride track ever go into it; imported
 * reports are marked as imported with a lower confidence and never count as a confirmation.
 * Pure and offline: nothing here touches the store, files or the network.
 */
object RoadConditionExchange {
    /** Two reports of the same kind this close, facing compatible ways, are the same one. */
    const val NEAR_M = 30.0

    /** A file bigger than this (characters) is not read: far above 2,000 reports with notes. */
    const val MAX_FILE_CHARS = 5_000_000

    private const val MAX_ID = 80

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ---- Export ------------------------------------------------------------------------

    /**
     * The reports [options] select at [nowMs], oldest first. Reports still waiting for their details
     * never go out, and neither does one inside a private zone of [zones] (#6): it would say where the rider lives.
     */
    fun select(all: List<RoadCondition>, options: ExportOptions, nowMs: Long, zones: List<PrivateZone> = emptyList()): List<RoadCondition> =
        ShareScrub.conditions(all, zones).filter { c ->
            c.status != ConditionStatus.PENDING &&
                (options.includeFinished || c.isLive(nowMs)) &&
                (options.includeImported || c.source == ConditionSource.MANUAL)
        }.sortedBy { it.createdAt }

    /** A report as it leaves the phone: no rider id, no reviews, notes only when asked. */
    fun redact(c: RoadCondition, includeNotes: Boolean): RoadCondition =
        c.copy(authorId = null, reviews = emptyList(), note = if (includeNotes) c.note else null)

    /** The export file for [options]. */
    fun export(all: List<RoadCondition>, options: ExportOptions, nowMs: Long, zones: List<PrivateZone> = emptyList()): ExportFile {
        val items = select(all, options, nowMs, zones).map { redact(it, options.includeNotes) }
        val text = RoadConditionStore.encode(RoadConditionFile(exportedAt = nowMs, conditions = items))
        return ExportFile(fileName(nowMs), text, items.size, text.encodeToByteArray().size)
    }

    /** road-reports-YYYY-MM-DD.json, the day on the phone's clock. */
    fun fileName(nowMs: Long, offsetMinutes: (Long) -> Int = ::localUtcOffsetMinutes): String {
        val (d, m, y) = localDate(nowMs, offsetMinutes)
        return "road-reports-$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}.json"
    }

    // ---- Import ------------------------------------------------------------------------

    /**
     * Reads [text] and works out what importing it would do against the reports already on the
     * phone ([local]). An unreadable entry is counted and skipped, the rest still imports.
     */
    fun preview(text: String, local: List<RoadCondition>, nowMs: Long, maxStored: Int = RoadConditionStore.MAX_STORED): ImportParse {
        if (text.length > MAX_FILE_CHARS) return ImportParse.Failed(ImportProblem.NotReportsFile)
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return ImportParse.Failed(ImportProblem.NotReportsFile)
        if (root["format"]?.let { (it as? JsonPrimitive)?.contentOrNull } != RoadConditionStore.FORMAT) {
            return ImportParse.Failed(ImportProblem.NotReportsFile)
        }
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: return ImportParse.Failed(ImportProblem.NotReportsFile)
        if (version > RoadConditionStore.CURRENT_VERSION) return ImportParse.Failed(ImportProblem.NewerFormat(version))
        if (version < 0) return ImportParse.Failed(ImportProblem.NotReportsFile)
        val entries = (RoadConditionStore.upgrade(root, version)["conditions"] as? JsonArray)
            ?: return ImportParse.Failed(ImportProblem.NotReportsFile)
        val exportedAt = (root["exportedAt"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

        val localIds = local.mapTo(HashSet()) { it.id }
        val localLive = RoadCondition.liveAt(local, nowMs)
        val accepted = ArrayList<RoadCondition>()
        val acceptedIds = HashSet<String>()
        var duplicates = 0
        var expired = 0
        var unreadable = 0
        for (entry in entries) {
            val c = parse(entry)?.takeIf(::valid)
            if (c == null) { unreadable++; continue }
            if (!c.isLive(nowMs)) { expired++; continue }
            if (c.id in localIds || c.id in acceptedIds || isNearDuplicate(c, localLive) || isNearDuplicate(c, accepted)) { duplicates++; continue }
            acceptedIds += c.id
            accepted += imported(c, nowMs)
        }
        // The cap: finished reports on the phone make room first, as in the normal housekeeping.
        val finished = local.count { !it.isLive(nowMs) }
        val room = (maxStored - local.size + finished).coerceAtLeast(0)
        val toAdd = accepted.take(room)
        return ImportParse.Ready(
            ImportPreview(
                exportedAt = exportedAt,
                total = entries.size,
                toAdd = toAdd,
                duplicates = duplicates,
                expired = expired,
                unreadable = unreadable,
                overCap = accepted.size - toAdd.size,
            ),
        )
    }

    private fun parse(entry: kotlinx.serialization.json.JsonElement): RoadCondition? =
        runCatching { json.decodeFromJsonElement(RoadCondition.serializer(), entry as? JsonObject ?: return null) }.getOrNull()

    /** A report with a real kind, a usable id and a position on Earth. */
    private fun valid(c: RoadCondition): Boolean =
        c.id.isNotBlank() && c.id.length <= MAX_ID &&
            c.category != ConditionCategory.UNSPECIFIED &&
            c.lat.isFinite() && c.lon.isFinite() && c.lat in -90.0..90.0 && c.lon in -180.0..180.0 &&
            (c.headingDeg == null || c.headingDeg.isFinite()) &&
            c.expiresAt > c.createdAt

    /**
     * What gets stored: source IMPORTED (confidence [RoadCondition.BASE_IMPORTED]), no author, no
     * reviews (so it never counts as a confirmation), ACTIVE. The expiry is kept as written but can
     * never be longer than a fresh report of that kind would get, and times are not in the future.
     */
    private fun imported(c: RoadCondition, nowMs: Long) = c.copy(
        source = ConditionSource.IMPORTED,
        status = ConditionStatus.ACTIVE,
        authorId = null,
        reviews = emptyList(),
        closedAt = null,
        headingDeg = c.headingDeg?.let { ((it % 360.0) + 360.0) % 360.0 },
        note = c.note?.trim()?.take(RoadCondition.MAX_NOTE)?.ifBlank { null },
        createdAt = minOf(c.createdAt, nowMs),
        expiresAt = minOf(c.expiresAt, nowMs + c.category.defaultExpiryDays * RoadCondition.MS_PER_DAY),
    )

    /** Same kind of report within [NEAR_M] of one of [others], and their headings are compatible. */
    internal fun isNearDuplicate(c: RoadCondition, others: List<RoadCondition>): Boolean =
        others.any { o ->
            o.category == c.category && headingsCompatible(o.headingDeg, c.headingDeg) &&
                kotlin.math.abs(o.lat - c.lat) < 0.001 &&
                distanceKm(LatLon(o.lat, o.lon), LatLon(c.lat, c.lon)) * 1000.0 <= NEAR_M
        }

    /** Either one has no direction (both ways), or they are within the tolerance used to match reports to a route. */
    internal fun headingsCompatible(a: Double?, b: Double?): Boolean =
        a == null || b == null || RoadNotesAlong.angleDiff(a, b) <= RoadConditionsAlong.DIRECTION_TOLERANCE_DEG
}
