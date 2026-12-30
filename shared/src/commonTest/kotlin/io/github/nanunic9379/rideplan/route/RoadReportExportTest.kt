package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.PrivateZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The road report export file (#739): its shape, its name, the empty file and what never goes in. */
class RoadReportExportTest {
    private val day = 86_400_000L
    private val now = 20_000L * day + 12 * 3_600_000L // 2024-10-04 12:00 UTC: the same day in most of the world

    private fun cond(
        id: String,
        lat: Double = 45.0,
        lon: Double = 9.0,
        created: Long = now - day,
        expires: Long = now + 30 * day,
        status: ConditionStatus = ConditionStatus.ACTIVE,
        source: ConditionSource = ConditionSource.MANUAL,
        note: String? = "buca vicino a casa",
    ) = RoadCondition(
        id, ConditionCategory.POTHOLE, ConditionSeverity.HIGH, lat, lon, 90.0, created, expires, source, status,
        authorId = "rider-1", note = note, reviews = listOf(ConditionReview("bob", true, now)),
    )

    private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    // --- content shape ---

    @Test
    fun theFileIsOneVersionedObjectWithAMarkerAndTheReports() {
        val file = RoadConditionExchange.export(listOf(cond("a"), cond("b", lon = 9.5)), ExportOptions(), now)
        val root = parse(file.text)
        assertEquals(RoadConditionStore.FORMAT, root["format"]?.jsonPrimitive?.content)
        assertEquals(RoadConditionStore.CURRENT_VERSION, root["version"]?.jsonPrimitive?.content?.toInt())
        assertEquals(now, root["exportedAt"]?.jsonPrimitive?.content?.toLong())
        assertEquals(2, root["conditions"]?.jsonArray?.size)
    }

    @Test
    fun noRiderIdNoReviewsAndNoNotesByDefaultAnywhereInTheText() {
        val file = RoadConditionExchange.export(listOf(cond("a")), ExportOptions(), now)
        assertTrue("rider-1" !in file.text, file.text)
        assertTrue("bob" !in file.text, file.text)
        assertTrue("casa" !in file.text, file.text)
        val c = parse(file.text)["conditions"]!!.jsonArray.single().jsonObject
        assertTrue(c["authorId"] == null || c["authorId"] is JsonNull)
        assertTrue(c["reviews"] == null || c["reviews"]!!.jsonArray.isEmpty())
        assertTrue(c["note"] == null || c["note"] is JsonNull)
    }

    @Test
    fun theNoteGoesOutOnlyWhenAsked() {
        val file = RoadConditionExchange.export(listOf(cond("a")), ExportOptions(includeNotes = true), now)
        assertEquals("buca vicino a casa", parse(file.text)["conditions"]!!.jsonArray.single().jsonObject["note"]?.jsonPrimitive?.content)
        assertTrue("rider-1" !in file.text)
    }

    @Test
    fun reportsComeOldestFirstWhateverTheStoreOrder() {
        val file = RoadConditionExchange.export(
            listOf(cond("new", created = now - day), cond("old", created = now - 5 * day), cond("mid", created = now - 3 * day)),
            ExportOptions(), now,
        )
        assertEquals(listOf("old", "mid", "new"), RoadConditionStore.decode(file.text).conditions.map { it.id })
    }

    @Test
    fun theByteCountIsTheUtf8SizeNotTheCharacterCount() {
        val file = RoadConditionExchange.export(listOf(cond("a", note = "buca – città")), ExportOptions(includeNotes = true), now)
        assertEquals(file.text.encodeToByteArray().size, file.bytes)
        assertTrue(file.bytes > file.text.length)
    }

    @Test
    fun exportingTwiceGivesTheSameText() {
        val all = listOf(cond("a"), cond("b", lon = 9.5))
        assertEquals(RoadConditionExchange.export(all, ExportOptions(), now).text, RoadConditionExchange.export(all, ExportOptions(), now).text)
    }

    // --- the file name ---

    @Test
    fun theNameIsTheDayOnThePhonesClockWithTwoDigitsEverywhere() {
        assertEquals("road-reports-1970-01-01.json", RoadConditionExchange.fileName(0) { 0 })
        assertEquals("road-reports-2024-10-04.json", RoadConditionExchange.fileName(now) { 0 })
        assertEquals("road-reports-2026-03-05.json", RoadConditionExchange.fileName(20_517L * day + 23 * 3_600_000L + 59 * 60_000L) { 0 })
        // The last millisecond of a day and the first of the next.
        assertEquals("road-reports-2024-02-29.json", RoadConditionExchange.fileName(19_782L * day + day - 1) { 0 })
        assertEquals("road-reports-2024-03-01.json", RoadConditionExchange.fileName(19_783L * day) { 0 })
        // One hour past midnight UTC: still the evening before in Los Angeles.
        assertEquals("road-reports-2024-10-03.json", RoadConditionExchange.fileName(20_000L * day + 3_600_000L) { -7 * 60 })
    }

    @Test
    fun theNameHoldsOnlyCharactersEveryFileSystemAndShareTargetAccepts() {
        val safe = Regex("""road-reports-\d{4}-\d{2}-\d{2}\.json""")
        for (t in listOf(0L, 1L, -1L, now, 4_102_444_800_000L, 253_402_300_799_000L)) {
            val name = RoadConditionExchange.fileName(t) { 0 }
            assertTrue(safe.matches(name), name)
            assertTrue(name.none { it in "\\/:*?\"<>| " || it.isISOControl() }, name)
        }
    }

    // --- empty export ---

    @Test
    fun anEmptyStoreGivesAValidFileWithNoReportsThatReadsBackAsEmpty() {
        val file = RoadConditionExchange.export(emptyList(), ExportOptions(true, true, true), now)
        assertEquals(0, file.count)
        val root = parse(file.text)
        assertIs<JsonArray>(root["conditions"] ?: JsonArray(emptyList()))
        assertEquals(emptyList(), RoadConditionStore.decode(file.text).conditions)
        val back = RoadConditionExchange.preview(file.text, emptyList(), now)
        assertEquals(0, assertIs<ImportParse.Ready>(back).preview.total)
    }

    @Test
    fun whenNothingIsSelectedTheFileIsStillNamedAndMarked() {
        val file = RoadConditionExchange.export(listOf(cond("old", expires = now - 1)), ExportOptions(), now)
        assertEquals(0, file.count)
        assertEquals("road-reports-2024-10-04.json", file.name)
        assertEquals(RoadConditionStore.FORMAT, parse(file.text)["format"]?.jsonPrimitive?.content)
    }

    // --- pending reports ---

    @Test
    fun aPendingReportIsExcludedWithEveryOptionOnAndInAMixedFile() {
        val pending = RoadCondition.pending("p", 45.1, 9.1, null, now, "rider-1")
        val all = listOf(cond("a"), pending, cond("b", lon = 9.5))
        val everything = ExportOptions(includeFinished = true, includeImported = true, includeNotes = true)
        val file = RoadConditionExchange.export(all, everything, now)
        assertEquals(listOf("a", "b"), RoadConditionStore.decode(file.text).conditions.map { it.id }.sorted())
        assertEquals(2, file.count)
        assertTrue("\"p\"" !in file.text)
        assertEquals(2, RoadConditionExchange.select(all, everything, now).size)
    }

    @Test
    fun aPendingReportThatWasFinishedLaterIsExported() {
        val pending = RoadCondition.pending("p", 45.1, 9.1, null, now - 1000, "rider-1")
        val done = pending.complete(ConditionCategory.POTHOLE, ConditionSeverity.LOW, now)
        assertTrue(done != null && done.status != ConditionStatus.PENDING)
        assertEquals(listOf("p"), RoadConditionExchange.select(listOf(done!!), ExportOptions(), now).map { it.id })
    }

    // --- private zones ---

    @Test
    fun aReportInsideAPrivateZoneNeverGoesOutAndOneOutsideDoes() {
        val zone = PrivateZone("h", "Home", 45.0, 9.0, 500)
        val home = cond("home", lat = 45.001, lon = 9.0)
        val far = cond("far", lat = 45.05, lon = 9.0)
        val file = RoadConditionExchange.export(listOf(home, far), ExportOptions(), now, listOf(zone))
        assertEquals(listOf("far"), RoadConditionStore.decode(file.text).conditions.map { it.id })
        assertNull(RoadConditionExchange.select(listOf(home), ExportOptions(), now, listOf(zone)).firstOrNull())
        // Without zones both go out: the rider chose none.
        assertEquals(2, RoadConditionExchange.export(listOf(home, far), ExportOptions(), now).count)
    }
}
