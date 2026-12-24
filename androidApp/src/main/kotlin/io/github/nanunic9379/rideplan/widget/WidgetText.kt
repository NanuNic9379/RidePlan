package io.github.nanunic9379.rideplan.widget

import android.content.Context
import android.text.format.DateFormat
import io.github.nanunic9379.rideplan.R
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.NBSP
import io.github.nanunic9379.rideplan.profile.ServiceLimit
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.symbol
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** The words of a widget: its values in the rider's language and units, and its empty states. */
class WidgetText(
    private val context: Context,
    private val miles: Boolean,
    private val locale: Locale = Locale.getDefault(),
    private val zone: TimeZone = TimeZone.getDefault(),
) {
    private val units = if (miles) Units.MILES else Units.KM
    private val comma = Measures.decimalComma(locale.language)

    /** The label of [slot]; [short] gives the one-word form for the 2x2 widget, when there is one (#748). */
    fun label(slot: WidgetSlot?, short: Boolean = false): String {
        if (short) shortLabel(slot)?.let { return context.getString(it) }
        return context.getString(fullLabel(slot))
    }

    private fun shortLabel(slot: WidgetSlot?): Int? = when (slot) {
        WidgetSlot.LAST_RIDE_DISTANCE -> R.string.widget_slot_last_ride_distance_short
        WidgetSlot.LAST_RIDE_DATE -> R.string.widget_slot_last_ride_date_short
        WidgetSlot.KM_WEEK -> R.string.widget_slot_km_week_short
        WidgetSlot.KM_MONTH -> R.string.widget_slot_km_month_short
        WidgetSlot.KM_YEAR -> R.string.widget_slot_km_year_short
        WidgetSlot.BIKE_ODOMETER -> R.string.widget_slot_bike_odometer_short
        WidgetSlot.NEXT_SERVICE -> R.string.widget_slot_next_service_short
        WidgetSlot.FUEL_LEFT -> R.string.widget_slot_fuel_left_short
        WidgetSlot.KM_LEFT -> R.string.widget_slot_km_left_short
        WidgetSlot.LAST_REFUEL -> R.string.widget_slot_last_refuel_short
        WidgetSlot.SAFE_RANGE -> R.string.widget_slot_safe_range_short
        WidgetSlot.FUEL_NEXT_RIDE -> R.string.widget_slot_fuel_next_ride_short
        WidgetSlot.COST_NEXT_RIDE -> R.string.widget_slot_cost_next_ride_short
        WidgetSlot.REFUEL_STOP -> R.string.widget_slot_refuel_stop_short
        WidgetSlot.KM_SINCE_REFUEL -> R.string.widget_slot_km_since_refuel_short
        WidgetSlot.NEXT_RIDE_NAME -> R.string.widget_slot_next_ride_name_short
        WidgetSlot.NEXT_RIDE_DISTANCE -> R.string.widget_slot_next_ride_distance_short
        WidgetSlot.NEXT_RIDE_DAY -> R.string.widget_slot_next_ride_day_short
        else -> null
    }

    private fun fullLabel(slot: WidgetSlot?): Int =
        when (slot) {
            WidgetSlot.LAST_RIDE_DISTANCE -> R.string.widget_slot_last_ride_distance
            WidgetSlot.LAST_RIDE_DURATION -> R.string.widget_slot_last_ride_duration
            WidgetSlot.LAST_RIDE_DATE -> R.string.widget_slot_last_ride_date
            WidgetSlot.KM_WEEK -> R.string.widget_slot_km_week
            WidgetSlot.KM_MONTH -> R.string.widget_slot_km_month
            WidgetSlot.KM_YEAR -> R.string.widget_slot_km_year
            WidgetSlot.TOTAL_RIDES -> R.string.widget_slot_total_rides
            WidgetSlot.BIKE_ODOMETER -> R.string.widget_slot_bike_odometer
            WidgetSlot.NEXT_SERVICE -> R.string.widget_slot_next_service
            WidgetSlot.FUEL_LEFT -> R.string.widget_slot_fuel_left
            WidgetSlot.KM_LEFT -> R.string.widget_slot_km_left
            WidgetSlot.LAST_REFUEL -> R.string.widget_slot_last_refuel
            WidgetSlot.SAFE_RANGE -> R.string.widget_slot_safe_range
            WidgetSlot.FUEL_NEXT_RIDE -> R.string.widget_slot_fuel_next_ride
            WidgetSlot.COST_NEXT_RIDE -> R.string.widget_slot_cost_next_ride
            WidgetSlot.REFUEL_STOP -> R.string.widget_slot_refuel_stop
            WidgetSlot.KM_SINCE_REFUEL -> R.string.widget_slot_km_since_refuel
            WidgetSlot.TANK_SIZE -> R.string.widget_slot_tank_size
            WidgetSlot.NEXT_RIDE_NAME -> R.string.widget_slot_next_ride_name
            WidgetSlot.NEXT_RIDE_DISTANCE -> R.string.widget_slot_next_ride_distance
            WidgetSlot.NEXT_RIDE_DAY -> R.string.widget_slot_next_ride_day
            WidgetSlot.PLACE_NEXT -> R.string.widget_slot_place_next
            null -> R.string.widget_slot_unknown
        }


    fun group(group: WidgetSlotGroup): String = context.getString(
        when (group) {
            WidgetSlotGroup.RIDES -> R.string.widget_group_rides
            WidgetSlotGroup.TOTALS -> R.string.widget_group_totals
            WidgetSlotGroup.BIKE -> R.string.widget_group_bike
            WidgetSlotGroup.FUEL -> R.string.widget_group_fuel
            WidgetSlotGroup.NEXT_RIDE -> R.string.widget_group_next_ride
            WidgetSlotGroup.PLACES -> R.string.widget_group_places
        },
    )

    fun preset(preset: WidgetPreset): String = context.getString(
        when (preset) {
            WidgetPreset.START -> R.string.widget_preset_start
            WidgetPreset.LAST_RIDE -> R.string.widget_preset_last_ride
            WidgetPreset.NEXT_RIDE -> R.string.widget_preset_next_ride
            WidgetPreset.BIKE -> R.string.widget_preset_bike
            WidgetPreset.FUEL -> R.string.widget_preset_fuel
            WidgetPreset.CUSTOM -> R.string.widget_preset_custom
            WidgetPreset.PLACES -> R.string.widget_preset_places
        },
    )

    fun presetNote(preset: WidgetPreset): String = context.getString(
        when (preset) {
            WidgetPreset.START -> R.string.widget_preset_start_note
            WidgetPreset.LAST_RIDE -> R.string.widget_preset_last_ride_note
            WidgetPreset.NEXT_RIDE -> R.string.widget_preset_next_ride_note
            WidgetPreset.BIKE -> R.string.widget_preset_bike_note
            WidgetPreset.FUEL -> R.string.widget_preset_fuel_note
            WidgetPreset.CUSTOM -> R.string.widget_preset_custom_note
            WidgetPreset.PLACES -> R.string.widget_preset_places_note
        },
    )

    fun tap(tap: WidgetTap): String = context.getString(
        when (tap) {
            WidgetTap.OPEN_APP -> R.string.widget_tap_app
            WidgetTap.START_RIDE -> R.string.widget_tap_start
            WidgetTap.NEXT_RIDE -> R.string.widget_tap_next_ride
            WidgetTap.GARAGE -> R.string.widget_tap_garage
        },
    )

    fun tapNote(tap: WidgetTap): String = context.getString(
        when (tap) {
            WidgetTap.OPEN_APP -> R.string.widget_tap_app_note
            WidgetTap.START_RIDE -> R.string.widget_tap_start_note
            WidgetTap.NEXT_RIDE -> R.string.widget_tap_next_ride_note
            WidgetTap.GARAGE -> R.string.widget_tap_garage_note
        },
    )

    fun theme(theme: WidgetTheme): String = context.getString(
        when (theme) {
            WidgetTheme.LIGHT -> R.string.widget_theme_light
            WidgetTheme.DARK -> R.string.widget_theme_dark
            WidgetTheme.WALLPAPER -> R.string.widget_theme_wallpaper
        },
    )

    /** The value of [slot] as the widget shows it; [hidden] blanks real values, never an honest empty state. */
    fun value(slot: WidgetSlot?, value: WidgetValue, today: Int, hidden: Boolean, short: Boolean = false): String {
        if (value is WidgetValue.Empty) return empty(value.reason)
        // "Reserve" is a state, not a figure: it stays when the figures are hidden (#878).
        if (value is WidgetValue.FuelLeft && value.reserve) return context.getString(R.string.widget_reserve)
        if (hidden) return BLANK
        return when (value) {
            is WidgetValue.Distance -> distance(slot, value)
            is WidgetValue.Duration -> duration(value.seconds)
            is WidgetValue.Day -> day(value.epochDay, today)
            is WidgetValue.Refueled -> refueled(value.atMillis, today)
            is WidgetValue.Count -> value.n.toString()
            is WidgetValue.Text -> value.text
            WidgetValue.PlannedRide -> context.getString(if (short) R.string.widget_planned_ride_short else R.string.widget_planned_ride)
            is WidgetValue.Litres -> litres(value)
            is WidgetValue.FuelLeft -> litres(WidgetValue.Litres(value.litres))
            is WidgetValue.Cost -> context.getString(R.string.widget_cost, cost(value.eur))
            is WidgetValue.RefuelStop -> context.getString(if (value.needed) R.string.widget_refuel_needed else R.string.widget_refuel_not_needed)
            is WidgetValue.Service -> service(value)
            is WidgetValue.Empty -> empty(value.reason)
        }
    }

    /** The item of the next-service slot, with "Overdue" in words when it is late (colour is never the only signal). */
    fun serviceLabel(value: WidgetValue.Service): String {
        val task = context.getString(taskName(value.task))
        return if (value.overdue) "${context.getString(R.string.widget_svc_overdue)} · $task" else task
    }

    /** How long is left ("in 12 days", "Due today", "in 1,760 km") or how late it is ("3 days ago", "200 km ago"). */
    private fun service(value: WidgetValue.Service): String = when (val limit = value.limit) {
        is ServiceLimit.Days -> when {
            limit.left > 0 -> context.resources.getQuantityString(R.plurals.widget_svc_days_left, limit.left, limit.left)
            limit.left == 0 -> context.getString(R.string.widget_svc_today)
            else -> context.resources.getQuantityString(R.plurals.widget_svc_days_ago, -limit.left, -limit.left)
        }
        is ServiceLimit.Km -> when {
            limit.left > 0 -> context.getString(R.string.widget_svc_km_left, Measures.roundDistance(limit.left.toDouble(), units))
            limit.left == 0 -> context.getString(R.string.widget_service_due)
            else -> context.getString(R.string.widget_svc_km_ago, Measures.roundDistance(-limit.left.toDouble(), units))
        }
    }

    private fun taskName(task: MaintenanceTask): Int = when (task) {
        MaintenanceTask.CHAIN_LUBE -> R.string.widget_task_chain_lube
        MaintenanceTask.CHAIN_TENSION -> R.string.widget_task_chain_tension
        MaintenanceTask.SHAFT_OIL -> R.string.widget_task_shaft_oil
        MaintenanceTask.BELT_CHECK -> R.string.widget_task_belt_check
        MaintenanceTask.ENGINE_OIL -> R.string.widget_task_engine_oil
        MaintenanceTask.TIRES -> R.string.widget_task_tires
        MaintenanceTask.BRAKE_PADS -> R.string.widget_task_brake_pads
        MaintenanceTask.BRAKE_FLUID -> R.string.widget_task_brake_fluid
        MaintenanceTask.COOLANT -> R.string.widget_task_coolant
        MaintenanceTask.GENERAL_SERVICE -> R.string.widget_task_general
        MaintenanceTask.SPARK_PLUGS -> R.string.widget_task_spark_plugs
        MaintenanceTask.AIR_FILTER -> R.string.widget_task_air_filter
        MaintenanceTask.VALVES -> R.string.widget_task_valves
        MaintenanceTask.FORK_OIL -> R.string.widget_task_fork_oil
        MaintenanceTask.BATTERY -> R.string.widget_task_battery
        MaintenanceTask.INSPECTION -> R.string.widget_task_inspection
        MaintenanceTask.INSURANCE -> R.string.widget_task_insurance
        MaintenanceTask.ROAD_TAX -> R.string.widget_task_road_tax
    }

    fun empty(reason: WidgetEmpty): String = context.getString(
        when (reason) {
            WidgetEmpty.NO_RIDES -> R.string.widget_empty_rides
            WidgetEmpty.NOTHING_PLANNED -> R.string.widget_empty_planned
            WidgetEmpty.NO_BIKE -> R.string.widget_empty_bike
            WidgetEmpty.NO_SERVICE -> R.string.widget_empty_service
            WidgetEmpty.UNKNOWN_SLOT -> R.string.widget_empty_unknown
            WidgetEmpty.NO_FUEL_DATA -> R.string.widget_empty_fuel
            WidgetEmpty.NO_PRICE -> R.string.widget_empty_price
            WidgetEmpty.NO_NEXT_RIDE -> R.string.widget_empty_next_ride
            WidgetEmpty.NO_REFUEL -> R.string.widget_empty_refuel
            WidgetEmpty.NO_ESTIMATE -> R.string.widget_empty_estimate
        },
    )

    /** The spoken form of a dashed slot: "Next service: No service plan". */
    fun emptyDescribed(label: String, reason: WidgetEmpty): String =
        context.getString(R.string.widget_empty_described, label, if (reason == WidgetEmpty.NO_ESTIMATE) context.getString(R.string.widget_empty_estimate_spoken) else empty(reason))

    /** The one action of a collapsed widget. */
    fun action(action: WidgetEmptyAction): String = context.getString(
        when (action) {
            WidgetEmptyAction.PLAN_FIRST_RIDE -> R.string.widget_action_plan_first
            WidgetEmptyAction.PLAN_RIDE -> R.string.widget_action_plan
            WidgetEmptyAction.ADD_BIKE -> R.string.widget_action_add_bike
            WidgetEmptyAction.SET_UP_GARAGE -> R.string.widget_empty_fuel
        },
    )

    /** The one line that replaces a whole group of details missing for [reason]; null when there is no such line (dashes then). */
    fun groupLine(reason: WidgetEmpty): String? = when (reason) {
        WidgetEmpty.NO_NEXT_RIDE, WidgetEmpty.NOTHING_PLANNED -> context.getString(R.string.widget_group_plan_fuel)
        else -> null
    }

    private fun distance(slot: WidgetSlot?, value: WidgetValue.Distance): String {
        // The last ride is told to the tenth ("86.2 km"); totals and estimates in whole numbers.
        val oneRide = slot == WidgetSlot.LAST_RIDE_DISTANCE
        val text = when {
            value.estimate -> Measures.roundDistance(value.km, units)
            oneRide -> "${Measures.number(units.of(value.km), 1, comma)} ${units.symbol}"
            else -> Measures.distance(value.km, units, comma)
        }
        return if (value.estimate) "~$text" else text
    }

    private fun litres(value: WidgetValue.Litres): String {
        val text = "${Measures.number(value.litres, 1, comma)}${NBSP}L"
        return if (value.estimate) "~$text" else text
    }

    /** Whole euros from 10 up, one decimal below: "~€ 14", "~€ 7.9". */
    private fun cost(eur: Double): String = Measures.number(eur, if (eur < 10) 1 else 0, comma)

    private fun duration(seconds: Int): String {
        val minutes = (seconds + 30) / 60
        return if (minutes < 60) context.getString(R.string.widget_minutes, minutes)
        else context.getString(R.string.widget_hours_minutes, minutes / 60, minutes % 60)
    }

    /** "Today", "Tomorrow", "In 3 days" or "14 Dec" in the phone's language. */
    fun day(epochDay: Int, today: Int): String = when {
        epochDay == today -> context.getString(R.string.widget_today)
        epochDay == today + 1 -> context.getString(R.string.widget_tomorrow)
        epochDay in today + 2..today + 6 -> context.getString(R.string.widget_in_days, epochDay - today)
        else -> dayShort(epochDay)
    }

    private fun dayShort(epochDay: Int): String = formatDay(epochDay, "dMMM")

    /** "Thu 24 Dec": the day of a planned ride in the header. */
    fun dayLong(epochDay: Int): String = formatDay(epochDay, "EEEdMMM")

    private fun formatDay(epochDay: Int, skeleton: String): String =
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(epochDay * 86_400_000L)

    /** The time the summary was saved, in the phone's 12 or 24 hour style. */
    fun time(epochMillis: Long): String =
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm"), locale)
            .apply { timeZone = zone }
            .format(epochMillis)

    /** "Filled up today", "Filled up yesterday", "Filled up 4 days ago": the header of the fuel widget (#878). */
    fun filledAgo(refuelAt: Long, nowMs: Long): String {
        val days = (((nowMs + zone.getOffset(nowMs)).floorDiv(86_400_000L)) - ((refuelAt + zone.getOffset(refuelAt)).floorDiv(86_400_000L))).toInt().coerceAtLeast(0)
        return when (days) {
            0 -> context.getString(R.string.widget_filled_today)
            1 -> context.getString(R.string.widget_filled_yesterday)
            else -> context.getString(R.string.widget_filled_days, days)
        }
    }

    /** "Today", "Yesterday", "4 days ago" or the date from two weeks on: the value of the last-refuel tile (#887). */
    private fun refueled(atMillis: Long, today: Int): String {
        val epochDay = ((atMillis + zone.getOffset(atMillis)).floorDiv(86_400_000L)).toInt()
        val days = (today - epochDay).coerceAtLeast(0)
        return when {
            days == 0 -> context.getString(R.string.widget_today)
            days == 1 -> context.getString(R.string.widget_last_refuel_yesterday)
            days < 14 -> context.getString(R.string.widget_last_refuel_days, days)
            else -> dayShort(epochDay)
        }
    }

    fun estimatedMark(): String = context.getString(R.string.widget_est_mark)

    companion object {
        /** Shown instead of a value when the data is hidden. */
        const val BLANK = "••••"
    }
}
