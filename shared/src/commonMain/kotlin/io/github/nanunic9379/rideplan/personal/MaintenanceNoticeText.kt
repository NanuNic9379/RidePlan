package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.profile.MaintenanceNotice
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ReminderLevel
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.resources.*
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.math.roundToInt

/** The words of a maintenance notice (#611), written where the platform notification can ask for them. */
class MaintenanceNoticeText(val title: String, val body: String, val snooze: String)

private suspend fun taskName(task: MaintenanceTask): String = getString(
    when (task) {
        MaintenanceTask.CHAIN_LUBE -> Res.string.maintenance_chain_lube
        MaintenanceTask.CHAIN_TENSION -> Res.string.maintenance_chain_tension
        MaintenanceTask.SHAFT_OIL -> Res.string.maintenance_shaft_oil
        MaintenanceTask.BELT_CHECK -> Res.string.maintenance_belt_check
        MaintenanceTask.ENGINE_OIL -> Res.string.maintenance_engine_oil
        MaintenanceTask.TIRES -> Res.string.maintenance_tires
        MaintenanceTask.BRAKE_PADS -> Res.string.maintenance_brake_pads
        MaintenanceTask.BRAKE_FLUID -> Res.string.maintenance_brake_fluid
        MaintenanceTask.COOLANT -> Res.string.maintenance_coolant
        MaintenanceTask.GENERAL_SERVICE -> Res.string.maintenance_general
        MaintenanceTask.SPARK_PLUGS -> Res.string.maintenance_spark_plugs
        MaintenanceTask.AIR_FILTER -> Res.string.maintenance_air_filter
        MaintenanceTask.VALVES -> Res.string.maintenance_valves
        MaintenanceTask.FORK_OIL -> Res.string.maintenance_fork_oil
        MaintenanceTask.BATTERY -> Res.string.maintenance_battery
        MaintenanceTask.INSPECTION -> Res.string.maintenance_inspection
        MaintenanceTask.INSURANCE -> Res.string.maintenance_insurance
        MaintenanceTask.ROAD_TAX -> Res.string.maintenance_road_tax
    },
)

private fun distance(km: Int, units: Units): String {
    val shown = units.of(km.toDouble()).roundToInt()
    val rounded = if (abs(shown) >= 200) (shown / 10.0).roundToInt() * 10 else shown
    return "$rounded ${units.symbol}"
}

/** Title ("Engine oil: coming up"), body (bike, odometer, how far) and the snooze action of [notice]. */
suspend fun maintenanceNoticeText(notice: MaintenanceNotice, units: Units): MaintenanceNoticeText {
    val title = getString(
        if (notice.level == ReminderLevel.DUE) Res.string.mnt_notice_due_title else Res.string.mnt_notice_soon_title,
        taskName(notice.task),
    )
    val km = notice.kmLeft
    val days = notice.daysLeft
    // Whichever limit exists says how far; with both, the km (the notice came with a ride).
    val left = when {
        km != null -> if (km >= 0) getString(Res.string.mnt_in_km, distance(km, units)) else getString(Res.string.mnt_over_km, distance(-km, units))
        days != null -> if (days >= 0) getPluralString(Res.plurals.mnt_days_left, days, days) else getPluralString(Res.plurals.mnt_days_over, -days, -days)
        else -> ""
    }
    val body = getString(Res.string.mnt_notice_body, notice.bikeName, distance(notice.odometerKm, units), left)
    return MaintenanceNoticeText(title, body, getString(Res.string.mnt_action_snooze, distance(io.github.nanunic9379.rideplan.profile.SNOOZE_KM, units)))
}
