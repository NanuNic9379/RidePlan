package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoadConditionExchangeTest {
    private val day = RoadCondition.MS_PER_DAY
    private val now = 1_800_000_000_000L

    private fun cond(
        id: String,
        category: ConditionCategory = ConditionCategory.POTHOLE,
        lat: Double = 46.0,
        lon: Double = 10.0,
        heading: Double? = 90.0,
        created: Long = now - day,
        expires: Long = now + 30 * day,
        source: ConditionSource = ConditionSource.MANUAL,
        status: ConditionStatus = ConditionStatus.ACTIVE,
    ) = RoadCondition(id, category, ConditionSeverity.HIGH, lat, lon, heading, created, expires, source, status, authorId = "me", note = "near my home", reviews = listOf(ConditionReview("bob", true, now)))

    private fun fileOf(vararg c: RoadCondition, version: Int = 1) =
        RoadConditionStore.encode(RoadConditionFile(version = version, exportedAt = now, conditions = c.toList()))

    private fun preview(text: String, local: List<RoadCondition> = emptyList(), max: Int = RoadConditionStore.MAX_STORED): ImportPreview =
        assertIs<ImportParse.Ready>(RoadConditionExchange.preview(text, local, now, max)).preview

    // ---- export ----

    @Test
    fun defaultExportIsLiveReportsTheRiderMade() {
        val all = listOf(
            cond("live"),
            cond("resolved", status = ConditionStatus.RESOLVED),
            cond("expired", expires = now - 1),
            cond("imported", source = ConditionSource.IMPORTED),
            RoadCondition.pending("p", 46.0, 10.0, null, now, "me"),
        )
        assertEquals(listOf("live"), RoadConditionExchange.select(all, ExportOptions(), now, emptyList()).map { it.id })
    }

    @Test
    fun finishedAndImportedAreOptIn() {
        val all = listOf(
            cond("live"), cond("resolved", status = ConditionStatus.RESOLVED), cond("expired", expires = now - 1),
            cond("imported", source = ConditionSource.IMPORTED),
            cond("importedOld", source = ConditionSource.IMPORTED, status = ConditionStatus.RESOLVED),
        )
        assertEquals(setOf("live", "resolved", "expired"), RoadConditionExchange.select(all, ExportOptions(includeFinished = true), now, emptyList()).map { it.id }.toSet())
        assertEquals(setOf("live", "imported"), RoadConditionExchange.select(all, ExportOptions(includeImported = true), now, emptyList()).map { it.id }.toSet())
        assertEquals(5, RoadConditionExchange.select(all, ExportOptions(true, true), now, emptyList()).size)
    }

    @Test
    fun pendingReportsNeverGoOut() {
        val pending = RoadCondition.pending("p", 46.0, 10.0, null, now, "me")
        assertTrue(RoadConditionExchange.select(listOf(pending), ExportOptions(true, true, true), now, emptyList()).isEmpty())
    }

    @Test
    fun exportRemovesRiderIdAndReviewsAlways() {
        val file = RoadConditionExchange.export(listOf(cond("a")), ExportOptions(includeNotes = true), now, emptyList())
        val c = RoadConditionStore.decode(file.text).conditions.single()
        assertNull(c.authorId)
        assertTrue(c.reviews.isEmpty())
        assertFalse(file.text.contains("\"me\""))
        assertFalse(file.text.contains("bob"))
    }

    @Test
    fun notesAreLeftOutUnlessAsked() {
        val without = RoadConditionExchange.export(listOf(cond("a")), ExportOptions(), now, emptyList())
        assertFalse(without.text.contains("near my home"))
        assertNull(RoadConditionStore.decode(without.text).conditions.single().note)
        val with = RoadConditionExchange.export(listOf(cond("a")), ExportOptions(includeNotes = true), now, emptyList())
        assertEquals("near my home", RoadConditionStore.decode(with.text).conditions.single().note)
    }

    @Test
    fun exportKeepsExactPositionsAndCarriesTheMarker() {
        val file = RoadConditionExchange.export(listOf(cond("a", lat = 44.12345, lon = 9.54321)), ExportOptions(), now, emptyList())
        val c = RoadConditionStore.decode(file.text).conditions.single()
        assertEquals(44.12345, c.lat)
        assertEquals(9.54321, c.lon)
        assertTrue(file.text.contains("\"format\":\"rideplan.road-conditions\""))
        assertEquals(1, RoadConditionStore.decode(file.text).version)
        assertEquals(now, RoadConditionStore.decode(file.text).exportedAt)
    }

    @Test
    fun exportFileNameAndSize() {
        val file = RoadConditionExchange.export(listOf(cond("a"), cond("b", lon = 11.0)), ExportOptions(), now, emptyList())
        assertEquals("road-reports-2027-01-15.json", file.name)
        assertEquals(2, file.count)
        assertEquals(file.text.encodeToByteArray().size, file.bytes)
    }

    @Test
    fun emptyExportHasNoReports() {
        val file = RoadConditionExchange.export(listOf(cond("old", expires = now - 1)), ExportOptions(), now, emptyList())
        assertEquals(0, file.count)
    }

    // ---- import ----

    @Test
    fun exportThenImportOnAnotherPhoneAddsEverything() {
        val text = RoadConditionExchange.export(listOf(cond("a"), cond("b", lon = 11.0, category = ConditionCategory.OIL_WET)), ExportOptions(), now, emptyList()).text
        val p = preview(text)
        assertEquals(2, p.added)
        assertEquals(2, p.total)
        assertEquals(now, p.exportedAt)
        assertTrue(p.toAdd.all { it.source == ConditionSource.IMPORTED && it.authorId == null && it.reviews.isEmpty() && it.status == ConditionStatus.ACTIVE })
    }

    @Test
    fun importedReportsStartAtBaseImportedAndNeverCountAsConfirmation() {
        val p = preview(fileOf(cond("a").copy(status = ConditionStatus.CONFIRMED)))
        val c = p.toAdd.single()
        assertEquals(RoadCondition.BASE_IMPORTED, c.confidence)
        assertEquals(0, c.confirmations)
        assertEquals(0, c.disputes)
        assertEquals(ConditionStatus.ACTIVE, c.status)
    }

    @Test
    fun importingYourOwnFileAgainChangesNothing() {
        val mine = cond("a")
        val text = RoadConditionExchange.export(listOf(mine), ExportOptions(), now, emptyList()).text
        val p = preview(text, local = listOf(mine))
        assertEquals(0, p.added)
        assertEquals(1, p.duplicates)
    }

    @Test
    fun sameIdIsADuplicateEvenWhenFinishedOnThePhone() {
        val p = preview(fileOf(cond("a")), local = listOf(cond("a", status = ConditionStatus.RESOLVED)))
        assertEquals(0, p.added)
        assertEquals(1, p.duplicates)
    }

    @Test
    fun sameCategoryWithin30mWithCompatibleHeadingIsADuplicate() {
        // 0.0002 degrees of latitude is about 22 m.
        val local = listOf(cond("local"))
        val p = preview(fileOf(cond("other", lat = 46.0002, heading = 100.0)), local)
        assertEquals(0, p.added)
        assertEquals(1, p.duplicates)
    }

    @Test
    fun farOrOtherCategoryIsNotADuplicate() {
        val local = listOf(cond("local"))
        // 0.0004 degrees is about 44 m.
        assertEquals(1, preview(fileOf(cond("far", lat = 46.0004)), local).added)
        assertEquals(1, preview(fileOf(cond("oil", category = ConditionCategory.OIL_WET)), local).added)
    }

    @Test
    fun oppositeHeadingIsNotADuplicate() {
        val local = listOf(cond("local", heading = 90.0))
        assertEquals(1, preview(fileOf(cond("back", heading = 270.0)), local).added)
        // Within the tolerance used for routes.
        assertEquals(0, preview(fileOf(cond("near", heading = 90.0 + RoadConditionsAlong.DIRECTION_TOLERANCE_DEG)), local).added)
        assertEquals(1, preview(fileOf(cond("beyond", heading = 90.0 + RoadConditionsAlong.DIRECTION_TOLERANCE_DEG + 1)), local).added)
    }

    @Test
    fun noHeadingMatchesBothWays() {
        val local = listOf(cond("local", heading = null))
        assertEquals(0, preview(fileOf(cond("x", heading = 270.0)), local).added)
        assertEquals(0, preview(fileOf(cond("y", heading = null)), listOf(cond("l2", heading = 10.0))).added)
    }

    @Test
    fun headingWrapsAroundNorth() {
        val local = listOf(cond("local", heading = 350.0))
        assertEquals(0, preview(fileOf(cond("x", heading = 10.0)), local).added)
    }

    @Test
    fun duplicatesInsideTheFileAreSkippedToo() {
        val p = preview(fileOf(cond("a"), cond("a", lon = 12.0), cond("b", lat = 46.0001)))
        assertEquals(1, p.added)
        assertEquals(2, p.duplicates)
    }

    @Test
    fun aFinishedLocalReportDoesNotBlockANewOneNearby() {
        val local = listOf(cond("old", status = ConditionStatus.RESOLVED))
        assertEquals(1, preview(fileOf(cond("new", lat = 46.0001)), local).added)
    }

    @Test
    fun expiredAndFinishedAreSkippedAndCounted() {
        val p = preview(
            fileOf(
                cond("late", expires = now - 1),
                cond("exact", lon = 10.1, expires = now),
                cond("res", lon = 10.2, status = ConditionStatus.RESOLVED),
                cond("exp", lon = 10.3, status = ConditionStatus.EXPIRED),
                cond("ok", lon = 10.4),
            ),
        )
        assertEquals(1, p.added)
        assertEquals(4, p.expired)
        assertEquals(5, p.total)
    }

    @Test
    fun expiryIsKeptAsWrittenAndNeverRenewed() {
        val e = now + 2 * day
        assertEquals(e, preview(fileOf(cond("a", expires = e))).toAdd.single().expiresAt)
    }

    @Test
    fun expiryCannotOutlastWhatAFreshReportGets() {
        val c = preview(fileOf(cond("a", category = ConditionCategory.OIL_WET, expires = now + 4000 * day))).toAdd.single()
        assertEquals(now + ConditionCategory.OIL_WET.defaultExpiryDays * day, c.expiresAt)
    }

    @Test
    fun futureCreationTimeIsClamped() {
        val c = preview(fileOf(cond("a", created = now + 10 * day, expires = now + 20 * day))).toAdd.single()
        assertEquals(now, c.createdAt)
    }

    @Test
    fun badEntriesAreCountedAndTheRestStillImports() {
        val good = cond("good")
        val text = fileOf(good).replace("\"conditions\":[", """"conditions":[
            {"id":"bad-lat","category":"POTHOLE","severity":"LOW","lat":95.0,"lon":10.0,"createdAt":1,"expiresAt":${now + day}},
            {"id":"bad-cat","category":"VOLCANO","severity":"LOW","lat":45.0,"lon":10.0,"createdAt":1,"expiresAt":${now + day}},
            {"category":"POTHOLE"},
            "text",
            42,
            {"id":"","category":"POTHOLE","severity":"LOW","lat":45.0,"lon":10.0,"createdAt":1,"expiresAt":${now + day}},
            {"id":"unspec","category":"UNSPECIFIED","severity":"LOW","lat":45.0,"lon":10.0,"createdAt":1,"expiresAt":${now + day}},
            {"id":"backwards","category":"POTHOLE","severity":"LOW","lat":45.0,"lon":10.0,"createdAt":${now + day},"expiresAt":1},
            """.trimIndent())
        val p = preview(text)
        assertEquals(1, p.added)
        assertEquals(8, p.unreadable)
        assertEquals(9, p.total)
    }

    @Test
    fun noteIsTrimmedAndLimited() {
        val long = cond("a").copy(note = "x".repeat(1000))
        assertEquals(RoadCondition.MAX_NOTE, preview(fileOf(long)).toAdd.single().note!!.length)
        assertNull(preview(fileOf(cond("b").copy(note = "   "))).toAdd.single().note)
    }

    @Test
    fun headingIsNormalised() {
        assertEquals(350.0, preview(fileOf(cond("a", heading = -10.0))).toAdd.single().headingDeg)
    }

    // ---- not a reports file ----

    @Test
    fun notJsonIsNotAReportsFile() {
        assertEquals(ImportParse.Failed(ImportProblem.NotReportsFile), RoadConditionExchange.preview("hello", emptyList(), now))
        assertEquals(ImportParse.Failed(ImportProblem.NotReportsFile), RoadConditionExchange.preview("", emptyList(), now))
        assertEquals(ImportParse.Failed(ImportProblem.NotReportsFile), RoadConditionExchange.preview("[1,2]", emptyList(), now))
    }

    @Test
    fun otherJsonWithoutTheMarkerIsRejected() {
        val backup = """{"version":1,"conditions":[]}"""
        assertEquals(ImportParse.Failed(ImportProblem.NotReportsFile), RoadConditionExchange.preview(backup, emptyList(), now))
        val other = """{"format":"something.else","version":1,"conditions":[]}"""
        assertEquals(ImportParse.Failed(ImportProblem.NotReportsFile), RoadConditionExchange.preview(other, emptyList(), now))
    }

    @Test
    fun missingVersionOrConditionsIsRejected() {
        assertEquals(ImportParse.Failed(ImportProblem.NotReportsFile), RoadConditionExchange.preview("""{"format":"rideplan.road-conditions","conditions":[]}""", emptyList(), now))
        assertEquals(ImportParse.Failed(ImportProblem.NotReportsFile), RoadConditionExchange.preview("""{"format":"rideplan.road-conditions","version":1}""", emptyList(), now))
    }

    @Test
    fun tooBigFileIsRejected() {
        val big = " ".repeat(RoadConditionExchange.MAX_FILE_CHARS + 1)
        assertEquals(ImportParse.Failed(ImportProblem.NotReportsFile), RoadConditionExchange.preview(big, emptyList(), now))
    }

    @Test
    fun newerFormatIsRefusedWithItsVersion() {
        val text = """{"format":"rideplan.road-conditions","version":2,"conditions":[]}"""
        assertEquals(ImportParse.Failed(ImportProblem.NewerFormat(2)), RoadConditionExchange.preview(text, emptyList(), now))
    }

    @Test
    fun emptyFileIsReadyWithNothingToAdd() {
        val p = preview(fileOf())
        assertEquals(0, p.total)
        assertEquals(0, p.added)
    }

    // ---- cap ----

    @Test
    fun importStopsAtTheCap() {
        val local = (1..3).map { cond("l$it", lon = 20.0 + it) }
        val items = (1..5).map { cond("n$it", lon = 30.0 + it) }
        val p = preview(fileOf(*items.toTypedArray()), local, max = 5)
        assertEquals(2, p.added)
        assertEquals(3, p.overCap)
    }

    @Test
    fun finishedReportsOnThePhoneMakeRoom() {
        val local = listOf(cond("a", lon = 21.0), cond("done1", lon = 22.0, status = ConditionStatus.RESOLVED), cond("done2", lon = 23.0, status = ConditionStatus.EXPIRED))
        val items = (1..4).map { cond("n$it", lon = 30.0 + it) }
        val p = preview(fileOf(*items.toTypedArray()), local, max = 3)
        assertEquals(2, p.added)
        assertEquals(2, p.overCap)
    }

    @Test
    fun storeNeverGoesOverTheCap() {
        var file: String? = null
        val store = RoadConditionStore(read = { file }, write = { file = it }, now = { now })
        val max = RoadConditionStore.MAX_STORED
        val live = (0 until max - 2).map { cond("l$it", lon = 1.0 + it * 0.001) }
        val done1 = cond("done1", lon = 50.0, status = ConditionStatus.RESOLVED).copy(closedAt = now - 10 * day)
        val done2 = cond("done2", lon = 51.0, status = ConditionStatus.RESOLVED).copy(closedAt = now - 1 * day)
        store.addAll(live + done1 + done2)
        assertEquals(max, store.conditions.size)
        val fresh = (1..3).map { cond("n$it", lon = 60.0 + it) }
        val placed = store.addWithinCap(fresh)
        assertEquals(max, store.conditions.size)
        // Two finished ones made room for two; the third did not fit.
        assertEquals(2, placed.added.size)
        assertEquals(listOf("done1", "done2"), placed.evicted.map { it.id })
        assertTrue(store.conditions.any { it.id == "n2" })
        assertFalse(store.conditions.any { it.id == "n3" })
    }

    @Test
    fun storeLeavesOutWhatDoesNotFitWhenNothingIsFinished() {
        var file: String? = null
        val store = RoadConditionStore(read = { file }, write = { file = it }, now = { now })
        val max = RoadConditionStore.MAX_STORED
        store.addAll((0 until max - 1).map { cond("l$it", lon = 1.0 + it * 0.001) })
        val placed = store.addWithinCap((1..3).map { cond("n$it", lon = 60.0 + it) })
        assertEquals(1, placed.added.size)
        assertEquals(max, store.conditions.size)
    }

    // ---- reporter ----

    private fun reporter(initial: List<RoadCondition> = emptyList()): Pair<RoadConditionReporter, RoadConditionStore> {
        var file: String? = null
        val store = RoadConditionStore(read = { file }, write = { file = it }, now = { now })
        store.addAll(initial)
        var n = 0
        return RoadConditionReporter(store, { "me" }, { now }, { "id${n++}" }) to store
    }

    @Test
    fun reporterCountsLiveFinishedAndImported() {
        val (r, _) = reporter(listOf(cond("a"), cond("b", lon = 11.0, source = ConditionSource.IMPORTED), cond("c", lon = 12.0, status = ConditionStatus.RESOLVED)))
        assertEquals(RoadReportCounts(total = 3, live = 2, finished = 1, imported = 1), r.counts())
    }

    @Test
    fun importThenUndoRestoresThePhone() {
        val (r, store) = reporter(listOf(cond("mine")))
        val before = store.conditions
        val p = (r.previewImport(fileOf(cond("x", lon = 12.0), cond("y", lon = 13.0))) as ImportParse.Ready).preview
        val receipt = r.importReports(p)
        assertEquals(2, receipt.added.size)
        assertEquals(3, store.conditions.size)
        r.undoImport(receipt)
        assertEquals(before, store.conditions)
    }

    @Test
    fun importedReportsAreNotConfirmationsOfLocalOnes() {
        val mine = cond("mine")
        val (r, store) = reporter(listOf(mine))
        val p = (r.previewImport(fileOf(cond("other", lat = 46.0001))) as ImportParse.Ready).preview
        assertEquals(1, p.duplicates)
        r.importReports(p)
        // A near duplicate is skipped: it neither confirms nor changes the local report.
        assertEquals(listOf(mine), store.conditions)
    }

    @Test
    fun reporterExportCountMatchesTheFile() {
        val (r, _) = reporter(listOf(cond("a"), cond("b", lon = 11.0, source = ConditionSource.IMPORTED)))
        assertEquals(1, r.exportCount(ExportOptions()))
        assertEquals(2, r.exportCount(ExportOptions(includeImported = true)))
        assertEquals(1, r.exportFile(ExportOptions()).count)
    }

    @Test
    fun localStoreFileCarriesTheMarkerAndStillReadsOldFiles() {
        var file: String? = null
        val store = RoadConditionStore(read = { file }, write = { file = it }, now = { now })
        store.add(cond("a"))
        assertTrue(file!!.contains("rideplan.road-conditions"))
        val old = """{"version":1,"conditions":[]}"""
        assertEquals(emptyList(), RoadConditionStore.decode(old).conditions)
    }
}
