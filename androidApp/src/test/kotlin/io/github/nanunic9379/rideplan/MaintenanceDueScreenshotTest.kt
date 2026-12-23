package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nanunic9379.rideplan.cockpit.MaintenanceInfo
import io.github.nanunic9379.rideplan.nav.RideMaintenanceLine
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ReminderLevel
import io.github.nanunic9379.rideplan.profile.ServiceLimit
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import io.github.nanunic9379.rideplan.widget.WidgetConfig
import io.github.nanunic9379.rideplan.widget.WidgetModels
import io.github.nanunic9379.rideplan.widget.WidgetPreview
import io.github.nanunic9379.rideplan.widget.WidgetPreviewData
import io.github.nanunic9379.rideplan.widget.WidgetSize
import io.github.nanunic9379.rideplan.widget.WidgetText
import io.github.nanunic9379.rideplan.widget.WidgetTheme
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
 * Maintenance due by date: the Next service widget slot in every state and the one line of the
 * Ride Display, light and dark, English and Italian.
 */
abstract class MaintenanceDueCases {
    abstract val lang: String
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val utc = java.util.TimeZone.getTimeZone("UTC")
    private val today = 20_000
    private val tolerance = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))

    private fun widgets(name: String, dark: Boolean) {
        val context = RuntimeEnvironment.getApplication()
        val base = WidgetPreviewData.sample(today, miles = false, updatedAt = today * 86_400_000L + 9 * 3_600_000L + 41 * 60_000L)
        fun summary(task: MaintenanceTask?, km: Int? = null, days: Int? = null) =
            base.copy(bike = base.bike!!.copy(serviceKmLeft = km, serviceDaysLeft = days, serviceTask = task))
        val states = listOf(
            summary(MaintenanceTask.ENGINE_OIL, km = 1_760),
            summary(MaintenanceTask.INSPECTION, days = 12),
            summary(MaintenanceTask.ROAD_TAX, days = 0),
            summary(MaintenanceTask.INSURANCE, days = -3),
            summary(MaintenanceTask.CHAIN_LUBE, km = -200),
            summary(null),
        )
        val config = WidgetConfig(preset = "custom", slots = listOf("next_service")).copy(theme = (if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT).id)
        val text = WidgetText(context, false, zone = utc)
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (size in listOf(WidgetSize.S2X1, WidgetSize.S4X1, WidgetSize.S2X2)) {
                        for (state in states) WidgetPreview(WidgetModels.build(text, context, config, state, true, size, today), size)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", tolerance)
    }

    private fun rideLines(name: String, dark: Boolean) {
        fun info(task: MaintenanceTask, level: ReminderLevel, limit: ServiceLimit) = MaintenanceInfo(task, (limit as? ServiceLimit.Km)?.left, (limit as? ServiceLimit.Days)?.left, level, limit)
        val lines = listOf(
            info(MaintenanceTask.INSPECTION, ReminderLevel.SOON, ServiceLimit.Days(12)),
            info(MaintenanceTask.ROAD_TAX, ReminderLevel.SOON, ServiceLimit.Days(0)),
            info(MaintenanceTask.CHAIN_LUBE, ReminderLevel.SOON, ServiceLimit.Km(260)),
            info(MaintenanceTask.INSURANCE, ReminderLevel.DUE, ServiceLimit.Days(-3)),
            info(MaintenanceTask.ENGINE_OIL, ReminderLevel.DUE, ServiceLimit.Km(-200)),
        )
        composeRule.setContent {
            RidePlanTheme(dark = dark) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (line in lines) RideMaintenanceLine(line)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name", tolerance)
    }

    @Test fun widgetLight() = widgets("maintenance-due-widget-light-$lang.png", dark = false)

    @Test fun widgetDark() = widgets("maintenance-due-widget-dark-$lang.png", dark = true)

    @Test fun rideLight() = rideLines("maintenance-due-ride-light-$lang.png", dark = false)

    @Test fun rideDark() = rideLines("maintenance-due-ride-dark-$lang.png", dark = true)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h2700dp-xxhdpi")
class EnglishMaintenanceDueTest : MaintenanceDueCases() {
    override val lang = "en"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "it-w411dp-h2700dp-xxhdpi")
class ItalianMaintenanceDueTest : MaintenanceDueCases() {
    override val lang = "it"
}
