package io.github.nanunic9379.rideplan.route

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoadConditionStoreTest {
    private val day = RoadCondition.MS_PER_DAY
    private val t0 = 1_700_000_000_000L
    private var clock = t0
    private var file: String? = null
    private val writes = ArrayList<String>()
    private val backups = ArrayList<String>()

    private fun store() = RoadConditionStore(read = { file }, write = { file = it; writes += it }, backup = { backups += it }, now = { clock })

    private fun cond(id: String, category: ConditionCategory = ConditionCategory.POTHOLE, created: Long = t0) =
        RoadCondition(id, category, ConditionSeverity.MEDIUM, 46.0, 10.0, 90.0, created, created + category.defaultExpiryDays * day, authorId = "me", note = "n")

    @Test
    fun emptyWhenNoFileAndNothingWritten() {
        assertTrue(store().conditions.isEmpty())
        assertTrue(writes.isEmpty())
    }

    @Test
    fun roundTripsThroughTheFile() {
        val s = store()
        val c = cond("a").review("bob", true, t0 + 10)
        s.add(c)
        s.add(RoadCondition.pending("p", 45.0, 11.0, null, t0, "me"))
        assertEquals(s.conditions, store().conditions)
        assertEquals(RoadConditionStore.CURRENT_VERSION, RoadConditionStore.decode(file!!).version)
    }

    @Test
    fun addWithSameIdReplaces() {
        val s = store()
        s.add(cond("a"))
        s.add(cond("a", ConditionCategory.OIL_WET))
        assertEquals(1, s.conditions.size)
        assertEquals(ConditionCategory.OIL_WET, s.conditions[0].category)
    }

    @Test
    fun updateAppliesChangeAndIgnoresNullOrUnknown() {
        val s = store()
        s.add(RoadCondition.pending("p", 45.0, 11.0, null, t0, "me"))
        assertTrue(s.update("p") { it.complete(ConditionCategory.OTHER, ConditionSeverity.LOW, t0) })
        assertEquals(ConditionStatus.ACTIVE, s.conditions[0].status)
        val n = writes.size
        assertFalse(s.update("p") { it.complete(ConditionCategory.OTHER, ConditionSeverity.LOW, t0) })
        assertFalse(s.update("zzz") { it })
        assertEquals(n, writes.size)
    }

    @Test
    fun removeDeletes() {
        val s = store()
        s.add(cond("a"))
        s.remove("a")
        assertTrue(store().conditions.isEmpty())
    }

    @Test
    fun liveHidesExpired() {
        val s = store()
        s.add(cond("oil", ConditionCategory.OIL_WET))
        s.add(cond("pot"))
        clock = t0 + 4 * day
        assertEquals(listOf("pot"), s.live().map { it.id })
    }

    @Test
    fun pruneExpiresThenDropsOldFinished() {
        val s = store()
        s.add(cond("oil", ConditionCategory.OIL_WET))
        s.add(cond("pot"))
        s.add(cond("fixed").resolve(t0 + day)!!)
        clock = t0 + 10 * day
        s.prune()
        assertEquals(ConditionStatus.EXPIRED, s.conditions.first { it.id == "oil" }.status)
        assertTrue(s.conditions.any { it.id == "fixed" })
        clock = t0 + 45 * day
        s.prune()
        assertEquals(listOf("pot"), s.conditions.map { it.id })
    }

    @Test
    fun pruneKeepsTheNewestWhenOverTheCap() {
        val s = store()
        s.addAll((0 until RoadConditionStore.MAX_STORED + 5).map { cond("c$it", created = t0 + it) })
        s.prune()
        assertEquals(RoadConditionStore.MAX_STORED, s.conditions.size)
        assertTrue(s.conditions.none { it.id == "c0" })
    }

    @Test
    fun corruptedFileIsBackedUpAndStartsEmpty() {
        file = "{ not json"
        assertTrue(store().conditions.isEmpty())
        assertEquals(listOf("{ not json"), backups)
    }

    @Test
    fun fileWithoutVersionIsMigratedAndWrittenBack() {
        file = """{"conditions":[{"id":"a","category":"POTHOLE","severity":"LOW","lat":46.0,"lon":10.0,"createdAt":1,"expiresAt":99}]}"""
        val s = store()
        assertEquals(1, s.conditions.size)
        assertEquals(ConditionStatus.ACTIVE, s.conditions[0].status)
        assertEquals(1, writes.size)
        assertEquals(RoadConditionStore.CURRENT_VERSION, RoadConditionStore.decode(file!!).version)
    }

    @Test
    fun newerFileIsReadWithUnknownFieldsIgnoredAndNotRewritten() {
        file = """{"version":99,"future":true,"conditions":[{"id":"a","category":"OIL_WET","severity":"HIGH","lat":1.0,"lon":2.0,"createdAt":1,"expiresAt":9,"newField":5}]}"""
        val s = store()
        assertEquals("a", s.conditions.single().id)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun migrationRunsEveryStepInOrder() {
        val steps = mapOf<Int, (JsonObject) -> JsonObject>(
            1 to { o -> JsonObject(o + ("a" to JsonPrimitive("1to2"))) },
            2 to { o -> JsonObject(o + ("b" to JsonPrimitive("${o["a"]!!.toString().trim('"')}+2to3"))) },
        )
        val out = RoadConditionStore.migrate(JsonObject(mapOf("version" to JsonPrimitive(1))), 1, 3, steps)
        assertEquals("\"1to2+2to3\"", out["b"].toString())
        assertEquals("3", out["version"].toString())
        val unchanged = JsonObject(mapOf("version" to JsonPrimitive(5)))
        assertEquals(unchanged, RoadConditionStore.migrate(unchanged, 5, 3, steps))
    }

    @Test
    fun serializationKeepsAllFields() {
        val c = cond("a").review("bob", false, t0 + 5).copy(closedAt = null, source = ConditionSource.IMPORTED)
        val back = RoadConditionStore.decode(RoadConditionStore.encode(RoadConditionFile(conditions = listOf(c)))).conditions.single()
        assertEquals(c, back)
        assertNull(back.closedAt)
    }
}
