package io.github.nanunic9379.rideplan.profile

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BikeHistoryTest {
    private val day = 86_400_000L
    private val t0 = 1_700_000_000_000L

    private fun rec(id: String, km: Int, at: Long, savedAt: Long? = null, by: DoneBy = DoneBy.SELF) =
        MaintenanceRecord(id, odometerKm = km, completedAt = at, doneBy = by, savedAt = savedAt)

    private fun check(id: String, km: Int?, at: Long, kind: OfficialCheckKind = OfficialCheckKind.INSPECTION) =
        OfficialCheck(id, kind, checkedAt = at, resultDate = at, km = km, source = "it-portale-revisioni")

    private fun bike(log: List<MaintenanceRecord> = emptyList(), checks: List<OfficialCheck> = emptyList(), odo: Int = 0) =
        Bike("b", "Bike", odometerKm = odo, maintenanceLog = log, officialChecks = checks)

    @Test
    fun odometerLowerThanAnEarlierEntry() {
        val facts = bikeFacts(bike(listOf(rec("a", 10_000, t0), rec("b", 9_000, t0 + 30 * day))), t0 + 31 * day)
        val f = facts.single() as HistoryFact.OdometerLower
        assertEquals(9_000, f.km)
        assertEquals(10_000, f.earlierKm)
        assertEquals(false, f.earlierOfficial)
    }

    @Test
    fun odometerLowerThanAnOfficialReading() {
        val facts = bikeFacts(bike(listOf(rec("a", 9_000, t0 + 60 * day)), listOf(check("c", 10_000, t0))), t0 + 61 * day)
        val f = facts.filterIsInstance<HistoryFact.OdometerLower>().single()
        assertTrue(f.earlierOfficial)
    }

    @Test
    fun risingOdometerHasNoFact() {
        assertTrue(bikeFacts(bike(listOf(rec("a", 1_000, t0), rec("b", 2_000, t0 + 10 * day))), t0 + 11 * day).isEmpty())
    }

    @Test
    fun gapNeedsMoreThanSixMonthsAndTwoThousandKm() {
        val long = 200 * day
        // Long and far: reported.
        val far = bikeFacts(bike(listOf(rec("a", 1_000, t0), rec("b", 3_500, t0 + long))), t0 + long + day)
        assertEquals(1, far.filterIsInstance<HistoryFact.Gap>().size)
        // Long but few km: nothing.
        assertTrue(bikeFacts(bike(listOf(rec("a", 1_000, t0), rec("b", 2_500, t0 + long))), t0 + long + day).isEmpty())
        // Far but short: nothing.
        assertTrue(bikeFacts(bike(listOf(rec("a", 1_000, t0), rec("b", 4_000, t0 + 100 * day))), t0 + 101 * day).isEmpty())
    }

    @Test
    fun gapAfterTheLastEntryCountsToTodayWithTheOdometer() {
        val facts = bikeFacts(bike(listOf(rec("a", 1_000, t0)), odo = 4_000), t0 + 250 * day)
        val gap = facts.filterIsInstance<HistoryFact.Gap>().single()
        assertEquals(3_000, gap.km)
        assertEquals(8, gap.months)
    }

    @Test
    fun inspectionKmFarFromTheLogbookOnTheSameDate() {
        val far = bikeFacts(bike(listOf(rec("a", 10_000, t0)), listOf(check("c", 11_000, t0 + 2 * day))), t0 + 3 * day)
        assertEquals(HistoryFact.InspectionKmFar(t0 + 2 * day, 11_000, 10_000), far.filterIsInstance<HistoryFact.InspectionKmFar>().single())
        val near = bikeFacts(bike(listOf(rec("a", 10_000, t0)), listOf(check("c", 10_300, t0 + 2 * day))), t0 + 3 * day)
        assertTrue(near.filterIsInstance<HistoryFact.InspectionKmFar>().isEmpty())
        // A logbook entry weeks away is not "the same date".
        val apart = bikeFacts(bike(listOf(rec("a", 10_000, t0)), listOf(check("c", 12_000, t0 + 40 * day))), t0 + 41 * day)
        assertTrue(apart.filterIsInstance<HistoryFact.InspectionKmFar>().isEmpty())
    }

    @Test
    fun savedLabels() {
        assertNull(rec("a", 1, t0).savedWhen())
        assertEquals(SavedWhen.SAME_DAY, rec("a", 1, t0, savedAt = t0 + 2 * day).savedWhen())
        assertEquals(SavedWhen.SAME_DAY, rec("a", 1, t0, savedAt = t0 + 3 * day).savedWhen())
        assertEquals(SavedWhen.LATER, rec("a", 1, t0, savedAt = t0 + 4 * day).savedWhen())
    }

    @Test
    fun historyMergesBothKindsNewestFirst() {
        val h = bike(listOf(rec("a", 1, t0), rec("b", 2, t0 + 20 * day)), listOf(check("c", 3, t0 + 10 * day))).history
        assertEquals(listOf(t0 + 20 * day, t0 + 10 * day, t0), h.map { it.at })
    }

    @Test
    fun historyIsOfferedOnlyWithAnEntry() {
        assertEquals(false, bike().hasHistory)
        assertTrue(bike(listOf(rec("a", 1, t0))).hasHistory)
        assertTrue(bike(checks = listOf(check("c", null, t0))).hasHistory)
    }

    @Test
    fun countryLookup() {
        assertEquals(setOf("IT", "GB", "FR", "NL", "BE", "ES"), OfficialSources.countries)
        assertEquals(4, OfficialSources.forCountry("it").size)
        assertEquals(OfficialSources.forCountry("GB"), OfficialSources.forCountry("UK"))
        assertTrue(OfficialSources.forCountry("DE").isEmpty())
        assertTrue(OfficialSources.forCountry(null).isEmpty())
        assertTrue(OfficialSources.countries.flatMap { OfficialSources.forCountry(it) }.all { it.url.startsWith("https://") })
        assertEquals("GB", Bike("b", "B", registeredIn = "GB").officialCountry("IT"))
        assertEquals("IT", Bike("b", "B").officialCountry("IT"))
    }

    @Test
    fun sourceIdsAreUnique() {
        val ids = OfficialSources.countries.flatMap { OfficialSources.forCountry(it) }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun anOldProfileStillLoadsWithEmptyDefaults() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"id":"b","name":"Old","maintenanceLog":[{"id":"r","odometerKm":5000,"completedAt":1000}]}"""
        val bike = json.decodeFromString(Bike.serializer(), old)
        assertEquals("", bike.plate)
        assertEquals("", bike.vin)
        assertNull(bike.registeredIn)
        assertTrue(bike.officialChecks.isEmpty())
        assertNull(bike.maintenanceLog.single().savedAt)
        assertTrue(AppSettings().bikeHistory)
        // And the new fields survive a round trip.
        val full = bike.copy(plate = "AB 1", registeredIn = "IT", officialChecks = listOf(check("c", 5, 1L)))
        assertEquals(full, json.decodeFromString(Bike.serializer(), json.encodeToString(Bike.serializer(), full)))
    }

    @Test
    fun withCheckReplacesTheSameId() {
        val b = bike().withCheck(check("c", 1, t0)).withCheck(check("c", 2, t0))
        assertEquals(2, b.officialChecks.single().km)
        assertTrue(b.withoutCheck("c").officialChecks.isEmpty())
        assertEquals(t0 + day, b.withCheck(check("d", 3, t0 + day)).lastCheck(OfficialCheckKind.INSPECTION)?.checkedAt)
    }
}
