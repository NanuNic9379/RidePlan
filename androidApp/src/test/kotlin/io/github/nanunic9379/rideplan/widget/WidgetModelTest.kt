package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.profile.FuelUnknownReason
import android.content.Context
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What the widget draws for a set-up and a summary (#643): the words, the empty states and the hide option. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class WidgetModelTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val today = 20_000
    private val sample = WidgetPreviewData.sample(today, miles = false)

    private fun build(config: WidgetConfig?, summary: WidgetSummary?, allowed: Boolean = true, size: WidgetSize = WidgetSize.S4X2) =
        WidgetModels.build(WidgetText(context, summary?.miles == true), context, config, summary, allowed, size, today)

    private fun texts(node: WidgetNode): List<String> = when (node) {
        is WidgetNode.Text -> listOf(node.text)
        is WidgetNode.Button -> listOf(node.text)
        is WidgetNode.Link -> listOf(node.text)
        is WidgetNode.Col -> node.items.flatMap(::texts)
        is WidgetNode.Row -> node.items.flatMap(::texts)
        is WidgetNode.Gap -> emptyList()
        is WidgetNode.Flex -> emptyList()
        is WidgetNode.Header -> emptyList()
        is WidgetNode.Cell -> listOf(node.label, node.value)
        is WidgetNode.Line -> listOf(node.label, node.value)
        is WidgetNode.AddTile -> listOf(node.label)
        is WidgetNode.PlaceTile -> listOf(node.name)
        is WidgetNode.Tap -> texts(node.child)
    }

    private fun taps(node: WidgetNode): List<WidgetNode.Tap> = when (node) {
        is WidgetNode.Tap -> listOf(node)
        is WidgetNode.Col -> node.items.flatMap(::taps)
        is WidgetNode.Row -> node.items.flatMap(::taps)
        else -> emptyList()
    }

    private val saved = WidgetPlaces(
        enabled = true,
        places = listOf(
            WidgetPlace("a", "Home", "home"), WidgetPlace("b", "Work", "work"), WidgetPlace("c", "Garage", "garage"),
            WidgetPlace("d", "Lake", "viewpoint"), WidgetPlace("e", "Mario", "food"), WidgetPlace("f", "Loop", "star"), WidgetPlace("g", "Camp", "pin"),
        ),
    )

    private fun places(size: WidgetSize, places: WidgetPlaces? = saved, config: WidgetConfig = WidgetConfig.of(WidgetPreset.PLACES)) =
        WidgetModels.build(WidgetText(context, false), context, config, null, false, size, today, places = places)

    @Test
    fun `places tiles follow the size caps and the Home row order`() {
        val caps = mapOf(WidgetSize.S2X1 to 1, WidgetSize.S2X2 to 3, WidgetSize.S4X1 to 3, WidgetSize.S4X2 to 6, WidgetSize.S4X3 to 7)
        for ((size, cap) in caps) {
            val ids = taps(places(size).root).map { (it.target as? WidgetTarget.Place)?.placeId }.filterNotNull()
            assertEquals(size.name, saved.places.map { it.id }.take(cap), ids)
        }
    }

    @Test
    fun `a tile carries only the place id and a spoken name`() {
        val tap = taps(places(WidgetSize.S4X1).root).first()
        assertEquals(WidgetTarget.Place("a"), tap.target)
        assertEquals("Go to Home", tap.description)
    }

    @Test
    fun `4x2 ends with an Add tile while there is room`() {
        val few = saved.copy(places = saved.places.take(5))
        val targets = taps(places(WidgetSize.S4X2, few).root).map { it.target }
        assertEquals(WidgetTarget.PlacesPage, targets.last())
        assertEquals(6, targets.size)
        assertFalse(taps(places(WidgetSize.S4X2, saved).root).any { it.target == WidgetTarget.PlacesPage })
    }

    @Test
    fun `hidden names show a pin and a number`() {
        val hidden = WidgetConfig.of(WidgetPreset.PLACES).copy(hidePlaceNames = true)
        val model = places(WidgetSize.S4X1, config = hidden)
        assertEquals(listOf("Place 1", "Place 2", "Place 3"), all(model).filter { it.startsWith("Place") })
        assertFalse(all(model).any { it == "Home" })
        assertTrue(taps(model.root).all { (it.child as WidgetNode.PlaceTile).icon == WidgetIcon.PLACE_PIN })
        // The tap still goes to the right place.
        assertEquals(WidgetTarget.Place("a"), taps(model.root).first().target)
    }

    @Test
    fun `the hide-all setting also hides place names`() {
        val model = places(WidgetSize.S4X1, saved.copy(hideAll = true))
        assertFalse(all(model).any { it == "Home" })
    }

    @Test
    fun `places are empty and off states`() {
        val empty = places(WidgetSize.S4X2, saved.copy(places = emptyList()))
        assertTrue(all(empty).contains("No saved places yet."))
        assertEquals(listOf(WidgetTarget.PlacesPage), taps(empty.root).map { it.target })
        assertTrue(all(places(WidgetSize.S4X2, WidgetPlaces(enabled = false))).contains("Saved places are turned off in Settings."))
        assertTrue(taps(places(WidgetSize.S4X2, WidgetPlaces(enabled = false)).root).isEmpty())
    }

    @Test
    fun `a custom widget mixes numbers and places and needs no summary for places only`() {
        val config = WidgetConfig.of(WidgetPreset.CUSTOM).copy(slots = listOf(WidgetPlaceSlots.slotId("c"), WidgetSlot.PLACE_NEXT.id, WidgetSlot.PLACE_NEXT.id))
        val model = WidgetModels.build(WidgetText(context, false), context, config, null, false, WidgetSize.S4X1, today, places = saved)
        assertEquals(listOf("c", "a", "b"), taps(model.root).map { (it.target as WidgetTarget.Place).placeId })
    }

    private fun headers(node: WidgetNode): List<WidgetNode.Header> = when (node) {
        is WidgetNode.Header -> listOf(node)
        is WidgetNode.Col -> node.items.flatMap(::headers)
        is WidgetNode.Row -> node.items.flatMap(::headers)
        else -> emptyList()
    }

    private fun all(model: WidgetModel) = texts(model.root).filter { it.isNotEmpty() }

    private fun header(model: WidgetModel) = headers(model.root).single()

    @Test
    fun `a widget never set up asks to be set up`() {
        val model = build(null, sample)
        assertTrue(model.needsSetup)
        assertEquals(listOf("Tap to set up this widget."), all(model))
    }

    @Test
    fun `without a summary the widget says how to get one`() {
        val config = WidgetConfig.of(WidgetPreset.LAST_RIDE)
        assertEquals(listOf("Turn on “Home screen widgets” in RidePlan Settings to fill this widget."), all(build(config, null, allowed = false)))
        assertEquals(listOf("Open RidePlan once to fill this widget."), all(build(config, null, allowed = true)))
    }

    @Test
    fun `the start button needs no data`() {
        val config = WidgetConfig.of(WidgetPreset.START)
        assertEquals(WidgetNode.Button("Start ride", WidgetIcon.PLAY), build(config, null, size = WidgetSize.S2X1).root)
        assertTrue(all(build(config, null)).contains("Start ride"))
    }

    @Test
    fun `values come out in the language of the phone`() {
        val shown = all(build(WidgetConfig.of(WidgetPreset.LAST_RIDE), sample))
        assertTrue(shown.toString(), shown.containsAll(listOf("86.2 km", "2\u00A0h 05", "212\u00A0km")))
        val bike = all(build(WidgetConfig.of(WidgetPreset.BIKE), sample))
        assertTrue(bike.toString(), bike.containsAll(listOf("~12480\u00A0km", "in 520\u00A0km")))
    }

    private fun nextService(bike: WidgetBike, size: WidgetSize = WidgetSize.S4X2): WidgetNode.Cell {
        val model = build(WidgetConfig(preset = "custom", slots = listOf("next_service")), sample.copy(bike = bike), size = size)
        return cells(model.root).filterIsInstance<WidgetNode.Cell>().single()
    }

    private fun serviceBike(days: Int? = null, km: Int? = null, task: MaintenanceTask? = MaintenanceTask.INSPECTION) =
        sample.bike!!.copy(serviceKmLeft = km, serviceDaysLeft = days, serviceTask = task)

    @Test
    fun `the next service names the item and the days or km left`() {
        val km = nextService(serviceBike(km = 1_760, task = MaintenanceTask.ENGINE_OIL))
        assertEquals("Engine oil", km.label)
        assertEquals("in 1760\u00A0km", km.value)
        assertFalse(km.warn)
        val days = nextService(serviceBike(days = 12))
        assertEquals("Inspection", days.label)
        assertEquals("in 12 days", days.value)
        assertEquals("in 1 day", nextService(serviceBike(days = 1)).value)
        assertEquals("Due today", nextService(serviceBike(days = 0, task = MaintenanceTask.ROAD_TAX)).value)
    }

    @Test
    fun `an overdue service says Overdue in words and is also red`() {
        val days = nextService(serviceBike(days = -3, task = MaintenanceTask.INSURANCE))
        assertEquals("Overdue · Insurance", days.label)
        assertEquals("3 days ago", days.value)
        assertTrue(days.warn)
        val km = nextService(serviceBike(km = -200, task = MaintenanceTask.CHAIN_LUBE))
        assertEquals("200\u00A0km ago", km.value)
        assertTrue(km.label.startsWith("Overdue"))
        assertTrue(km.warn)
        // Hidden figures never leave a red blank.
        val hidden = cells(WidgetModels.build(WidgetText(context, false), context, WidgetConfig(preset = "custom", slots = listOf("next_service"), hideSensitive = true), sample.copy(bike = serviceBike(days = -3)), true, WidgetSize.S4X2, today).root).filterIsInstance<WidgetNode.Cell>().single()
        assertFalse(hidden.warn)
    }

    @Test
    fun `no service plan is only for a bike with no items`() {
        val none = nextService(serviceBike(task = null))
        assertEquals("–", none.value)
        assertEquals("Next service: No service plan", none.description)
    }

    @Test
    fun `an empty profile shows honest empty states and no zeros`() {
        val empty = WidgetSummary()
        val shown = all(build(WidgetConfig.of(WidgetPreset.LAST_RIDE), empty)) + all(build(WidgetConfig.of(WidgetPreset.BIKE), empty)) +
            all(build(WidgetConfig.of(WidgetPreset.NEXT_RIDE), empty))
        assertTrue(shown.toString(), shown.containsAll(listOf("No rides yet", "No bike yet", "Nothing planned")))
        assertFalse(shown.toString(), shown.any { it.startsWith("0") || it == "~0 km" })
    }

    // --- Empty states: one message and one action when everything is empty, a dash when only some slots are. ---

    private val newRider = WidgetSummary()

    private fun cells(node: WidgetNode): List<WidgetNode> = when (node) {
        is WidgetNode.Cell, is WidgetNode.Line -> listOf(node)
        is WidgetNode.Col -> node.items.flatMap(::cells)
        is WidgetNode.Row -> node.items.flatMap(::cells)
        is WidgetNode.Tap -> cells(node.child)
        else -> emptyList()
    }

    private fun buttons(node: WidgetNode): List<WidgetNode.Button> = when (node) {
        is WidgetNode.Button -> listOf(node)
        is WidgetNode.Col -> node.items.flatMap(::buttons)
        is WidgetNode.Row -> node.items.flatMap(::buttons)
        is WidgetNode.Tap -> buttons(node.child)
        else -> emptyList()
    }

    private fun links(node: WidgetNode): List<WidgetNode.Link> = when (node) {
        is WidgetNode.Link -> listOf(node)
        is WidgetNode.Col -> node.items.flatMap(::links)
        is WidgetNode.Row -> node.items.flatMap(::links)
        is WidgetNode.Tap -> links(node.child)
        else -> emptyList()
    }

    @Test
    fun `a new rider's last ride widget collapses to one message and one action`() {
        val model = build(WidgetConfig.of(WidgetPreset.LAST_RIDE), newRider)
        assertEquals(listOf("No rides yet", "Plan your first ride"), all(model))
        assertTrue(cells(model.root).isEmpty())
        assertEquals(listOf(WidgetTarget.PlanRide), taps(model.root).map { it.target })
        assertEquals("Plan your first ride", taps(model.root).single().description)
    }

    @Test
    fun `the collapse follows the size`() {
        val config = WidgetConfig.of(WidgetPreset.LAST_RIDE)
        // 2x1: the action only, as a link; 4x1: the action only, as a button.
        assertEquals(listOf("Plan your first ride"), all(build(config, newRider, size = WidgetSize.S2X1)))
        assertEquals(1, links(build(config, newRider, size = WidgetSize.S2X1).root).size)
        assertEquals(listOf("Plan your first ride"), all(build(config, newRider, size = WidgetSize.S4X1)))
        assertEquals(1, buttons(build(config, newRider, size = WidgetSize.S4X1).root).size)
        // 2x2: the message and a link; 4x2 and up: the message and a button.
        val small = build(config, newRider, size = WidgetSize.S2X2)
        assertEquals(listOf("No rides yet", "Plan your first ride"), all(small))
        assertEquals(1, links(small.root).size)
        assertTrue(buttons(small.root).isEmpty())
        for (size in listOf(WidgetSize.S4X2, WidgetSize.S4X3, WidgetSize.S4X4)) {
            val big = build(config, newRider, size = size)
            assertEquals(size.name, listOf("No rides yet", "Plan your first ride"), all(big))
            assertEquals(size.name, 1, buttons(big.root).size)
        }
    }

    @Test
    fun `each missing fact has its own message and action`() {
        val bike = all(build(WidgetConfig.of(WidgetPreset.BIKE), newRider, size = WidgetSize.S4X1))
        assertEquals(listOf("Add your bike"), bike)
        val planned = build(WidgetConfig.of(WidgetPreset.NEXT_RIDE), newRider)
        assertEquals(listOf("Nothing planned", "Plan a ride"), all(planned))
        assertEquals(listOf(WidgetTarget.PlanRide), taps(planned.root).map { it.target })
        // A Next ride widget loses its Navigate button until a ride exists.
        assertFalse(all(planned).contains("Navigate"))
        val garage = build(WidgetConfig.of(WidgetPreset.BIKE), newRider, size = WidgetSize.S2X1)
        assertEquals(listOf(WidgetTarget.Garage), taps(garage.root).map { it.target })
    }

    @Test
    fun `a mix of reasons collapses on the first slot's reason`() {
        // A new rider's bike widget: no bike (two slots) and no rides (the rest).
        val model = build(WidgetConfig.of(WidgetPreset.BIKE), newRider, size = WidgetSize.S4X2)
        assertEquals(listOf("No bike yet", "Add your bike"), all(model))
        assertEquals(listOf(WidgetTarget.Garage), taps(model.root).map { it.target })
    }

    @Test
    fun `a filled slot keeps the widget and the empty ones become dashes`() {
        val noPlan = sample.copy(bike = sample.bike!!.copy(serviceKmLeft = null, serviceTask = null))
        val model = build(WidgetConfig.of(WidgetPreset.BIKE), noPlan)
        val service = cells(model.root).filterIsInstance<WidgetNode.Cell>().single { it.label == "Next service" }
        assertEquals("–", service.value)
        assertTrue(service.muted)
        // The reason is not lost: it is what TalkBack says.
        assertEquals("Next service: No service plan", service.description)
        assertFalse(all(model).contains("No service plan"))
        assertTrue(taps(model.root).isEmpty())
        // A slot with a value has no spoken override.
        assertTrue(cells(model.root).filterIsInstance<WidgetNode.Cell>().filter { it.value != "–" }.all { it.description == null })
    }

    @Test
    fun `a dash on the 2x2 keeps its reason too`() {
        val noPlan = sample.copy(bike = sample.bike!!.copy(serviceKmLeft = null, serviceTask = null))
        val line = cells(build(WidgetConfig.of(WidgetPreset.BIKE), noPlan, size = WidgetSize.S2X2).root).filterIsInstance<WidgetNode.Line>().single { it.value == "–" }
        assertTrue(line.description!!.endsWith("No service plan"))
    }

    /** The Fuel preset as it was before "Fuel left" came first: the safe range leads. */
    private val rangeLead = WidgetConfig.of(WidgetPreset.FUEL).copy(fuelButtons = false, slots = listOf("safe_range", "fuel_next_ride", "cost_next_ride", "refuel_stop"))

    @Test
    fun `fuel with a range and nothing planned says it once`() {
        val model = build(rangeLead, sample.copy(nextRide = null))
        val shown = all(model)
        assertTrue(shown.toString(), shown.contains("Plan a ride to see fuel and cost."))
        assertFalse(shown.toString(), shown.contains("No ride"))
        assertEquals(1, cells(model.root).size)
    }

    @Test
    fun `fuel with a range and a planned ride without a price keeps its details`() {
        val model = build(WidgetConfig.of(WidgetPreset.FUEL), sample.copy(nextRide = sample.nextRide!!.copy(cost = null)))
        assertFalse(all(model).contains("Plan a ride to see fuel and cost."))
    }

    @Test
    fun `fuel not set up shows the garage action at every size`() {
        val noTank = sample.copy(bike = sample.bike!!.copy(safeRangeKm = null, tankLitres = null))
        for (size in WidgetSize.entries) {
            val model = build(WidgetConfig.of(WidgetPreset.FUEL), noTank, size = size)
            assertEquals(size.name, listOf(WidgetTarget.Garage), taps(model.root).map { it.target })
            assertTrue(size.name, all(model).contains("Set up in Garage"))
        }
        assertFalse(all(build(WidgetConfig.of(WidgetPreset.FUEL), noTank, size = WidgetSize.S2X1)).contains("Add tank size and km per litre in the Garage to see your range."))
    }

    @Test
    fun `custom collapses on the first slot's reason and keeps its Add tiles`() {
        val config = WidgetConfig(preset = "custom", slots = listOf("bike_odometer", "km_week"))
        val model = build(config, newRider)
        val shown = all(model)
        assertTrue(shown.toString(), shown.containsAll(listOf("No bike yet", "Add your bike")))
        assertEquals(listOf(WidgetTarget.Garage), taps(model.root).map { it.target })
        assertTrue(shown.toString(), shown.contains("Add"))
        assertTrue(cells(model.root).none { it is WidgetNode.Cell })
    }

    @Test
    fun `custom with a filled slot dashes the empty ones and keeps its Add tiles`() {
        val config = WidgetConfig(preset = "custom", slots = listOf("km_week", "bike_odometer"))
        val model = build(config, sample.copy(rideCount = 0, days = emptyList(), lastRide = null))
        val values = cells(model.root).filterIsInstance<WidgetNode.Cell>().map { it.value }
        assertEquals(listOf("–", "~12480\u00A0km"), values)
        assertTrue(taps(model.root).isEmpty())
        assertTrue(all(model).contains("Add"))
    }

    @Test
    fun `a Go to tile prevents the collapse`() {
        val config = WidgetConfig(preset = "custom", slots = listOf("km_week", WidgetPlaceSlots.slotId("a")))
        val model = WidgetModels.build(WidgetText(context, false), context, config, newRider, true, WidgetSize.S4X2, today, places = saved)
        assertTrue(taps(model.root).any { it.target is WidgetTarget.Place })
        assertTrue(taps(model.root).none { it.target == WidgetTarget.PlanRide })
        assertEquals("–", cells(model.root).filterIsInstance<WidgetNode.Cell>().single().value)
    }

    @Test
    fun `the start button stays when its slots are empty`() {
        val model = build(WidgetConfig.of(WidgetPreset.START), newRider)
        assertEquals(listOf("Start ride"), buttons(model.root).map { it.text })
        assertTrue(cells(model.root).isEmpty())
        assertTrue(all(model).contains("No rides yet"))
    }

    @Test
    fun `hide sensitive data blanks values but not the empty states`() {
        val config = WidgetConfig.of(WidgetPreset.LAST_RIDE).copy(hideSensitive = true)
        val shown = all(build(config, sample))
        assertTrue(shown.toString(), shown.contains("••••"))
        assertFalse(shown.toString(), shown.any { it.contains("86") })
        val hiddenByApp = all(build(WidgetConfig.of(WidgetPreset.LAST_RIDE), sample.copy(hideAll = true)))
        assertFalse(hiddenByApp.toString(), hiddenByApp.any { it.contains("86") })
        assertTrue(all(build(config, WidgetSummary())).contains("No rides yet"))
    }

    @Test
    fun `a slot of a newer version shows as unavailable`() {
        val config = WidgetConfig(preset = "custom", slots = listOf("km_week", "gauge_9000"))
        val shown = all(build(config, sample, size = WidgetSize.S2X2))
        assertTrue(shown.toString(), shown.contains("Unavailable"))
    }

    @Test
    fun `a custom widget with no slots asks to choose`() {
        val model = build(WidgetConfig(preset = "custom"), sample)
        assertTrue(model.needsSetup)
        assertEquals(listOf("Choose what to show"), all(model))
    }

    @Test
    fun `the bike card is dark unless the rider picked a theme`() {
        assertEquals(WidgetTheme.DARK, build(WidgetConfig.of(WidgetPreset.BIKE), sample).theme)
        assertEquals(WidgetTheme.LIGHT, build(WidgetConfig.of(WidgetPreset.BIKE).copy(theme = "light"), sample).theme)
        assertEquals(WidgetTheme.WALLPAPER, build(WidgetConfig.of(WidgetPreset.LAST_RIDE), sample).theme)
    }

    @Test
    fun `the slots follow the size`() {
        val config = WidgetConfig(preset = "custom")
            .withSlot(0, WidgetSlot.KM_WEEK).withSlot(1, WidgetSlot.KM_MONTH).withSlot(2, WidgetSlot.KM_YEAR)
            .withSlot(3, WidgetSlot.TOTAL_RIDES).withSlot(4, WidgetSlot.BIKE_ODOMETER).withSlot(5, WidgetSlot.NEXT_SERVICE)
        // The slots the size keeps, by id, and the icon of each slot as drawn (cells and, at 2x2, lines).
        fun ids(size: WidgetSize) = config.slotsFor(size).map { it?.id }
        fun icons(node: WidgetNode): List<WidgetIcon?> = when (node) {
            is WidgetNode.Cell -> listOf(node.icon)
            is WidgetNode.Line -> listOf(node.icon)
            is WidgetNode.Col -> node.items.flatMap(::icons)
            is WidgetNode.Row -> node.items.flatMap(::icons)
            else -> emptyList()
        }
        fun shown(size: WidgetSize) = icons(build(config, sample, size = size).root)
        assertEquals(listOf("km_week"), ids(WidgetSize.S2X1))
        assertEquals(listOf(WidgetIcon.BARS), shown(WidgetSize.S2X1))
        assertEquals(listOf("km_week", "km_month", "km_year"), ids(WidgetSize.S2X2))
        assertEquals(List(3) { WidgetIcon.BARS }, shown(WidgetSize.S2X2))
        assertEquals(ids(WidgetSize.S2X2), ids(WidgetSize.S4X1))
        assertEquals(List(3) { WidgetIcon.BARS }, shown(WidgetSize.S4X1))
        assertEquals(
            listOf("km_week", "km_month", "km_year", "total_rides", "bike_odometer", "next_service"),
            ids(WidgetSize.S4X2),
        )
        assertEquals(
            listOf(WidgetIcon.BARS, WidgetIcon.BARS, WidgetIcon.BARS, WidgetIcon.FLAG, WidgetIcon.GAUGE, WidgetIcon.WRENCH),
            shown(WidgetSize.S4X2),
        )
    }

    private fun cellValues(node: WidgetNode): List<WidgetNode.Cell> = when (node) {
        is WidgetNode.Cell -> listOf(node)
        is WidgetNode.Col -> node.items.flatMap(::cellValues)
        is WidgetNode.Row -> node.items.flatMap(::cellValues)
        else -> emptyList()
    }

    private fun tallBuild(preset: WidgetPreset, size: WidgetSize, config: WidgetConfig = WidgetConfig.of(preset), fontScale: Float = 1f, summary: WidgetSummary? = sample) =
        WidgetModels.build(WidgetText(context, false), context, config, summary, true, size, today, fontScale = fontScale)

    @Test
    fun `a tall widget fills the height with more rows of tiles`() {
        for (preset in WidgetPreset.entries) {
            val root = tallBuild(preset, WidgetSize.S4X3).root as WidgetNode.Col
            assertTrue(preset.id, root.fill)
            assertTrue(preset.id, root.items.any { it is WidgetNode.Flex })
        }
        // BIKE: hero plus two rows of three at 4x3, three rows at 4x4 (the 4x2 widget has one).
        assertEquals(1 + 3 * 2, cellValues(tallBuild(WidgetPreset.BIKE, WidgetSize.S4X3).root).size)
        assertEquals(1 + 3 * 3, cellValues(tallBuild(WidgetPreset.BIKE, WidgetSize.S4X4).root).size)
        assertEquals(1 + 3, cellValues(build(WidgetConfig.of(WidgetPreset.BIKE), sample).root).size)
        assertEquals(WidgetRole.HERO, cellValues(tallBuild(WidgetPreset.BIKE, WidgetSize.S4X3).root).first().role)
        // Custom has no hero: three rows at 4x3, four at 4x4, the unfilled ones as "+ Add".
        val custom = tallBuild(WidgetPreset.CUSTOM, WidgetSize.S4X3).root
        assertEquals(9 - 4, all(WidgetModel(custom, WidgetTheme.DARK)).count { it == "Add" })
        assertEquals(12 - 4, all(tallBuild(WidgetPreset.CUSTOM, WidgetSize.S4X4)).count { it == "Add" })
    }

    @Test
    fun `a widget saved before the tall sizes fills the new rows from its preset`() {
        val old = WidgetConfig.of(WidgetPreset.BIKE).copy(slots = WidgetPreset.BIKE.slots.take(4).map { it.id })
        val cells = cellValues(tallBuild(WidgetPreset.BIKE, WidgetSize.S4X3, old).root)
        assertEquals(7, cells.size)
        assertEquals(7, cells.map { it.label }.toSet().size)
    }

    @Test
    fun `a large font drops rows instead of cutting text off`() {
        assertEquals(2, WidgetModels.fitRows(190, 1f, true, 2, 0))
        assertEquals(3, WidgetModels.fitRows(270, 1f, true, 3, 0))
        assertEquals(0, WidgetModels.fitRows(190, 2f, true, 2, 0))
        assertEquals(1, WidgetModels.fitRows(270, 2f, true, 3, 0))
        assertEquals(1, WidgetModels.fitRows(100, 2f, false, 3, 1))
    }

    @Test
    fun `a tall widget centres a note in the free height`() {
        val root = tallBuild(WidgetPreset.BIKE, WidgetSize.S4X3, summary = null).root as WidgetNode.Col
        assertTrue(root.fill)
        assertEquals(2, root.items.count { it is WidgetNode.Flex })
    }

    @Test
    fun `two widgets keep their own set up`() {
        val a = WidgetConfig.of(WidgetPreset.LAST_RIDE)
        val b = WidgetConfig.of(WidgetPreset.BIKE)
        assertFalse(all(build(a, sample)) == all(build(b, sample)))
    }

    @Test
    fun `the fuel preset shows range litres cost and the refuel verdict`() {
        val shown = all(build(WidgetConfig.of(WidgetPreset.FUEL), sample, size = WidgetSize.S4X4))
        assertTrue(shown.toString(), shown.containsAll(listOf("~252\u00A0km", "~7.7\u00A0L", "~€ 14", "Not needed")))
        val long = sample.copy(nextRide = sample.nextRide!!.copy(km = 400.0))
        assertTrue(all(build(WidgetConfig.of(WidgetPreset.FUEL), long, size = WidgetSize.S4X4)).contains("Needed"))
        assertEquals("Fuel · Moto Guzzi V7", header(build(WidgetConfig.of(WidgetPreset.FUEL), sample)).context)
        assertEquals(WidgetTheme.DARK, build(WidgetConfig.of(WidgetPreset.FUEL), sample, size = WidgetSize.S4X4).theme)
    }

    @Test
    fun `the fuel preset is honest when something is missing`() {
        val noTank = sample.copy(bike = sample.bike!!.copy(safeRangeKm = null, tankLitres = null), nextRide = sample.nextRide!!.copy(litres = null, cost = null))
        val shown = all(build(WidgetConfig.of(WidgetPreset.FUEL), noTank))
        assertTrue(shown.toString(), shown.containsAll(listOf("Add tank size and km per litre in the Garage to see your range.", "Set up in Garage")))
        val noPrice = sample.copy(nextRide = sample.nextRide!!.copy(cost = null))
        val priceModel = build(WidgetConfig.of(WidgetPreset.FUEL), noPrice, size = WidgetSize.S4X4)
        assertTrue(all(priceModel).contains("~7.7\u00A0L"))
        assertTrue(cells(priceModel.root).filterIsInstance<WidgetNode.Cell>().any { it.value == "–" && it.description?.endsWith("No price") == true })
        val noRide = sample.copy(nextRide = null)
        assertTrue(all(build(rangeLead, noRide)).containsAll(listOf("~252\u00A0km", "Plan a ride to see fuel and cost.")))
    }

    @Test
    fun `km since refuel shows the saved count or says there is none`() {
        val config = WidgetConfig(preset = "custom", slots = listOf("km_since_refuel"))
        assertTrue(all(build(config, sample, size = WidgetSize.S4X1)).contains("~112\u00A0km"))
        val none = sample.copy(bike = sample.bike!!.copy(kmSinceRefuel = null))
        // One lone empty slot is a dash; the reason stays in what TalkBack says.
        val dashed = (build(config, none, size = WidgetSize.S4X1).root as WidgetNode.Col).items.filterIsInstance<WidgetNode.Row>().single().items.filterIsInstance<WidgetNode.Cell>().single()
        assertEquals("–", dashed.value)
        assertEquals("Since refuel: No refuel yet", dashed.description)
    }

    @Test
    fun `the header names the context and marks estimates with the time`() {
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        val dated = sample.copy(updatedAt = 9 * 3_600_000L + 41 * 60_000L)
        val model = WidgetModels.build(WidgetText(context, false, zone = java.util.TimeZone.getTimeZone("UTC")), context, WidgetConfig.of(WidgetPreset.BIKE), dated, true, WidgetSize.S4X2, today)
        assertEquals("Moto Guzzi V7", header(model).context)
        assertEquals("~ est. · 09:41", header(model).trailing)
        val last = WidgetModels.build(WidgetText(context, false, zone = java.util.TimeZone.getTimeZone("UTC")), context, WidgetConfig.of(WidgetPreset.LAST_RIDE), dated, true, WidgetSize.S4X2, today)
        assertEquals("09:41", header(last).trailing)
        // A 2x1 widget has no room for the time: the label says est. instead.
        val small = build(WidgetConfig.of(WidgetPreset.BIKE), dated, size = WidgetSize.S2X1)
        assertEquals("", header(small).trailing)
        assertTrue(all(small).contains("Odometer · est."))
    }

    @Test
    fun `hide mode shows a lock and a generic bike word`() {
        val config = WidgetConfig.of(WidgetPreset.BIKE).copy(hideSensitive = true)
        val model = build(config, sample)
        assertTrue(header(model).locked)
        assertEquals("RidePlan · bike", header(model).context)
        assertFalse(all(model).any { it.contains("Guzzi") || it.contains("12480") })
    }

    @Test
    fun `a custom widget fills unfilled slots with add tiles`() {
        val model = build(WidgetConfig.of(WidgetPreset.CUSTOM), sample)
        assertEquals(2, all(model).count { it == "Add" })
        val one = build(WidgetConfig(preset = "custom", slots = listOf("km_week")), sample)
        assertEquals(5, all(one).count { it == "Add" })
        assertFalse(all(build(WidgetConfig.of(WidgetPreset.LAST_RIDE), sample)).contains("Add"))
    }

    @Test
    fun `no widget text names a place or a country`() {
        val everything = WidgetPreset.entries.flatMap { all(build(WidgetConfig.of(it), sample)) } + WidgetSlot.entries.flatMap { slot ->
            all(build(WidgetConfig(preset = "custom", slots = listOf(slot.id)), sample, size = WidgetSize.S2X1))
        }
        assertFalse(everything.toString(), everything.any { it.contains("Italy") || it.contains("Como") || it.contains("Milano") })
    }

    // --- Fuel left (#878) ---

    private val nowMs = 1_800_000_000_000L
    private val NB = "\u00A0"

    private fun fuelSummary(
        litres: Double? = 9.0,
        reserve: Boolean = false,
        undoUntil: Long? = null,
        tank: Double? = 16.0,
    ) = WidgetSummary(
        bike = WidgetBike(
            12_000, name = "Guzzi", safeRangeKm = 272, tankLitres = tank, fuelLitres = litres, fuelKm = litres?.let { (it * 17).toInt() },
            fuelFraction = litres?.div(16.0), reserve = reserve, refuelAt = nowMs - 4 * 86_400_000L, undoUntil = undoUntil,
        ),
        updatedAt = nowMs,
    )

    private fun fuel(summary: WidgetSummary, size: WidgetSize, buttons: Boolean = true, hide: Boolean = false) =
        WidgetModels.build(
            WidgetText(context, false), context, WidgetConfig.of(WidgetPreset.FUEL).copy(fuelButtons = buttons, hideSensitive = hide),
            summary, true, size, today, nowMs = nowMs,
        )

    private fun fuelCells(node: WidgetNode): List<WidgetNode.Cell> = cells(node).filterIsInstance<WidgetNode.Cell>()

    private fun targets(model: WidgetModel) = taps(model.root).map { it.target }

    private fun unknownSummary(reason: FuelUnknownReason?, tank: Double? = null) = WidgetSummary(
        bike = WidgetBike(12_000, name = "Guzzi", safeRangeKm = 272, tankLitres = tank, fuelUnknown = reason),
        updatedAt = nowMs,
    )

    @Test
    fun `a fuel widget with no tank says so and offers the tank size sheet`() {
        for (size in WidgetSize.entries) {
            val model = fuel(unknownSummary(FuelUnknownReason.NO_TANK_CAPACITY_AND_FILL_UP), size)
            assertEquals(size.name, listOf<WidgetTarget>(WidgetTarget.TankSize), targets(model))
            assertTrue(size.name, texts(model.root).any { it == "Set tank size" })
        }
        assertTrue(texts(fuel(unknownSummary(FuelUnknownReason.NO_TANK_CAPACITY_AND_FILL_UP), WidgetSize.S4X2).root).contains("The last fill-up and the tank size are missing."))
    }

    @Test
    fun `a 2x1 fuel widget with no fill-up shows a hint above the action`() {
        val model = fuel(unknownSummary(FuelUnknownReason.NO_FILL_UP, tank = 17.0), WidgetSize.S2X1)
        assertTrue(texts(model.root).contains("Log a fill-up to see fuel left"))
        assertEquals(listOf<WidgetTarget>(WidgetTarget.FilledUp), targets(model))
    }

    @Test
    fun `a fuel widget with only the fill-up missing logs it on the widget`() {
        val model = fuel(unknownSummary(FuelUnknownReason.NO_FILL_UP, tank = 17.0), WidgetSize.S4X2)
        assertEquals(listOf<WidgetTarget>(WidgetTarget.FilledUp), targets(model))
        assertTrue(texts(model.root).contains("Range unknown"))
    }

    @Test
    fun `the other missing facts open the Garage`() {
        for (reason in listOf(FuelUnknownReason.NO_CONSUMPTION, FuelUnknownReason.ODOMETER_NOT_FROM_RIDES, FuelUnknownReason.ODOMETER_UNKNOWN)) {
            assertEquals(reason.name, listOf<WidgetTarget>(WidgetTarget.Garage), targets(fuel(unknownSummary(reason, tank = 17.0), WidgetSize.S4X2)))
        }
    }

    @Test
    fun `no reason, hidden values or another preset keep the usual widget`() {
        assertTrue(texts(fuel(unknownSummary(null, tank = 17.0), WidgetSize.S4X2).root).none { it == "Range unknown" })
        assertTrue(texts(fuel(unknownSummary(FuelUnknownReason.NO_FILL_UP, tank = 17.0), WidgetSize.S4X2, hide = true).root).none { it == "Range unknown" })
        val bike = build(WidgetConfig.of(WidgetPreset.BIKE), unknownSummary(FuelUnknownReason.NO_FILL_UP, tank = 17.0))
        assertTrue(texts(bike.root).none { it == "Range unknown" })
    }

    @Test
    fun `fuel left is the first value of the Fuel preset with a bar and a unit after a no-break space`() {
        val cell = fuelCells(fuel(fuelSummary(), WidgetSize.S4X2, buttons = false).root).first()
        assertEquals("Fuel left", cell.label)
        assertEquals("~9.0${NB}L", cell.value)
        assertEquals(0.5625f, cell.bar!!, 0.0001f)
        assertFalse(cell.warn)
    }

    @Test
    fun `an unknown estimate is a dash and has no bar`() {
        val cell = fuelCells(fuel(fuelSummary(litres = null), WidgetSize.S4X2, buttons = false).root).first()
        assertEquals("–", cell.value)
        assertEquals(null, cell.bar)
    }

    @Test
    fun `reserve is a state of fuel left and stays when the figures are hidden`() {
        val shown = fuelCells(fuel(fuelSummary(litres = 2.0, reserve = true), WidgetSize.S4X2, buttons = false).root).first()
        assertEquals("Reserve", shown.value)
        assertTrue(shown.warn)
        val hidden = fuelCells(fuel(fuelSummary(litres = 2.0, reserve = true), WidgetSize.S4X2, buttons = false, hide = true).root)
        assertEquals("Reserve", hidden.first().value)
        assertEquals(0f, hidden.first().bar!!, 0f)
        // Not in reserve: the figures and the bar are blanked.
        val blank = fuelCells(fuel(fuelSummary(), WidgetSize.S4X2, buttons = false, hide = true).root).first()
        assertEquals(WidgetText.BLANK, blank.value)
        assertEquals(0f, blank.bar!!, 0f)
    }

    @Test
    fun `the buttons take the bottom row and never appear on 2x1`() {
        assertEquals(listOf(WidgetTarget.FilledUp), targets(fuel(fuelSummary(), WidgetSize.S4X2)))
        assertEquals(listOf(WidgetTarget.FilledUp), targets(fuel(fuelSummary(), WidgetSize.S4X1)))
        assertTrue(targets(fuel(fuelSummary(), WidgetSize.S2X1)).isEmpty())
        assertTrue(targets(fuel(fuelSummary(), WidgetSize.S4X2, buttons = false)).isEmpty())
        // 4x2 keeps 3 of its 6 slots for values: one row of three.
        assertEquals(3, fuelCells(fuel(fuelSummary(), WidgetSize.S4X2).root).size)
        assertEquals(2, fuelCells(fuel(fuelSummary(), WidgetSize.S4X1).root).size)
        assertEquals(4, fuelCells(fuel(fuelSummary(), WidgetSize.S4X2, buttons = false).root).size)
    }

    @Test
    fun `the station button appears only in reserve and stays when the figures are hidden`() {
        assertFalse(WidgetTarget.FuelStation in targets(fuel(fuelSummary(), WidgetSize.S4X2)))
        val reserve = fuelSummary(litres = 2.0, reserve = true)
        assertEquals(listOf(WidgetTarget.FilledUp, WidgetTarget.FuelStation), targets(fuel(reserve, WidgetSize.S4X2)))
        assertEquals(listOf(WidgetTarget.FilledUp, WidgetTarget.FuelStation), targets(fuel(reserve, WidgetSize.S4X2, hide = true)))
        // One slot on 4x1: the station is the one that matters in reserve.
        assertEquals(listOf(WidgetTarget.FuelStation), targets(fuel(reserve, WidgetSize.S4X1)))
    }

    @Test
    fun `undo replaces filled up for two minutes`() {
        val undo = fuelSummary(undoUntil = nowMs + 60_000)
        assertEquals(listOf(WidgetTarget.UndoFilledUp), targets(fuel(undo, WidgetSize.S4X2)))
        assertEquals(listOf(WidgetTarget.FilledUp), targets(fuel(fuelSummary(undoUntil = nowMs - 1), WidgetSize.S4X2)))
    }

    @Test
    fun `there is no button without a tank in the Garage`() {
        assertTrue(targets(fuel(fuelSummary(tank = null), WidgetSize.S4X2)).isEmpty())
    }

    @Test
    fun `the header says when the tank was filled and hides it with the figures`() {
        fun header(model: WidgetModel) = ((model.root as WidgetNode.Col).items.first() as WidgetNode.Header).trailing
        val noTile = WidgetConfig.of(WidgetPreset.FUEL).copy(slots = listOf("fuel_left", "km_left", "safe_range"))
        val withoutTile = WidgetModels.build(WidgetText(context, false), context, noTile, fuelSummary(), true, WidgetSize.S4X2, today, nowMs = nowMs)
        assertEquals("Filled up 4${NB}days ago", header(withoutTile))
        // The Last refuel tile says it already: the header does not repeat it.
        assertFalse(header(fuel(fuelSummary(), WidgetSize.S4X2)).startsWith("Filled up"))
        assertEquals("", header(fuel(fuelSummary(), WidgetSize.S4X2, hide = true)).takeIf { it.isEmpty() } ?: "")
    }

    @Test
    fun `the station tap goes through the internal entry and carries no position`() {
        val intent = WidgetIntents.fuelStation(context)
        assertEquals(io.github.nanunic9379.rideplan.InternalEntryActivity::class.java.name, intent.component?.className)
        assertEquals(WidgetIntents.ACTION_FUEL_STATION, intent.action)
        assertTrue(WidgetIntents.ACTION_FUEL_STATION in io.github.nanunic9379.rideplan.InternalEntry.ACTIONS)
        assertTrue(intent.extras == null || intent.extras!!.keySet().isEmpty())
    }

    private val oldFuelSlots = listOf(
        "safe_range", "fuel_next_ride", "cost_next_ride", "refuel_stop", "km_since_refuel", "tank_size", "next_ride_distance", "next_ride_day", "bike_odometer", "next_service",
    )

    @Test
    fun `on 4x2 the fuel buttons never push the tiles out when no ride is planned (#887)`() {
        val config = WidgetConfig(preset = "fuel", slots = oldFuelSlots, fuelButtons = true)
        val summary = fuelSummary().let { it.copy(bike = it.bike!!.copy(kmSinceRefuel = 120)) }
        val model = WidgetModels.build(WidgetText(context, false), context, config, summary, true, WidgetSize.S4X2, today, nowMs = nowMs)
        assertEquals(listOf("Safe range", "Since refuel", "Tank size"), fuelCells(model.root).map { it.label })
        assertEquals(listOf(WidgetTarget.FilledUp), targets(model))
        assertFalse(all(model).contains("Plan a ride to see fuel and cost."))
    }

    @Test
    fun `the last refuel tile says how long ago, a dash when unknown and blanks with the figures`() {
        val day = (nowMs / 86_400_000L).toInt()
        fun tile(summary: WidgetSummary, hide: Boolean = false) = fuelCells(
            WidgetModels.build(
                WidgetText(context, false, zone = java.util.TimeZone.getTimeZone("UTC")), context,
                WidgetConfig.of(WidgetPreset.FUEL).copy(fuelButtons = false, hideSensitive = hide), summary, true, WidgetSize.S4X2, day, nowMs = nowMs,
            ).root,
        ).first { it.label.startsWith("Last") }
        assertEquals("4 days ago", tile(fuelSummary()).value)
        val none = fuelSummary().let { it.copy(bike = it.bike!!.copy(refuelAt = null)) }
        assertEquals("–", tile(none).value)
        assertEquals(WidgetText.BLANK, tile(fuelSummary(), hide = true).value)
        val today = fuelSummary().let { it.copy(bike = it.bike!!.copy(refuelAt = nowMs)) }
        assertEquals("Today", tile(today).value)
    }

    @Test
    fun `tall fuel widgets keep a tile row and drop the note when the buttons are on (#887)`() {
        val config = WidgetConfig(preset = "fuel", slots = oldFuelSlots, fuelButtons = true)
        val summary = fuelSummary().let { it.copy(bike = it.bike!!.copy(kmSinceRefuel = 120)) }
        for (size in listOf(WidgetSize.S4X2, WidgetSize.S4X3, WidgetSize.S4X4)) for (height in listOf(200, 220, 260)) for (scale in listOf(1f, 1.15f, 1.3f)) {
            val model = WidgetModels.build(WidgetText(context, false), context, config, summary, true, size, today, heightDp = height, fontScale = scale, nowMs = nowMs)
            val label = "$size $height dp x$scale"
            assertTrue(label, fuelCells(model.root).size >= 3)
            assertEquals(label, listOf(WidgetTarget.FilledUp), targets(model))
            assertFalse(label, all(model).contains("Plan a ride to see fuel and cost."))
        }
    }

    @Test
    fun `with no ride planned the buttons skip every ride-dependent tile and later tiles backfill (#887)`() {
        val summary = fuelSummary().let { it.copy(bike = it.bike!!.copy(kmSinceRefuel = 120)) }
        fun labels(config: WidgetConfig, size: WidgetSize) =
            fuelCells(WidgetModels.build(WidgetText(context, false), context, config, summary, true, size, today, nowMs = nowMs).root).map { it.label }
        // Default Fuel on 4x4: the Ride length and Ride day tiles are gone, the odometer stays.
        val all = labels(WidgetConfig.of(WidgetPreset.FUEL), WidgetSize.S4X4)
        assertFalse(all.toString(), all.any { it == "Ride length" || it == "Ride day" })
        assertTrue(all.toString(), all.contains("Odometer"))
        // 4x2 with ride tiles early in the list: later slots backfill.
        val custom = WidgetConfig(preset = "fuel", fuelButtons = true, slots = listOf("safe_range", "fuel_next_ride", "cost_next_ride", "refuel_stop", "next_ride_distance", "next_ride_day", "km_since_refuel", "tank_size"))
        assertEquals(listOf("Safe range", "Since refuel", "Tank size"), labels(custom, WidgetSize.S4X2))
    }
}
