package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.personal.NewBike
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The catalogue of models and the bike it makes (#1043). */
class BikeCatalogTest {
    private val now = 1_800_000_000_000L
    private val catalog = assertNotNull(BikeModelsFile.parse(MODELS))
    private val v7 = NewBike(make = "Moto Guzzi", model = "V7 Stone", year = 2012, odometer = "13300", last = NewBike.Last.AT, lastAt = "10000")

    @Test
    fun aFileWithAnImpossibleFigureLosesOnlyThatModel() {
        fun names(text: String) = BikeModelsFile.parse(text)?.models("Moto Guzzi")
        assertEquals(listOf("V7 Stone"), names(MODELS))
        val two = { bad: String -> MODELS.replace("\n]", ",\n" + V7.replace("V7 Stone", "V9").let(change(bad)) + "\n]") }
        assertEquals(listOf("V7 Stone", "V9"), names(two("")))
        for (bad in listOf(
            "\"cc\":744>\"cc\":7", "\"everyKm\":10000>\"everyKm\":10", "\"OIL\":1>\"OIL\":0", "\"OIL\":1>\"ROCKET\":1", "\"OIL\":1>\"CHAIN\":1",
            "\"2012-07\">\"July\"", "\"page\":42>\"page\":0", "[2012,2012]>[2012,2010]", "\"reserve\":4>\"reserve\":40", "\"SHAFT\",>\"WINGS\",",
            "\"km\":20000,\"months\":24>\"note\":1",
        )) assertEquals(listOf("V7 Stone"), names(two(bad)), bad)
        for (broken in listOf("", "[]", "{}", MODELS.dropLast(5), MODELS.replace("\"version\":1", "\"version\":2"), MODELS.replace("\"revision\":3", "\"revision\":0")))
            assertNull(BikeModelsFile.parse(broken), broken.take(40))
    }

    private fun change(what: String): (String) -> String = { entry ->
        if (what.isEmpty()) entry else what.split(">").let { (from, to) -> entry.replace(from, to).also { assertTrue(it != entry, what) } }
    }

    @Test
    fun theNewerListIsUsedUnlessUpdatesAreOff() {
        val newer = assertNotNull(BikeModelsFile.parse(MODELS.replace("\"revision\":3", "\"revision\":4")))
        assertEquals(newer, BikeModelsFile.newest(catalog, newer, auto = true))
        assertEquals(catalog, BikeModelsFile.newest(catalog, newer, auto = false))
        assertEquals(catalog, BikeModelsFile.newest(catalog, null, auto = true))
        // The app was updated after the last download.
        assertEquals(newer, BikeModelsFile.newest(newer, catalog, auto = true))
        val hour = 3_600_000L
        assertTrue(BikeModelsFile.isDue(now, null, null) && !BikeModelsFile.isDue(now, null, now - hour) && BikeModelsFile.isDue(now, null, now - 7 * hour))
        assertTrue(!BikeModelsFile.isDue(now, now - 6 * day, null) && BikeModelsFile.isDue(now, now - 8 * day, now - 8 * day))
    }

    @Test
    fun aManualWithNoDateIsKeptAndAWrongDateIsNot() {
        val undated = assertNotNull(BikeModelsFile.parse(MODELS.replace("\"edition\":\"2012-07\",", "")))
        assertNull(assertNotNull(undated.find("Moto Guzzi", "V7 Stone", 2012)?.limits).source.edition)
        val wrong = BikeModelsFile.parse(MODELS.replace("\"edition\":\"2012-07\"", "\"edition\":\"2012-13\""))
        assertNull(wrong?.find("Moto Guzzi", "V7 Stone", 2012))
    }

    @Test
    fun aSmallAndAnElectricModelAreWhatTheyAre() {
        val small = assertNotNull(BikeModelsFile.parse(MODELS.replace("\"cc\":744", "\"cc\":49"))).find("Moto Guzzi", "V7 Stone", 2012)
        assertTrue(small != null && small.moped && small.engine == Engine.UP_TO_150)
        val text = """{"version":1,"revision":3,"models":[{"make":"BMW","name":"CE 04","years":[2023,2027],"type":"SCOOTER","cc":0,"cylinders":0,"layout":"UNKNOWN","drive":"BELT","cooling":"ELECTRIC","everyKm":10000,"everyMonths":24,"jobs":{"BELT":1},"source":{"title":"CE 04","edition":"2023-06","page":213}}]}"""
        val electric = assertNotNull(BikeModelsFile.parse(text))
        val bike = NewBike("BMW", "CE 04", 2024).bike(electric, Units.KM, now)
        assertEquals(listOf<Any?>(Engine.ELECTRIC, FinalDrive.BELT, null, false), listOf(bike.engine, bike.finalDrive, bike.cylinders, bike.moped))
        assertTrue(bike.followedRules.none { it.task == MaintenanceTask.ENGINE_OIL || it.task == MaintenanceTask.COOLANT })
    }

    @Test
    fun aModelOfTheCatalogueFillsInTheBikeAndTheLimitsOfItsManual() {
        val bike = v7.bike(catalog, Units.KM, now)
        assertEquals(listOf<Any?>("V7 Stone", FinalDrive.SHAFT, Cooling.AIR, 2, 21.0, 13_300), listOf(bike.name, bike.finalDrive, bike.cooling, bike.cylinders, bike.tankLitres, bike.odometerKm))
        assertEquals(10_000 to 10_000, bike.serviceRule.everyKm to bike.serviceRule.lastKm)
        assertEquals(IntervalSource.MANUAL, bike.serviceRule.source)
        // At 20,000 km it is the second service: the jobs of every other one too.
        val next = bike.nextServiceJobs().map { it.job }
        assertTrue(next.containsAll(listOf(MaintenanceJob.OIL, MaintenanceJob.VALVES, MaintenanceJob.GEARBOX, MaintenanceJob.SHAFT, MaintenanceJob.FORK)))
        // Saving it changes nothing.
        val data = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0))
        val saved = data.saveBike(bike.copy(id = "b"), true).bikes.single()
        assertEquals(bike.serviceRule, saved.serviceRule)
        assertEquals(bike.maintenance.toSet(), saved.maintenance.toSet())
    }

    @Test
    fun aBikeWithManyKmDoesNotStartOverdue() {
        for (last in listOf(NewBike.Last.UNKNOWN, NewBike.Last.AT)) for (hand in listOf(null, NewBike.ByHand(finalDrive = FinalDrive.CHAIN, cooling = Cooling.LIQUID))) {
            val bike = v7.copy(year = if (hand == null) 2012 else null, byHand = hand, odometer = "45000", last = last, lastAt = "44000").bike(catalog, Units.KM, now)
            assertTrue(bike.reminderStatuses(now).none { it.level == ReminderLevel.DUE }, "$last $hand")
        }
        // Never serviced: that is due.
        assertTrue(v7.copy(last = NewBike.Last.NEVER).bike(catalog, Units.KM, now).reminderStatuses(now).any { it.level == ReminderLevel.DUE })
    }

    @Test
    fun whatIsSaidByHandCountsOnlyForABikeThatIsNotInTheList() {
        val hand = NewBike.ByHand(BikeType.CUSTOM, Engine.OVER_150, FinalDrive.CHAIN, Cooling.LIQUID)
        assertEquals(FinalDrive.SHAFT, v7.copy(byHand = hand).bike(catalog, Units.KM, now).finalDrive)
        // The make and the model are in the list, the year is not.
        val chain = v7.copy(year = null, byHand = hand).bike(catalog, Units.KM, now)
        assertNull(chain.serviceJobs)
        assertEquals("V7 Stone" to "Moto Guzzi", chain.name to chain.make)
        assertTrue(chain.followedRules.any { it.task == MaintenanceTask.CHAIN_LUBE } && chain.followedRules.none { it.source == IntervalSource.MANUAL })
    }

    @Test
    fun milesAreStoredAsKmAndTheLastServiceIsNeverAheadOfTheOdometer() {
        val bike = v7.copy(odometer = "1000", lastAt = "9000").bike(catalog, Units.MILES, now)
        assertEquals(1609, bike.odometerKm)
        assertEquals(1609, bike.serviceRule.lastKm)
    }

    private val day = 86_400_000L
    private val chain = v7.copy(year = null, byHand = NewBike.ByHand(finalDrive = FinalDrive.CHAIN), odometer = "45000")
    private fun Bike.rule(task: MaintenanceTask) = maintenance.first { it.task == task }
    private fun service(id: String, km: Int, at: Long) = MaintenanceRecord(id = id, odometerKm = km, completedAt = at, preset = MaintenancePreset.SERVICE)
    private fun data(bike: Bike) =
        ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), bikes = listOf(bike), defaultBikeId = bike.id)

    @Test
    fun aServiceNotDoneYetSaysNothingOfTheChainAndTheTires() {
        val bike = chain.copy(odometer = "5500", last = NewBike.Last.NEVER).bike(catalog, Units.KM, now)
        assertTrue(bike.reminderStatuses(now).none { it.level == ReminderLevel.DUE && it.rule.task in setOf(MaintenanceTask.CHAIN_LUBE, MaintenanceTask.CHAIN_TENSION, MaintenanceTask.TIRES) })
        assertNull(bike.serviceRule.lastKm)
        assertEquals(5_500, bike.rule(MaintenanceTask.CHAIN_LUBE).lastKm)
    }

    @Test
    fun theLastServiceToldWhenAddingSurvivesTheLogbook() {
        val bike = chain.copy(last = NewBike.Last.AT, lastAt = "44000").bike(catalog, Units.KM, now)
        assertEquals(44_000, bike.withRecord(service("x", 45_000, now + day)).withoutRecord("x").serviceRule.lastKm)
        assertEquals(44_000, bike.withRecord(service("old", 20_000, now - 900 * day)).serviceRule.lastKm)
        assertEquals(46_000, bike.withRecord(service("new", 46_000, now + day)).serviceRule.lastKm)
        // Not told: the real one is worth more than the day the bike was added.
        val unknown = chain.copy(last = NewBike.Last.UNKNOWN).bike(catalog, Units.KM, now)
        assertEquals(36_000, unknown.withRecord(service("real", 36_000, now - 90 * day)).serviceRule.lastKm)
    }

    @Test
    fun aBackupIsWorthMoreThanTheDayTheBikeWasAdded() {
        val old = Bike(id = "old", name = "V7 Stone", finalDrive = FinalDrive.CHAIN, odometerKm = 44_000, maintenance = defaultMaintenanceRules(FinalDrive.CHAIN, Cooling.UNKNOWN))
            .withRecord(service("s", 36_000, now - 90 * day))
        fun restored(added: NewBike) = data(added.bike(catalog, Units.KM, now).copy(id = "new")).merge(data(old)).first.bikes.single()
        val unknown = restored(chain.copy(last = NewBike.Last.UNKNOWN))
        assertEquals(36_000 to now - 90 * day, unknown.serviceRule.lastKm to unknown.serviceRule.lastAt)
        // Told, and later than the one of the backup.
        assertEquals(44_000, restored(chain.copy(last = NewBike.Last.AT, lastAt = "44000")).serviceRule.lastKm)
        // Told, but the backup has a later one.
        assertEquals(36_000, restored(chain.copy(last = NewBike.Last.AT, lastAt = "30000")).serviceRule.lastKm)
        assertEquals(36_000, restored(chain.copy(last = NewBike.Last.NEVER)).serviceRule.lastKm)
    }

    @Test
    fun theLastServiceMustFitTheDistanceOfTheBike() {
        val at = NewBike(last = NewBike.Last.AT)
        assertEquals(
            listOf<Boolean?>(false, false, false, true, null),
            listOf(at, at.copy(lastAt = "10000"), at.copy(odometer = "9000", lastAt = "10000"), at.copy(odometer = "10000", lastAt = "10000"), NewBike()).map { it.lastFits },
        )
    }

    @Test
    fun aMopedIsOnlyASmallOne() {
        val hand = NewBike.ByHand(engine = Engine.UP_TO_150, moped = true)
        assertTrue(NewBike(name = "Vespa", byHand = hand).bike(catalog, Units.KM, now).moped)
        assertTrue(!NewBike(name = "Vespa", byHand = hand.copy(engine = Engine.OVER_150)).bike(catalog, Units.KM, now).moped)
    }
}

private const val V7 = """{"make":"Moto Guzzi","name":"V7 Stone","years":[2012,2012],"type":"NAKED","cc":744,"cylinders":2,"layout":"V","drive":"SHAFT","cooling":"AIR","tank":21,"reserve":4,"everyKm":10000,"jobs":{"OIL":1,"OIL_FILTER":1,"AIR_FILTER":1,"SPARK_PLUGS":1,"VALVES":1,"BRAKE_PADS":1,"CLUTCH":1,"GEARBOX":2,"SHAFT":2,"FORK":2},"others":[{"task":"BRAKE_FLUID","km":20000,"months":24}],"source":{"title":"V7 Stone","edition":"2012-07","page":42},"halvedWhenHard":true}"""
private const val MODELS = "{\"version\":1,\"revision\":3,\"updated\":\"2026-12-29\",\"models\":[\n$V7\n]}"
