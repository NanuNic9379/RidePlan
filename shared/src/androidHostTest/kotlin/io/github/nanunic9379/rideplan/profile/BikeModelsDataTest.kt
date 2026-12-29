package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.personal.NewBike
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The file with the bike models that ships with the app and is downloaded by the others (#1043). */
class BikeModelsDataTest {
    private val file = listOf("src", "shared/src").map { File(it, "commonMain/composeResources/files/bike-models.json") }.first { it.isFile }
    private val text = file.readText()
    private val catalog = assertNotNull(BikeModelsFile.parse(text))

    @Test
    fun noModelOfTheFileIsLeftOut() {
        val written = Json.parseToJsonElement(text).jsonObject.getValue("models").jsonArray.map { it.jsonObject }
        val years = written.flatMap { m ->
            val (from, to) = m.getValue("years").jsonArray.map { it.jsonPrimitive.content.toInt() }
            (from..to).map { Triple(m.getValue("make").jsonPrimitive.content, m.getValue("name").jsonPrimitive.content, it) }
        }
        assertEquals(years.size, years.toSet().size, "a year is there twice: ${years.groupBy { it }.filter { it.value.size > 1 }.keys}")
        for ((make, model, year) in years) assertNotNull(catalog.find(make, model, year), "$make $model $year was not read")
        assertTrue(text.length < BikeModelsFile.MAX_BYTES / 2)
    }

    @Test
    fun aBikeOfEveryModelStartsWithTheServiceOfItsManual() {
        for (make in catalog.makes) for (model in catalog.models(make)) for (year in catalog.years(make, model)) {
            val found = assertNotNull(catalog.find(make, model, year))
            val bike = NewBike(make, model, year, odometer = "20000").bike(catalog, Units.KM, 1_800_000_000_000L)
            assertEquals(found.limits?.everyKm, bike.serviceRule.everyKm, "$make $model $year")
            assertEquals(found.limits?.jobs, bike.serviceJobs, "$make $model $year")
            assertTrue(bike.reminderStatuses(1_800_000_000_000L).none { it.level == ReminderLevel.DUE }, "$make $model $year")
        }
    }

    @Test
    fun everyLimitOfTheManualIsFollowedAndTheOilIsNeverForgotten() {
        for (make in catalog.makes) for (model in catalog.models(make)) for (year in catalog.years(make, model)) {
            val found = assertNotNull(catalog.find(make, model, year))
            val bike = NewBike(make, model, year, odometer = "20000").bike(catalog, Units.KM, 1_800_000_000_000L)
            val followed = bike.followedRules.associateBy { it.task }
            // A task that is a job of the service too would drop out here: the service would hide a shorter interval.
            for (rule in found.limits?.others.orEmpty()) {
                assertEquals(rule.everyKm to rule.everyMonths, followed[rule.task]?.let { it.everyKm to it.everyMonths }, "$make $model $year ${rule.task}")
            }
            val oil = MaintenanceTask.ENGINE_OIL in bike.serviceTasks || followed[MaintenanceTask.ENGINE_OIL]?.source == IntervalSource.MANUAL
            assertEquals(!found.twoStroke && found.cooling != Cooling.ELECTRIC, oil, "$make $model $year: engine oil")
            if (found.twoStroke) assertTrue(MaintenanceTask.ENGINE_OIL !in followed, "$make $model $year has no oil to change")
        }
    }
}
