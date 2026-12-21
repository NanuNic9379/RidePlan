package io.github.nanunic9379.rideplan.cockpit

/** The id of a cockpit widget: a stable key, never shown to the rider. */
@kotlin.jvm.JvmInline
value class WidgetId(val key: String)

/** How much room a surface gives a widget. */
enum class WidgetSize { COMPACT, STANDARD, EXPANDED }

/**
 * A known widget (#636): what it is called, the sizes it can have, where its value comes from and
 * how old it may be. Pure data: no Compose, no Android.
 *
 * [maxAgeMs]: older than this the value is no longer current; null = it does not age (a figure
 * the rider typed). [keepsStaleValue]: an old value is still worth showing with its age ("seen 3
 * min ago"); false = it is dropped to unavailable, because an old speed is not a speed.
 */
data class WidgetDefinition(
    val id: WidgetId,
    val sizes: Set<WidgetSize>,
    val sources: Set<CockpitSource>,
    val maxAgeMs: Long?,
    val keepsStaleValue: Boolean,
)

/** Initial widget ids (#636): only data the app really has today. */
object CockpitWidgets {
    val Speed = WidgetId("speed")
    val SpeedLimit = WidgetId("speed_limit")
    val NextTurn = WidgetId("next_turn")
    val RemainingDistance = WidgetId("remaining_distance")
    val RemainingTime = WidgetId("remaining_time")
    val Eta = WidgetId("eta")
    val NextStop = WidgetId("next_stop")
    val RangeLeft = WidgetId("range_left")
    val Battery = WidgetId("battery")
    val GroupRiders = WidgetId("group_riders")
    val Odometer = WidgetId("odometer")
    val NextMaintenance = WidgetId("next_maintenance")
}

/**
 * The widgets the cockpit knows. There is nothing for RPM, gear, engine temperature or tyre
 * pressure: the app has no source for them, and a widget without a source would show invented
 * numbers.
 */
object CockpitRegistry {
    /** A GPS fix is expected every second (every 3 s with the battery saver): older than this the speed is unknown. */
    const val GPS_MAX_AGE_MS = 6_000L

    /** Figures worked out from the position stay valid a little longer than the speed itself. */
    const val ROUTE_MAX_AGE_MS = 30_000L

    /** Friends send every 15-60 s; two minutes without news is "old" (the same as FriendsConfig). */
    const val GROUP_MAX_AGE_MS = 2 * 60_000L

    /** The phone battery is read about every minute. */
    const val DEVICE_MAX_AGE_MS = 5 * 60_000L

    private val all3 = WidgetSize.entries.toSet()
    private val compact = setOf(WidgetSize.COMPACT, WidgetSize.STANDARD)

    val widgets: List<WidgetDefinition> = listOf(
        WidgetDefinition(CockpitWidgets.Speed, all3, setOf(CockpitSource.GPS), GPS_MAX_AGE_MS, keepsStaleValue = false),
        WidgetDefinition(CockpitWidgets.SpeedLimit, compact, setOf(CockpitSource.ROUTE), GPS_MAX_AGE_MS, keepsStaleValue = false),
        WidgetDefinition(CockpitWidgets.NextTurn, all3, setOf(CockpitSource.ROUTE), ROUTE_MAX_AGE_MS, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.RemainingDistance, all3, setOf(CockpitSource.ROUTE), ROUTE_MAX_AGE_MS, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.RemainingTime, all3, setOf(CockpitSource.ROUTE), ROUTE_MAX_AGE_MS, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.Eta, all3, setOf(CockpitSource.ROUTE), ROUTE_MAX_AGE_MS, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.NextStop, all3, setOf(CockpitSource.ROUTE), ROUTE_MAX_AGE_MS, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.RangeLeft, all3, setOf(CockpitSource.GARAGE, CockpitSource.GPS), ROUTE_MAX_AGE_MS * 2, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.Battery, compact, setOf(CockpitSource.DEVICE), DEVICE_MAX_AGE_MS, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.GroupRiders, all3, setOf(CockpitSource.GROUP), GROUP_MAX_AGE_MS, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.Odometer, compact, setOf(CockpitSource.GARAGE), maxAgeMs = null, keepsStaleValue = true),
        WidgetDefinition(CockpitWidgets.NextMaintenance, all3, setOf(CockpitSource.GARAGE), maxAgeMs = null, keepsStaleValue = true),
    )

    private val byId = widgets.associateBy { it.id }

    fun definition(id: WidgetId): WidgetDefinition? = byId[id]
}

/**
 * The freshness rule, in one place (#636): an available value older than the widget's max age at
 * [nowMs] becomes stale (it keeps its value, to be shown with its age) or unavailable when the
 * widget does not keep old values. Everything else is returned as it is.
 */
fun <T> CockpitValue<T>.aged(nowMs: Long, definition: WidgetDefinition): CockpitValue<T> {
    val maxAge = definition.maxAgeMs ?: return this
    if (state != CockpitState.AVAILABLE) return this
    val age = ageMs(nowMs) ?: return this
    if (age <= maxAge) return this
    return if (definition.keepsStaleValue) toStale() else CockpitValue.unavailable()
}
