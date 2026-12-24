package io.github.nanunic9379.rideplan.widget

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The starting points offered when a launcher widget is placed (#643). Only a starting point for the slots.
 * The first slots are what a 4x2 widget shows; the later ones fill the extra rows of a taller widget.
 */
enum class WidgetPreset(val id: String, val slots: List<WidgetSlot>, val tap: WidgetTap) {
    START("start", listOf(WidgetSlot.LAST_RIDE_DISTANCE, WidgetSlot.KM_WEEK, WidgetSlot.KM_MONTH, WidgetSlot.KM_YEAR, WidgetSlot.TOTAL_RIDES, WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE, WidgetSlot.LAST_RIDE_DURATION, WidgetSlot.LAST_RIDE_DATE), WidgetTap.START_RIDE),
    LAST_RIDE("last_ride", listOf(WidgetSlot.LAST_RIDE_DISTANCE, WidgetSlot.LAST_RIDE_DURATION, WidgetSlot.LAST_RIDE_DATE, WidgetSlot.KM_MONTH, WidgetSlot.KM_WEEK, WidgetSlot.KM_YEAR, WidgetSlot.TOTAL_RIDES, WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE, WidgetSlot.SAFE_RANGE), WidgetTap.OPEN_APP),
    NEXT_RIDE("next_ride", listOf(WidgetSlot.NEXT_RIDE_DISTANCE, WidgetSlot.NEXT_RIDE_DAY, WidgetSlot.NEXT_RIDE_NAME, WidgetSlot.FUEL_NEXT_RIDE, WidgetSlot.COST_NEXT_RIDE, WidgetSlot.REFUEL_STOP, WidgetSlot.SAFE_RANGE, WidgetSlot.KM_SINCE_REFUEL, WidgetSlot.TANK_SIZE, WidgetSlot.BIKE_ODOMETER), WidgetTap.NEXT_RIDE),
    BIKE("bike", listOf(WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE, WidgetSlot.LAST_RIDE_DISTANCE, WidgetSlot.LAST_RIDE_DURATION, WidgetSlot.KM_WEEK, WidgetSlot.KM_MONTH, WidgetSlot.KM_YEAR, WidgetSlot.TOTAL_RIDES, WidgetSlot.SAFE_RANGE, WidgetSlot.KM_SINCE_REFUEL), WidgetTap.GARAGE),

    /** Range, fuel and cost of the next ride and whether it needs a stop (#695): numbers only, no places. */
    FUEL("fuel", listOf(WidgetSlot.FUEL_LEFT, WidgetSlot.KM_LEFT, WidgetSlot.LAST_REFUEL, WidgetSlot.SAFE_RANGE, WidgetSlot.FUEL_NEXT_RIDE, WidgetSlot.COST_NEXT_RIDE, WidgetSlot.REFUEL_STOP, WidgetSlot.KM_SINCE_REFUEL, WidgetSlot.TANK_SIZE, WidgetSlot.NEXT_RIDE_DISTANCE, WidgetSlot.NEXT_RIDE_DAY, WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE), WidgetTap.GARAGE),

    /**
     * "Go to" tiles (#755): the saved places in the order of the Home row, one tap each. The slots only mark
     * how many tiles a taller widget may show; which place each one is comes from [WidgetPlaceLayout].
     */
    PLACES("places", List(WIDGET_MAX_SLOTS) { WidgetSlot.PLACE_NEXT }, WidgetTap.OPEN_APP),

    /** A realistic mix to start from; the rider changes any slot, and an unfilled one shows "+ Add". */
    CUSTOM("custom", listOf(WidgetSlot.KM_WEEK, WidgetSlot.KM_MONTH, WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE), WidgetTap.OPEN_APP);

    companion object {
        /** An unknown id (a newer version wrote it) is [CUSTOM], never a crash. */
        fun of(id: String?): WidgetPreset = entries.firstOrNull { it.id == id } ?: CUSTOM
    }
}

/** Where the widget's data comes from, grouped as in the picker. */
enum class WidgetSlotGroup {
    RIDES, TOTALS, BIKE, FUEL, NEXT_RIDE,

    /** "Go to" (#755): a tile that starts a trip to a saved place. */
    PLACES,
}

/**
 * One piece of data a slot can show (#643): only what the app really has, and never a place, a
 * route preview or a position. The [id] is what is saved, so it never changes.
 */
enum class WidgetSlot(val id: String, val group: WidgetSlotGroup) {
    LAST_RIDE_DISTANCE("last_ride_distance", WidgetSlotGroup.RIDES),
    LAST_RIDE_DURATION("last_ride_duration", WidgetSlotGroup.RIDES),
    LAST_RIDE_DATE("last_ride_date", WidgetSlotGroup.RIDES),
    KM_WEEK("km_week", WidgetSlotGroup.TOTALS),
    KM_MONTH("km_month", WidgetSlotGroup.TOTALS),
    KM_YEAR("km_year", WidgetSlotGroup.TOTALS),
    TOTAL_RIDES("total_rides", WidgetSlotGroup.TOTALS),
    BIKE_ODOMETER("bike_odometer", WidgetSlotGroup.BIKE),
    NEXT_SERVICE("next_service", WidgetSlotGroup.BIKE),
    /** Litres left in the tank, worked out from the last fill-up (#878): "Reserve" at the reserve level, "–" when it cannot be worked out. */
    FUEL_LEFT("fuel_left", WidgetSlotGroup.FUEL),

    /** Km the estimated fuel still takes the bike (the cautious 85% of the range). */
    KM_LEFT("km_left", WidgetSlotGroup.FUEL),

    /** When the last fill-up was (#887): "Today", "2 days ago" or the date; "–" when none is known. */
    LAST_REFUEL("last_refuel", WidgetSlotGroup.FUEL),
    SAFE_RANGE("safe_range", WidgetSlotGroup.FUEL),
    FUEL_NEXT_RIDE("fuel_next_ride", WidgetSlotGroup.FUEL),
    COST_NEXT_RIDE("cost_next_ride", WidgetSlotGroup.FUEL),
    REFUEL_STOP("refuel_stop", WidgetSlotGroup.FUEL),
    KM_SINCE_REFUEL("km_since_refuel", WidgetSlotGroup.FUEL),
    TANK_SIZE("tank_size", WidgetSlotGroup.FUEL),
    NEXT_RIDE_NAME("next_ride_name", WidgetSlotGroup.NEXT_RIDE),
    NEXT_RIDE_DISTANCE("next_ride_distance", WidgetSlotGroup.NEXT_RIDE),
    NEXT_RIDE_DAY("next_ride_day", WidgetSlotGroup.NEXT_RIDE),

    /** The first saved place not already on this widget (#755). A named place is the text id `place:<id>` ([WidgetPlaceSlots]). */
    PLACE_NEXT("place_next", WidgetSlotGroup.PLACES),
    ;

    companion object {
        /** null for an id this version does not know: the slot then shows its empty state. */
        fun of(id: String?): WidgetSlot? = entries.firstOrNull { it.id == id }
    }
}

/** What a tap on the widget opens. None of them starts recording or GPS by itself. */
enum class WidgetTap(val id: String) {
    OPEN_APP("app"),
    START_RIDE("start"),
    NEXT_RIDE("next_ride"),
    GARAGE("garage"),
    ;

    companion object {
        fun of(id: String?): WidgetTap = entries.firstOrNull { it.id == id } ?: OPEN_APP
    }
}

enum class WidgetTheme(val id: String) {
    LIGHT("light"),
    DARK("dark"),

    /** Material You colours from the wallpaper (Android 12+), else the phone's light or dark. */
    WALLPAPER("wallpaper"),
    ;

    companion object {
        fun of(id: String?): WidgetTheme = entries.firstOrNull { it.id == id } ?: WALLPAPER
    }
}

/** The widget sizes of the launcher grid: columns × rows. */
enum class WidgetSize(val maxSlots: Int) {
    S2X1(1),
    S2X2(3),
    S4X1(3),
    S4X2(6),

    /** 4 columns, 3 rows: one more row of tiles than 4x2. */
    S4X3(9),

    /** 4 columns, 4 rows or more: two more rows than 4x2. */
    S4X4(12),
    ;

    /** A 4x3 or taller widget: its content is spread over the whole height. */
    val tall: Boolean get() = this == S4X3 || this == S4X4

    /** The height of the set-up preview (and of the size passed when nothing better is known), in dp. */
    val nominalHeightDp: Int get() = when (this) {
        S2X1, S4X1 -> 70
        S2X2, S4X2 -> 128
        S4X3 -> 190
        S4X4 -> 270
    }

    /** Rows of tiles under the hero value (or under the button) of a preset on a tall widget. */
    val extraRows: Int get() = if (this == S4X4) 3 else 2

    companion object {
        /** From the launcher's cell count (see [cellsOf]); a wider one counts as 4 columns, a taller one as 4×4. */
        fun ofCells(columns: Int, rows: Int): WidgetSize = when {
            columns <= 2 && rows <= 1 -> S2X1
            columns <= 2 -> S2X2
            rows <= 1 -> S4X1
            rows == 2 -> S4X2
            rows == 3 -> S4X3
            else -> S4X4
        }

        /** Launcher cells of a widget [dp] long: the usual (70 × n) − 30 rule of the widget guide. */
        fun cellsOf(dp: Int): Int = ((dp + 30) / 70).coerceAtLeast(1)

        fun ofDp(widthDp: Int, heightDp: Int): WidgetSize = ofCells(cellsOf(widthDp), cellsOf(heightDp))
    }
}

/** The most slots a widget keeps, whatever its size now: they come back when it grows. */
const val WIDGET_MAX_SLOTS = 12

/**
 * What one widget on the home screen was set up to show, saved under its Android widget id (#643).
 * Slots, preset and the rest are saved as text ids, so a value written by a newer or older version
 * never breaks the widget: [slotsFor] shows an unknown slot as empty.
 */
@Serializable
data class WidgetConfig(
    val version: Int = CURRENT_VERSION,
    val preset: String = WidgetPreset.CUSTOM.id,
    val slots: List<String> = emptyList(),
    val tap: String = WidgetTap.OPEN_APP.id,
    /** Blank the values on the home screen (the rider's choice for this widget). */
    val hideSensitive: Boolean = false,
    val theme: String = WidgetTheme.WALLPAPER.id,
    /** Show a pin and a number instead of the name of each place (#755): for a home screen others can see. */
    val hidePlaceNames: Boolean = false,
    /** The "Filled up" and "Fuel station" buttons on this widget (#878): on by default for the fuel preset (#887); the rider can turn them off. */
    val fuelButtons: Boolean = false,
) {
    val presetValue: WidgetPreset get() = WidgetPreset.of(preset)
    val tapValue: WidgetTap get() = WidgetTap.of(tap)
    val themeValue: WidgetTheme get() = WidgetTheme.of(theme)

    /**
     * The slots a widget of [size] shows, in order. A null entry is a slot this version does not
     * know. Slots past the size stay saved ([slots]) and come back when the widget grows.
     */
    fun slotsFor(size: WidgetSize): List<WidgetSlot?> = slots.take(size.maxSlots).map(WidgetSlot::of)

    /** The slots with [slot] set at [index]; an index past the end adds it, up to [WIDGET_MAX_SLOTS]. */
    fun withSlot(index: Int, slot: WidgetSlot): WidgetConfig = withSlotId(index, slot.id)

    /** The same with a saved slot text: a [WidgetSlot.id], or a named place (#755, [WidgetPlaceSlots.slotId]). */
    fun withSlotId(index: Int, slotId: String): WidgetConfig = when {
        index in slots.indices -> copy(slots = slots.toMutableList().also { it[index] = slotId })
        slots.size < WIDGET_MAX_SLOTS -> copy(slots = slots + slotId)
        else -> this
    }

    fun withoutSlot(index: Int): WidgetConfig =
        if (index in slots.indices) copy(slots = slots.filterIndexed { i, _ -> i != index }) else this

    /** Moves the slot at [from] to [to]. */
    fun movedSlot(from: Int, to: Int): WidgetConfig {
        if (from !in slots.indices || to !in slots.indices || from == to) return this
        val list = slots.toMutableList()
        list.add(to, list.removeAt(from))
        return copy(slots = list)
    }

    /** A preset's own slots and tap, keeping the rider's options (hide, theme). */
    fun withPreset(preset: WidgetPreset): WidgetConfig =
        copy(preset = preset.id, slots = preset.slots.map { it.id }, tap = preset.tap.id, fuelButtons = preset == WidgetPreset.FUEL)

    /**
     * A config saved before [CURRENT_VERSION] (#887): a fuel widget whose slots are still an older default list moves to the
     * current default, and its fuel buttons go on (a version 1 config cannot tell "turned off" from "never set"). Slots the rider
     * changed stay. Runs once: the result is version [CURRENT_VERSION], so a later explicit "off" sticks.
     */
    fun migrated(): WidgetConfig {
        if (version >= CURRENT_VERSION) return this
        val fuel = presetValue == WidgetPreset.FUEL
        val old = fuel && slots in OLD_FUEL_DEFAULTS
        return copy(
            version = CURRENT_VERSION,
            slots = if (old) WidgetPreset.FUEL.slots.map { it.id } else slots,
            fuelButtons = if (fuel) true else fuelButtons,
        )
    }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        /** 2: fuel buttons on by default and the fuel tiles of #878 (see [migrated]). */
        const val CURRENT_VERSION = 2

        /** The fuel preset's slots before the fuel-left tiles (#878): the 4 and the 10 slot versions. */
        private val OLD_FUEL_DEFAULTS: List<List<String>> = listOf(
            listOf(WidgetSlot.SAFE_RANGE, WidgetSlot.FUEL_NEXT_RIDE, WidgetSlot.COST_NEXT_RIDE, WidgetSlot.REFUEL_STOP),
            listOf(
                WidgetSlot.SAFE_RANGE, WidgetSlot.FUEL_NEXT_RIDE, WidgetSlot.COST_NEXT_RIDE, WidgetSlot.REFUEL_STOP,
                WidgetSlot.KM_SINCE_REFUEL, WidgetSlot.TANK_SIZE, WidgetSlot.NEXT_RIDE_DISTANCE, WidgetSlot.NEXT_RIDE_DAY,
                WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE,
            ),
            // The default of #878, before the last-refuel tile.
            listOf(
                WidgetSlot.FUEL_LEFT, WidgetSlot.KM_LEFT, WidgetSlot.SAFE_RANGE, WidgetSlot.FUEL_NEXT_RIDE, WidgetSlot.COST_NEXT_RIDE,
                WidgetSlot.REFUEL_STOP, WidgetSlot.KM_SINCE_REFUEL, WidgetSlot.TANK_SIZE, WidgetSlot.NEXT_RIDE_DISTANCE,
                WidgetSlot.NEXT_RIDE_DAY, WidgetSlot.BIKE_ODOMETER, WidgetSlot.NEXT_SERVICE,
            ),
        ).map { list -> list.map { it.id } }

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

        /** The preset's defaults as a new widget starts. */
        fun of(preset: WidgetPreset): WidgetConfig = WidgetConfig().withPreset(preset)

        /** The saved text; null for nothing or for text that is not a widget config (the widget then asks to be set up). */
        fun decode(text: String?): WidgetConfig? {
            if (text.isNullOrBlank()) return null
            return runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
                ?.let { it.copy(slots = it.slots.take(WIDGET_MAX_SLOTS)).migrated() }
        }
    }
}
