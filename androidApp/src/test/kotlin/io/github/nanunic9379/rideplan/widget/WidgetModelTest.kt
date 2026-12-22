package io.github.nanunic9379.rideplan.widget

import android.content.Context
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
        is WidgetNode.Col -> node.items.flatMap(::texts)
        is WidgetNode.Row -> node.items.flatMap(::texts)
        is WidgetNode.Gap -> emptyList()
    }

    private fun all(model: WidgetModel) = texts(model.root).filter { it.isNotEmpty() }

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
        assertEquals(WidgetNode.Button("Start ride"), build(config, null, size = WidgetSize.S2X1).root)
        assertTrue(all(build(config, null)).contains("Start ride"))
    }

    @Test
    fun `values come out in the language of the phone`() {
        val shown = all(build(WidgetConfig.of(WidgetPreset.LAST_RIDE), sample))
        assertTrue(shown.toString(), shown.containsAll(listOf("86.2 km", "2 h 05", "212 km")))
        val bike = all(build(WidgetConfig.of(WidgetPreset.BIKE), sample))
        assertTrue(bike.toString(), bike.containsAll(listOf("~12480 km", "~520 km")))
    }

    @Test
    fun `an empty profile shows honest empty states and no zeros`() {
        val empty = WidgetSummary()
        val shown = all(build(WidgetConfig.of(WidgetPreset.LAST_RIDE), empty)) + all(build(WidgetConfig.of(WidgetPreset.BIKE), empty)) +
            all(build(WidgetConfig.of(WidgetPreset.NEXT_RIDE), empty))
        assertTrue(shown.toString(), shown.containsAll(listOf("No rides yet", "No bike yet", "Nothing planned")))
        assertFalse(shown.toString(), shown.any { it.startsWith("0") || it == "~0 km" })
    }

    @Test
    fun `hide sensitive data blanks values but not the empty states`() {
        val config = WidgetConfig.of(WidgetPreset.LAST_RIDE).copy(hideSensitive = true)
        val shown = all(build(config, sample))
        assertTrue(shown.toString(), shown.contains("••"))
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
        val model = build(WidgetConfig.of(WidgetPreset.CUSTOM), sample)
        assertTrue(model.needsSetup)
        assertEquals(listOf("Tap to choose what this widget shows."), all(model))
    }

    @Test
    fun `the bike card is dark unless the rider picked a theme`() {
        assertEquals(WidgetTheme.DARK, build(WidgetConfig.of(WidgetPreset.BIKE), sample).theme)
        assertEquals(WidgetTheme.LIGHT, build(WidgetConfig.of(WidgetPreset.BIKE).copy(theme = "light"), sample).theme)
        assertEquals(WidgetTheme.WALLPAPER, build(WidgetConfig.of(WidgetPreset.LAST_RIDE), sample).theme)
    }

    @Test
    fun `the slots follow the size`() {
        val config = WidgetConfig.of(WidgetPreset.CUSTOM)
            .withSlot(0, WidgetSlot.KM_WEEK).withSlot(1, WidgetSlot.KM_MONTH).withSlot(2, WidgetSlot.KM_YEAR)
            .withSlot(3, WidgetSlot.TOTAL_RIDES).withSlot(4, WidgetSlot.BIKE_ODOMETER).withSlot(5, WidgetSlot.NEXT_SERVICE)
        fun labels(size: WidgetSize) = all(build(config, sample, size = size)).filter { it in listOf("This week", "This month", "This year", "Rides", "Odometer", "Next service") }
        assertEquals(1, labels(WidgetSize.S2X1).size)
        assertEquals(4, labels(WidgetSize.S2X2).size)
        assertEquals(4, labels(WidgetSize.S4X1).size)
        assertEquals(6, labels(WidgetSize.S4X2).size)
    }

    @Test
    fun `two widgets keep their own set up`() {
        val a = WidgetConfig.of(WidgetPreset.LAST_RIDE)
        val b = WidgetConfig.of(WidgetPreset.BIKE)
        assertFalse(all(build(a, sample)) == all(build(b, sample)))
    }
}
