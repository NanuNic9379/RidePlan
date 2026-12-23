package io.github.nanunic9379.rideplan.route

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * The file of road conditions on the phone, and the file riders export (#739): a [format] marker
 * (so a random JSON file is rejected quickly), a [version] and the reports. [exportedAt] is only
 * set in an exported file. New fields always have a default.
 */
@Serializable
data class RoadConditionFile(
    val format: String = RoadConditionStore.FORMAT,
    val version: Int = RoadConditionStore.CURRENT_VERSION,
    val exportedAt: Long? = null,
    val conditions: List<RoadCondition> = emptyList(),
)

/**
 * Road conditions kept on the phone (#731), offline, no backend: a JSON file read and written by
 * the platform ([read]/[write], like [io.github.nanunic9379.rideplan.profile.ProfileStore]).
 * A corrupted file is set aside with [backup] and the store starts empty. A file from an older
 * schema goes through [migrate] and is written back once; one from a newer version is read as far
 * as it can be and left untouched on disk until the rider changes something.
 */
class RoadConditionStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val backup: (String) -> Unit = {},
    private val now: () -> Long,
) {
    var conditions: List<RoadCondition> = load()
        private set

    fun add(condition: RoadCondition) = change { list -> list.filter { it.id != condition.id } + condition }

    /** Adds several at once (one write); same ids replace. */
    fun addAll(items: List<RoadCondition>) = change { list -> list.filter { o -> items.none { it.id == o.id } } + items }

    /**
     * Adds imported reports (#739) without going over [MAX_STORED]: when there is no room the oldest
     * finished reports go first, then what does not fit is left out. Same ids replace. Returns what
     * was [Placed.added] and what had to be [Placed.evicted] (so an undo can put it back).
     */
    fun addWithinCap(items: List<RoadCondition>): Placed {
        val fresh = items.distinctBy { it.id }
        val replaced = conditions.filter { o -> fresh.any { it.id == o.id } }
        val kept = conditions.filter { o -> fresh.none { it.id == o.id } }
        val over = kept.size + fresh.size - MAX_STORED
        val t = now()
        val evicted = if (over > 0) kept.filter { !it.isLive(t) }.sortedBy { it.finishedAt ?: it.createdAt }.take(over) else emptyList()
        val room = MAX_STORED - (kept.size - evicted.size)
        val added = fresh.take(room.coerceAtLeast(0))
        if (added.isEmpty() && evicted.isEmpty()) return Placed(emptyList(), emptyList(), replaced)
        change { _ -> kept.filter { k -> evicted.none { it.id == k.id } } + added }
        return Placed(added, evicted, replaced)
    }

    /** What [addWithinCap] did. */
    data class Placed(val added: List<RoadCondition>, val evicted: List<RoadCondition>, val replaced: List<RoadCondition>)

    /** Applies [block] to the condition [id]; a null result or an unknown id changes nothing. Returns whether it changed. */
    fun update(id: String, block: (RoadCondition) -> RoadCondition?): Boolean {
        val old = conditions.firstOrNull { it.id == id } ?: return false
        val fresh = block(old) ?: return false
        if (fresh == old) return false
        change { list -> list.map { if (it.id == id) fresh else it } }
        return true
    }

    fun remove(id: String) = change { list -> list.filter { it.id != id } }

    /** Removes several at once (one write). */
    fun removeAll(ids: Set<String>) = change { list -> list.filter { it.id !in ids } }

    /** Live reports at the moment of the call. */
    fun live(): List<RoadCondition> = RoadCondition.liveAt(conditions, now())

    /**
     * Housekeeping: live reports past their expiry become EXPIRED; finished ones (resolved or
     * expired) are dropped [KEEP_FINISHED_DAYS] after they stopped being live; the newest
     * [MAX_STORED] are kept. Run it when the app starts.
     */
    fun prune() {
        val t = now()
        change { list ->
            list.map { it.expireIfDue(t) }
                .filter { c -> c.finishedAt?.let { t - it < KEEP_FINISHED_DAYS * RoadCondition.MS_PER_DAY } ?: true }
                .sortedByDescending { it.createdAt }
                .take(MAX_STORED)
        }
    }

    private fun change(block: (List<RoadCondition>) -> List<RoadCondition>) {
        val fresh = block(conditions)
        if (fresh == conditions) return
        conditions = fresh
        write(encode(RoadConditionFile(version = CURRENT_VERSION, conditions = fresh)))
    }

    private fun load(): List<RoadCondition> {
        val text = read()
        if (text.isNullOrBlank()) return emptyList()
        val parsed = runCatching { decode(text) }.getOrNull()
        if (parsed == null) {
            backup(text)
            return emptyList()
        }
        val onDisk = runCatching { json.parseToJsonElement(text).jsonObject["version"]?.toString()?.toIntOrNull() }.getOrNull() ?: 0
        if (onDisk in 0 until CURRENT_VERSION) write(encode(parsed))
        return parsed.conditions
    }

    companion object {
        const val CURRENT_VERSION = 1

        /** The marker every road-reports file carries (#739). */
        const val FORMAT = "rideplan.road-conditions"
        const val MAX_STORED = 2000
        const val KEEP_FINISHED_DAYS = 30

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun encode(file: RoadConditionFile): String = json.encodeToString(RoadConditionFile.serializer(), file)

        /** Reads a file of any version up to [CURRENT_VERSION] (a newer one as far as it is understood). */
        fun decode(text: String): RoadConditionFile {
            val obj = json.parseToJsonElement(text).jsonObject
            val from = obj["version"]?.toString()?.toIntOrNull() ?: 0
            val migrated = migrate(obj, from, CURRENT_VERSION, STEPS)
            return json.decodeFromJsonElement(RoadConditionFile.serializer(), migrated)
        }

        /**
         * Steps from version N to N+1, keyed by N. Version 0 is a file with no version (written
         * before the field existed, if any): the layout is the same, only the version is set.
         */
        private val STEPS: Map<Int, (JsonObject) -> JsonObject> = mapOf(
            0 to { o -> o },
        )

        /** An object of an older [from] version brought up to [CURRENT_VERSION] (a newer one is returned as it is). */
        internal fun upgrade(file: JsonObject, from: Int): JsonObject = migrate(file, from, CURRENT_VERSION, STEPS)

        /** Runs the [steps] from [from] up to [to], setting the version at the end; a newer file is returned as it is. */
        internal fun migrate(file: JsonObject, from: Int, to: Int, steps: Map<Int, (JsonObject) -> JsonObject>): JsonObject {
            if (from >= to) return file
            var o = file
            for (v in from until to) o = steps[v]?.invoke(o) ?: o
            return JsonObject(o + ("version" to JsonPrimitive(to)))
        }
    }
}
