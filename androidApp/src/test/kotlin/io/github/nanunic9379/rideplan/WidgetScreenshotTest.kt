package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import io.github.nanunic9379.rideplan.widget.PresetStep
import io.github.nanunic9379.rideplan.widget.SetupSurface
import io.github.nanunic9379.rideplan.widget.SlotStep
import io.github.nanunic9379.rideplan.widget.WidgetConfig
import io.github.nanunic9379.rideplan.widget.WidgetPlace
import io.github.nanunic9379.rideplan.widget.WidgetPlaces
import io.github.nanunic9379.rideplan.widget.WidgetSlot
import io.github.nanunic9379.rideplan.widget.WidgetSummary
import io.github.nanunic9379.rideplan.widget.WidgetTheme
import io.github.nanunic9379.rideplan.widget.WidgetModels
import io.github.nanunic9379.rideplan.widget.WidgetPreset
import io.github.nanunic9379.rideplan.widget.WidgetPreview
import io.github.nanunic9379.rideplan.widget.WidgetPreviewData
import io.github.nanunic9379.rideplan.widget.WidgetSize
import io.github.nanunic9379.rideplan.widget.WidgetText
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The launcher widget preview (#643) as the set-up screen draws it, every preset at 4x2 and 2x2.
 * The real widget is drawn by Glance from the same layout tree, so this is also its design check.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h2700dp-xxhdpi")
class WidgetScreenshotTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val utc = java.util.TimeZone.getTimeZone("UTC")

    /** 09:41 UTC on the example day: the header shows a fixed time. */
    private fun summary(today: Int): WidgetSummary {
        android.provider.Settings.System.putString(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        return sample24(today)
    }

    private fun sample24(today: Int) = WidgetPreviewData.sample(today, miles = false, updatedAt = today * 86_400_000L + 9 * 3_600_000L + 41 * 60_000L)

    private fun configFor(preset: WidgetPreset, dark: Boolean): WidgetConfig =
        WidgetConfig.of(preset).copy(theme = (if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT).id)

    private fun presets(name: String, dark: Boolean, sizes: List<WidgetSize>, fontScale: Float = 1f) {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val summary = summary(today)
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                RidePlanTheme(dark = dark) {
                    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (size in sizes) {
                            for (preset in WidgetPreset.entries.filter { it != WidgetPreset.PLACES }) {
                                val model = WidgetModels.build(WidgetText(context, false, zone = utc), context, configFor(preset, dark), summary, true, size, today, fontScale = fontScale)
                                WidgetPreview(model, size)
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", TOLERANCE)
    }

    /** Every preset at 4x2 and 2x2, light (#695). */
    @Test fun presetsLargeLight() = presets("widget-presets-large-light-en.png", dark = false, sizes = listOf(WidgetSize.S4X2, WidgetSize.S2X2))

    @Test fun presetsLargeDark() = presets("widget-presets-large-dark-en.png", dark = true, sizes = listOf(WidgetSize.S4X2, WidgetSize.S2X2))

    /** Every preset at 4x1 and 2x1. */
    @Test fun presetsSmallLight() = presets("widget-presets-small-light-en.png", dark = false, sizes = listOf(WidgetSize.S4X1, WidgetSize.S2X1))

    @Test fun presetsSmallDark() = presets("widget-presets-small-dark-en.png", dark = true, sizes = listOf(WidgetSize.S4X1, WidgetSize.S2X1))

    /** German has the longest labels (#748): every preset and size again. */
    @Test @Config(qualifiers = "de-w411dp-h2700dp-xxhdpi")
    fun presetsLargeLightDe() = presets("widget-presets-large-light-de.png", dark = false, sizes = listOf(WidgetSize.S4X2, WidgetSize.S2X2))

    @Test @Config(qualifiers = "de-w411dp-h2700dp-xxhdpi")
    fun presetsLargeDarkDe() = presets("widget-presets-large-dark-de.png", dark = true, sizes = listOf(WidgetSize.S4X2, WidgetSize.S2X2))

    @Test @Config(qualifiers = "de-w411dp-h2700dp-xxhdpi")
    fun presetsSmallLightDe() = presets("widget-presets-small-light-de.png", dark = false, sizes = listOf(WidgetSize.S4X1, WidgetSize.S2X1))

    /** Every preset at 4x3 and 4x4: the content fills the whole height (#759), at font scale 1 and 2. */
    private fun tall(size: WidgetSize, dark: Boolean, fontScale: Float, lang: String) =
        presets("widget-${size.name.removePrefix("S").lowercase()}-${if (dark) "dark" else "light"}-$lang${if (fontScale > 1f) "-x2" else ""}.png", dark, listOf(size), fontScale)

    @Test fun tall3Light() = tall(WidgetSize.S4X3, false, 1f, "en")
    @Test fun tall3Dark() = tall(WidgetSize.S4X3, true, 1f, "en")
    @Test fun tall4Light() = tall(WidgetSize.S4X4, false, 1f, "en")
    @Test fun tall4Dark() = tall(WidgetSize.S4X4, true, 1f, "en")
    @Test fun tall3LightX2() = tall(WidgetSize.S4X3, false, 2f, "en")
    @Test fun tall3DarkX2() = tall(WidgetSize.S4X3, true, 2f, "en")
    @Test fun tall4LightX2() = tall(WidgetSize.S4X4, false, 2f, "en")
    @Test fun tall4DarkX2() = tall(WidgetSize.S4X4, true, 2f, "en")

    @Test @Config(qualifiers = "de-w411dp-h2700dp-xxhdpi") fun tall3LightDe() = tall(WidgetSize.S4X3, false, 1f, "de")
    @Test @Config(qualifiers = "de-w411dp-h2700dp-xxhdpi") fun tall4LightDe() = tall(WidgetSize.S4X4, false, 1f, "de")
    @Test @Config(qualifiers = "de-w411dp-h2700dp-xxhdpi") fun tall3LightDeX2() = tall(WidgetSize.S4X3, false, 2f, "de")
    @Test @Config(qualifiers = "de-w411dp-h2700dp-xxhdpi") fun tall4LightDeX2() = tall(WidgetSize.S4X4, false, 2f, "de")

    /** Custom at 4x3 and 4x4: three and four rows of tiles, the unfilled ones as "+ Add" (#759). */
    private fun customTall(name: String, dark: Boolean) {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val summary = summary(today)
        val theme = (if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT).id
        val text = WidgetText(context, false, zone = utc)
        val filled = WidgetConfig.of(WidgetPreset.CUSTOM).withSlot(4, WidgetSlot.SAFE_RANGE).withSlot(5, WidgetSlot.TOTAL_RIDES).withSlot(6, WidgetSlot.KM_YEAR)
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (size in listOf(WidgetSize.S4X3, WidgetSize.S4X4)) {
                        for (config in listOf(WidgetConfig.of(WidgetPreset.CUSTOM), filled)) {
                            WidgetPreview(WidgetModels.build(text, context, config.copy(theme = theme), summary, true, size, today), size)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", TOLERANCE)
    }

    @Test fun customTallLight() = customTall("widget-custom-tall-light-en.png", dark = false)

    /** Fuel left with its buttons (#878): normal, reserve, undo, hidden figures and unknown, at 4x2, 4x1, 2x2 and 4x3. */
    private fun fuelTank(name: String, dark: Boolean) {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val now = today * 86_400_000L + 9 * 3_600_000L + 41 * 60_000L
        val base = summary(today)
        fun with(litres: Double?, reserve: Boolean = false, undo: Boolean = false) = base.copy(
            bike = base.bike!!.copy(
                fuelLitres = litres, fuelKm = litres?.let { (it * 17).toInt() }, fuelFraction = litres?.div(16.0), reserve = reserve,
                refuelAt = now - 4 * 86_400_000L, undoUntil = if (undo) now + 60_000 else null,
            ),
        )
        val theme = (if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT).id
        val text = WidgetText(context, false, zone = utc)
        fun model(data: WidgetSummary, size: WidgetSize, hide: Boolean = false) =
            WidgetModels.build(text, context, WidgetConfig.of(WidgetPreset.FUEL).copy(theme = theme, fuelButtons = true, hideSensitive = hide), data, true, size, today, nowMs = now)
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (size in listOf(WidgetSize.S4X2, WidgetSize.S4X1, WidgetSize.S2X2, WidgetSize.S4X3)) {
                        WidgetPreview(model(with(9.0), size), size)
                        WidgetPreview(model(with(2.0, reserve = true), size), size)
                    }
                    WidgetPreview(model(with(16.0, undo = true), WidgetSize.S4X2), WidgetSize.S4X2)
                    WidgetPreview(model(with(2.0, reserve = true), WidgetSize.S4X2, hide = true), WidgetSize.S4X2)
                    WidgetPreview(model(with(9.0), WidgetSize.S4X2, hide = true), WidgetSize.S4X2)
                    WidgetPreview(model(with(null), WidgetSize.S4X2), WidgetSize.S4X2)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", TOLERANCE)
    }

    /** A fuel widget placed before #878 (old tiles) with the buttons on and no ride planned, at 4x2 (#887). */
    @Test fun fuelOldTilesButtons() {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val now = today * 86_400_000L + 9 * 3_600_000L + 41 * 60_000L
        val base = summary(today)
        val data = base.copy(nextRide = null, bike = base.bike!!.copy(fuelLitres = 9.0, fuelKm = 153, fuelFraction = 0.5625, refuelAt = now - 4 * 86_400_000L))
        val old = listOf("safe_range", "fuel_next_ride", "cost_next_ride", "refuel_stop", "km_since_refuel", "tank_size", "next_ride_distance", "next_ride_day", "bike_odometer", "next_service")
        val text = WidgetText(context, false, zone = utc)
        composeRule.setContent {
            RidePlanTheme(dark = false) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val oldModel = WidgetModels.build(text, context, WidgetConfig(preset = "fuel", slots = old, theme = WidgetTheme.LIGHT.id, fuelButtons = true), data, true, WidgetSize.S4X2, today, nowMs = now)
                    WidgetPreview(oldModel, WidgetSize.S4X2)
                    val oldTall = WidgetModels.build(text, context, WidgetConfig(preset = "fuel", slots = old, theme = WidgetTheme.LIGHT.id, fuelButtons = true), data, true, WidgetSize.S4X3, today, nowMs = now)
                    WidgetPreview(oldTall, WidgetSize.S4X3)
                    val current = WidgetModels.build(text, context, WidgetConfig.of(WidgetPreset.FUEL).copy(theme = WidgetTheme.LIGHT.id), data, true, WidgetSize.S4X2, today, nowMs = now)
                    WidgetPreview(current, WidgetSize.S4X2)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/widget-fuel-old-tiles-light-en.png", TOLERANCE)
    }

    @Test fun fuelTankLight() = fuelTank("widget-fuel-tank-light-en.png", dark = false)

    @Test fun fuelTankDark() = fuelTank("widget-fuel-tank-dark-en.png", dark = true)

    @Test @Config(qualifiers = "de-w411dp-h4000dp-xxhdpi") fun fuelTankLightDe() = fuelTank("widget-fuel-tank-light-de.png", dark = false)

    /** Custom: the ready mix, one slot filled, none filled, and the fuel empty states (#695). */
    private fun customAndEmpty(name: String, dark: Boolean) {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val summary = summary(today)
        val theme = (if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT).id
        val text = WidgetText(context, false, zone = utc)
        fun model(config: WidgetConfig, data: WidgetSummary?, size: WidgetSize = WidgetSize.S4X2) =
            WidgetModels.build(text, context, config.copy(theme = theme), data, true, size, today)
        val noFuel = summary.copy(bike = summary.bike!!.copy(safeRangeKm = null, tankLitres = null), nextRide = summary.nextRide!!.copy(litres = null, cost = null))
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetPreview(model(WidgetConfig.of(WidgetPreset.CUSTOM), summary), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetConfig.of(WidgetPreset.CUSTOM), summary, WidgetSize.S4X1), WidgetSize.S4X1)
                    WidgetPreview(model(WidgetConfig(preset = "custom", slots = listOf("km_week")), summary), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetConfig(preset = "custom"), summary), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetConfig.of(WidgetPreset.FUEL), noFuel), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetConfig.of(WidgetPreset.FUEL), summary.copy(nextRide = null)), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetConfig.of(WidgetPreset.BIKE).copy(hideSensitive = true), summary), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetConfig.of(WidgetPreset.LAST_RIDE), null), WidgetSize.S4X2)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", TOLERANCE)
    }

    @Test fun customAndEmptyLight() = customAndEmpty("widget-custom-empty-light-en.png", dark = false)

    @Test fun customAndEmptyDark() = customAndEmpty("widget-custom-empty-dark-en.png", dark = true)

    /** The empty states a new rider, a gap in the bike facts, fuel with no ride, fuel not set up, a custom mix. */
    private fun emptyStates(name: String, dark: Boolean) {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val summary = summary(today)
        val theme = (if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT).id
        val text = WidgetText(context, false, zone = utc)
        val newRider = WidgetSummary(updatedAt = summary.updatedAt)
        val noPlan = summary.copy(bike = summary.bike!!.copy(serviceKmLeft = null, serviceTask = null))
        val noTank = summary.copy(bike = summary.bike!!.copy(safeRangeKm = null, tankLitres = null))
        val custom = WidgetConfig(preset = "custom", slots = listOf("bike_odometer", "km_week"))
        fun model(preset: WidgetPreset, data: WidgetSummary, size: WidgetSize) =
            WidgetModels.build(text, context, WidgetConfig.of(preset).copy(theme = theme), data, true, size, today)
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (size in listOf(WidgetSize.S2X1, WidgetSize.S2X2, WidgetSize.S4X1, WidgetSize.S4X2)) {
                        WidgetPreview(model(WidgetPreset.LAST_RIDE, newRider, size), size)
                    }
                    WidgetPreview(model(WidgetPreset.NEXT_RIDE, newRider, WidgetSize.S4X2), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetPreset.BIKE, newRider, WidgetSize.S2X1), WidgetSize.S2X1)
                    WidgetPreview(model(WidgetPreset.BIKE, noPlan, WidgetSize.S4X2), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetPreset.BIKE, noPlan, WidgetSize.S2X2), WidgetSize.S2X2)
                    WidgetPreview(model(WidgetPreset.FUEL, summary.copy(nextRide = null), WidgetSize.S4X2), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetPreset.FUEL, noTank, WidgetSize.S2X1), WidgetSize.S2X1)
                    WidgetPreview(model(WidgetPreset.FUEL, noTank, WidgetSize.S2X2), WidgetSize.S2X2)
                    WidgetPreview(WidgetModels.build(text, context, custom.copy(theme = theme), newRider, true, WidgetSize.S4X2, today), WidgetSize.S4X2)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", TOLERANCE)
    }

    @Test fun emptyStatesLight() = emptyStates("widget-empty-states-light-en.png", dark = false)

    @Test fun emptyStatesDark() = emptyStates("widget-empty-states-dark-en.png", dark = true)

    /** Step 2: the live preview on top and the catalogue grouped by category, with a Fuel group (#695). */
    private fun picker(name: String, dark: Boolean) {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val summary = summary(today)
        val config = WidgetConfig.of(WidgetPreset.CUSTOM).withSlot(3, WidgetSlot.SAFE_RANGE)
        val text = WidgetText(context, false, zone = utc)
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                androidx.compose.foundation.layout.Box(Modifier.height(1500.dp)) { SetupSurface {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.widget_setup_title), style = MaterialTheme.typography.titleLarge)
                        WidgetPreview(WidgetModels.build(text, context, config.copy(theme = (if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT).id), summary, true, WidgetSize.S4X2, today), WidgetSize.S4X2)
                        SlotStep(text, config, summary, today, 2, {}, {})
                    }
                } }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", TOLERANCE)
    }

    @Test fun pickerLight() = picker("widget-picker-light-en.png", dark = false)

    @Test fun pickerDark() = picker("widget-picker-dark-en.png", dark = true)

    /** The set-up screen in dark mode (#695 feedback): the title and the intro must be light on the dark background. */
    @Test
    fun setupDark() {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val summary = WidgetPreviewData.sample(today, miles = false)
        val config = WidgetConfig.of(WidgetPreset.BIKE)
        composeRule.setContent {
            RidePlanTheme(dark = true) {
                androidx.compose.foundation.layout.Box(Modifier.height(780.dp)) { SetupSurface {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(stringResource(R.string.widget_setup_title), style = MaterialTheme.typography.headlineSmall)
                        WidgetPreview(WidgetModels.build(WidgetText(context, false), context, config, summary, true, WidgetSize.S4X2, today), WidgetSize.S4X2)
                        PresetStep(WidgetText(context, false), config) {}
                    }
                } }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/widget-setup-dark-en.png", TOLERANCE)
    }

    /** The Places widget (#755): every size, then empty, names hidden and the switch off, at 4x2 and 4x1. */
    private fun places(name: String, dark: Boolean) {
        val context = RuntimeEnvironment.getApplication()
        val today = 20_000
        val theme = (if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT).id
        val text = WidgetText(context, false, zone = utc)
        val saved = WidgetPlaces(
            enabled = true,
            places = listOf(
                WidgetPlace("a", "Home", "home"), WidgetPlace("b", "Work", "work"), WidgetPlace("c", "Garage", "garage"),
                WidgetPlace("d", "Lake Garda viewpoint", "viewpoint"), WidgetPlace("e", "Mario's", "food"), WidgetPlace("f", "Sunday loop", "star"), WidgetPlace("g", "Campsite", "pin"),
            ),
        )
        val config = WidgetConfig.of(WidgetPreset.PLACES).copy(theme = theme)
        fun model(size: WidgetSize, data: WidgetPlaces? = saved, cfg: WidgetConfig = config) =
            WidgetModels.build(text, context, cfg, null, false, size, today, places = data)
        val custom = WidgetConfig.of(WidgetPreset.CUSTOM).copy(theme = theme, slots = listOf("place:a", "km_week", "place_next", "km_month", "place_next", "bike_odometer"))
        val summary = summary(today)
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (size in WidgetSize.entries) WidgetPreview(model(size), size)
                    WidgetPreview(model(WidgetSize.S4X2, WidgetPlaces(enabled = true)), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetSize.S2X1, WidgetPlaces(enabled = true)), WidgetSize.S2X1)
                    WidgetPreview(model(WidgetSize.S4X2, cfg = config.copy(hidePlaceNames = true)), WidgetSize.S4X2)
                    WidgetPreview(model(WidgetSize.S4X1, cfg = config.copy(hidePlaceNames = true)), WidgetSize.S4X1)
                    WidgetPreview(model(WidgetSize.S4X2, WidgetPlaces(enabled = false)), WidgetSize.S4X2)
                    WidgetPreview(WidgetModels.build(text, context, custom, summary, true, WidgetSize.S4X2, today, places = saved), WidgetSize.S4X2)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", TOLERANCE)
    }

    @Test fun placesLight() = places("widget-places-light-en.png", dark = false)

    @Test fun placesDark() = places("widget-places-dark-en.png", dark = true)

    private companion object {
        val TOLERANCE = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    }
}
