package io.github.nanunic9379.rideplan.widget

import androidx.annotation.DrawableRes
import io.github.nanunic9379.rideplan.R
import io.github.nanunic9379.rideplan.profile.FuelUnknownReason
import io.github.nanunic9379.rideplan.profile.PlaceIcon
import io.github.nanunic9379.rideplan.profile.ServiceLimit

/** How a piece of text is drawn: the same in the real widget and in the preview of the set-up screen. */
enum class WidgetRole { HERO, TITLE, COMPACT, VALUE, SMALL, LABEL, NOTE }

/** The small vector icons of the widget (#695): one next to each label, tinted with the theme's colours. */
enum class WidgetIcon(@DrawableRes val res: Int) {
    ROUTE(R.drawable.widget_ic_route),
    GAUGE(R.drawable.widget_ic_gauge),
    WRENCH(R.drawable.widget_ic_wrench),
    CLOCK(R.drawable.widget_ic_clock),
    BARS(R.drawable.widget_ic_bars),
    CALENDAR(R.drawable.widget_ic_calendar),
    FLAG(R.drawable.widget_ic_flag),
    LENGTH(R.drawable.widget_ic_length),
    PUMP(R.drawable.widget_ic_pump),
    DROP(R.drawable.widget_ic_drop),
    COIN(R.drawable.widget_ic_coin),
    CHECK(R.drawable.widget_ic_check),
    REFUEL(R.drawable.widget_ic_refuel),
    LOCK(R.drawable.widget_ic_lock),
    PLUS(R.drawable.widget_ic_plus),
    PLAY(R.drawable.widget_ic_play),
    PLACE_HOME(R.drawable.widget_ic_place_home),
    PLACE_WORK(R.drawable.widget_ic_place_work),
    PLACE_GARAGE(R.drawable.widget_ic_place_garage),
    PLACE_FOOD(R.drawable.widget_ic_place_food),
    PLACE_VIEW(R.drawable.widget_ic_place_view),
    PLACE_STAR(R.drawable.widget_ic_place_star),
    PLACE_PIN(R.drawable.widget_ic_place_pin);

    companion object {
        /** The pin a saved place wears (#501) as a widget icon; an unknown key is the plain pin. */
        fun ofPlace(key: String?): WidgetIcon = when (PlaceIcon.of(key)) {
            PlaceIcon.HOME -> PLACE_HOME
            PlaceIcon.WORK -> PLACE_WORK
            PlaceIcon.GARAGE -> PLACE_GARAGE
            PlaceIcon.FOOD -> PLACE_FOOD
            PlaceIcon.VIEWPOINT -> PLACE_VIEW
            PlaceIcon.STAR -> PLACE_STAR
            PlaceIcon.PIN -> PLACE_PIN
        }
    }
}

/** What a tap on a node of the widget does (#755), besides the whole-widget tap. */
sealed interface WidgetTarget {
    /** Starts a quick trip to this saved place: the intent carries the id only. */
    data class Place(val placeId: String) : WidgetTarget

    /** Opens the Saved places page (the "Add" tile and the empty state). */
    data object PlacesPage : WidgetTarget

    /** "Filled up" (#878): the tank is full. Runs in the background, writes the profile and opens nothing. */
    data object FilledUp : WidgetTarget

    /** Undoes the fill-up just saved, for 2 minutes. */
    data object UndoFilledUp : WidgetTarget

    /** The cheapest station nearby, only in reserve: the intent carries no position. */
    data object FuelStation : WidgetTarget

    /** Opens the map tab, where a ride is planned (the empty-state action of ride facts and fuel). */
    data object PlanRide : WidgetTarget

    /** Opens the Garage (the empty-state action of the bike and fuel facts). */
    data object Garage : WidgetTarget

    /** Opens the map with the tank size sheet (#920): the fix of a fuel widget with no tank size. */
    data object TankSize : WidgetTarget
}

/** The layout of a widget as a small tree: two renderers (Glance and Compose) draw the same tree. */
sealed interface WidgetNode {
    data class Text(val text: String, val role: WidgetRole, val muted: Boolean = false) : WidgetNode
    /** [fill]: the column takes the whole height of the widget and [Flex] items share the space left over (4x3 and taller). */
    data class Col(val items: List<WidgetNode>, val fill: Boolean = false) : WidgetNode
    data class Row(val items: List<WidgetNode>) : WidgetNode
    data class Button(val text: String, val icon: WidgetIcon? = null) : WidgetNode
    data class Gap(val dp: Int) : WidgetNode

    /** Flexible space inside a [Col] with `fill`: the free height is shared equally between the flex items. */
    data object Flex : WidgetNode

    /** The logo mark and where the widget is from; [trailing] is "~ est. · 09:41" (or just the time), [locked] adds a lock. */
    data class Header(val context: String, val trailing: String, val locked: Boolean) : WidgetNode

    /** An icon and label above a value (#695). */
    data class Cell(
        val icon: WidgetIcon?,
        val label: String,
        val value: String,
        val role: WidgetRole,
        val muted: Boolean,
        val description: String? = null,
        /** The fill bar under the value, 0..1 (#878); null = no bar. Blanked data draws the empty track. */
        val bar: Float? = null,
        /** The value and the bar are in the warning colour: the tank is in reserve. */
        val warn: Boolean = false,
    ) : WidgetNode

    /** The quiet action of an empty state: a plus and orange text, no pill (the 2x1 and the 2x2 have no room for one). */
    data class Link(val text: String, val icon: WidgetIcon? = null) : WidgetNode

    /** An unfilled slot of a custom widget: a tinted tile with a plus, never a blank. */
    data class AddTile(val label: String, val compact: Boolean = false, val heightDp: Int? = null) : WidgetNode

    /** A label on the left and its value on the right: the 2x2 widget is too narrow for two columns. */
    data class Line(val icon: WidgetIcon?, val label: String, val value: String, val muted: Boolean, val description: String? = null, val warn: Boolean = false) : WidgetNode

    /**
     * A saved place as a tile (#755): [chip] draws the icon and the name side by side in a pill, otherwise the icon sits above
     * the name. [heightDp] is the height of the tile.
     */
    data class PlaceTile(val icon: WidgetIcon, val name: String, val chip: Boolean, val heightDp: Int) : WidgetNode

    /** [child] starts a trip or opens a page when tapped (#755): the tap target is the whole child. */
    data class Tap(val target: WidgetTarget, val child: WidgetNode, val description: String) : WidgetNode
}

/** One slot as the widget shows it: [muted] marks an honest empty state, drawn calmer than a value. [add]: an unfilled slot. */
data class WidgetCell(
    val label: String,
    val value: String,
    val muted: Boolean = false,
    val estimate: Boolean = false,
    val icon: WidgetIcon? = null,
    val add: Boolean = false,
    /** A saved place (#755): drawn as a tile that starts the trip. */
    val place: PlaceCell? = null,
    /** Why the slot is empty; null when it has a value. A lone empty slot is drawn as a dash and keeps this in its spoken label. */
    val reason: WidgetEmpty? = null,
    /** The slot is an action itself, never collapsed away (a "Go to" slot with no place yet). */
    val pinned: Boolean = false,
    /** What is spoken instead of the drawn text, for a dash that stands for a reason. */
    val description: String? = null,
    /** An "Add" tile that opens the Saved places page (#755): no place is left for this slot. */
    val addPlace: Boolean = false,
    val bar: Float? = null,
    val warn: Boolean = false,
)

/** The place a cell of the widget stands for, already with the text it shows (the name, or "Place 2" when names are hidden). */
data class PlaceCell(val placeId: String, val name: String, val icon: WidgetIcon, val description: String)

/** What to draw and with which colours. [needsSetup]: a tap opens the set-up screen, not the app. */
data class WidgetModel(val root: WidgetNode, val theme: WidgetTheme, val needsSetup: Boolean = false)

object WidgetModels {
    /**
     * [config] null: never set up. [summary] null: nothing saved yet, or the rider has not allowed it
     * ([WidgetStore.summaryAllowed]); the widget then says which.
     */
    fun build(
        text: WidgetText,
        context: android.content.Context,
        config: WidgetConfig?,
        summary: WidgetSummary?,
        allowed: Boolean,
        size: WidgetSize,
        today: Int,
        heightDp: Int = size.nominalHeightDp,
        fontScale: Float = context.resources.configuration.fontScale,
        insets: WidgetInsets = WidgetInsets.DEFAULT,
        places: WidgetPlaces? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): WidgetModel {
        val app = context.getString(R.string.widget_label)
        if (config == null) {
            return WidgetModel(withHeader(WidgetNode.Header(app, "", false), note(context.getString(R.string.widget_needs_setup)), size.tall), WidgetTheme.WALLPAPER, needsSetup = true)
        }
        val preset = config.presetValue
        val theme = if ((preset == WidgetPreset.BIKE || preset == WidgetPreset.FUEL) && config.themeValue == WidgetTheme.WALLPAPER) WidgetTheme.DARK else config.themeValue
        val startLabel = context.getString(R.string.widget_start_ride)
        // A Start button needs no data at all.
        if (preset == WidgetPreset.START && size == WidgetSize.S2X1) return WidgetModel(WidgetNode.Button(startLabel, WidgetIcon.PLAY), theme)
        // The Places preset needs no summary at all: it reads the saved places the app wrote for it (#755).
        if (preset == WidgetPreset.PLACES) return WidgetModel(placesBody(context, config, places, size, heightDp, fontScale, insets), theme)
        if (config.slots.isEmpty()) {
            // An empty custom widget has one clear call to action; a preset always has slots.
            val choose = WidgetNode.Col(listOf(WidgetNode.Gap(4), WidgetNode.Button(context.getString(R.string.widget_choose))))
            return WidgetModel(withHeader(WidgetNode.Header(app, "", false), choose, size.tall), theme, needsSetup = true)
        }
        // A Custom widget of only "Go to" tiles needs no numbers either.
        val placesOnly = preset == WidgetPreset.CUSTOM && config.slots.all { WidgetPlaceSlots.isPlace(it) }
        @Suppress("NAME_SHADOWING")
        val summary = summary ?: if (placesOnly) WidgetSummary() else null
        val hidden = config.hideSensitive || summary?.hideAll == true
        if (summary == null) {
            val message = context.getString(if (allowed) R.string.widget_open_app_first else R.string.widget_turn_on)
            val body = if (preset == WidgetPreset.START) WidgetNode.Col(listOf(WidgetNode.Button(startLabel, WidgetIcon.PLAY), WidgetNode.Gap(4), note(message)))
            else note(message)
            return WidgetModel(withHeader(WidgetNode.Header(contextOf(preset, null, text, context, hidden, today), "", false), body, size.tall), theme)
        }
        // A fuel widget that cannot tell the fuel left says why and offers the one tap that fixes it (#920); not when the values are hidden.
        val unknown = summary.bike?.fuelUnknown
        if (preset == WidgetPreset.FUEL && !hidden && unknown != null) {
            val trailing = if (size == WidgetSize.S2X1 || size == WidgetSize.S2X2) "" else time(summary, text, false, locked = false)
            return WidgetModel(withHeader(WidgetNode.Header(contextOf(preset, summary, text, context, false, today), trailing, false), fuelUnknownBody(context, unknown, size), size.tall), theme)
        }
        // A fuel widget with no tank or consumption says what to add, with the way to the Garage.
        if (preset == WidgetPreset.FUEL && summary.bike?.safeRangeKm == null) {
            val body = emptyBody(text, size, WidgetEmpty.NO_FUEL_DATA, note(context.getString(R.string.widget_fuel_set_up)))
            val trailing = if (size == WidgetSize.S2X1 || size == WidgetSize.S2X2) "" else time(summary, text, false, locked = hidden)
            return WidgetModel(withHeader(WidgetNode.Header(contextOf(preset, summary, text, context, hidden, today), trailing, hidden), body, size.tall), theme)
        }
        // A tall widget shows as many extra rows as its height holds at the rider's font size.
        val tall = size.tall
        // The fuel buttons take a row of their own out of the height; the tile row stays whatever is left (#887).
        val buttons = fuelButtons(context, config, summary.bike, size, nowMs)
        val buttonHeight = if (buttons == null) 0 else (BUTTON_ROW_DP * fontScale.coerceAtLeast(1f)).toInt()
        val rows = if (tall) fitRows(heightDp - buttonHeight, fontScale, withLead = preset != WidgetPreset.CUSTOM, max = size.extraRows + (if (preset == WidgetPreset.CUSTOM) 1 else 0), min = if (preset == WidgetPreset.CUSTOM || preset == WidgetPreset.START || (buttons != null && preset == WidgetPreset.FUEL)) 1 else 0, insets = insets) else 0
        val perRow = perRow(fontScale)
        // The fuel buttons take the bottom row (#878): 3 slots on 4x2, 1 on 4x1 and 2x2, none on 2x1. A tall widget gives them their own row (rows above are reduced by the height they need), never a tile row (#887).
        val buttonSlots = if (buttons == null || tall) 0 else if (size == WidgetSize.S4X2) perRow else 1
        val capacity = (when {
            !tall -> size.maxSlots
            preset == WidgetPreset.CUSTOM || preset == WidgetPreset.START -> perRow * rows
            else -> 1 + perRow * rows
        } - buttonSlots).coerceAtLeast(1)
        // With the buttons on, tiles that only need a planned ride give way to the next ones, so the buttons never push the tiles out (#887).
        val skipNoRide = buttons != null && preset == WidgetPreset.FUEL
        val configured = if (skipNoRide) config.slots.take(WIDGET_MAX_SLOTS).map(WidgetSlot::of) else config.slotsFor(size).take(capacity)
        // A widget saved before the tall sizes has only the first slots of its preset: the preset's later ones fill the new rows.
        val slots = if (tall && preset != WidgetPreset.CUSTOM) {
            configured + preset.slots.filter { it.id !in config.slots }.map { it as WidgetSlot? }.take((capacity - configured.size).coerceAtLeast(0))
        } else configured
        val placeList = places?.takeIf { it.enabled }?.places.orEmpty()
        val resolved = WidgetPlaceLayout.resolve(config.slots.take(slots.size), placeList, size)
        val allCells = slots.mapIndexed { index, slot ->
            resolved.getOrNull(index)?.let { r -> return@mapIndexed placeCell(context, config, places, r, index) }
            val value = WidgetValues.valueOf(slot, summary, today)
            val estimate = !hidden && isEstimate(value)
            // The 2x2 widget has little width: short labels there; short "Planned" wherever the value shares a row.
            // Wider sizes keep the full label unless it is long (German "Kilometerstand"); a hero value has room for any.
            val hero = index == 0 && (size == WidgetSize.S4X2 || tall) && preset != WidgetPreset.START && preset != WidgetPreset.CUSTOM
            val full = text.label(slot)
            val service = value as? WidgetValue.Service
            val label = when {
                // The next service names its item (and says "Overdue" in words): the wrench icon says it is the service.
                service != null -> text.serviceLabel(service)
                size == WidgetSize.S2X2 || (!hero && size != WidgetSize.S2X1 && full.length > 12) -> text.label(slot, short = true)
                else -> full
            }
            WidgetCell(
                label = if (estimate && size == WidgetSize.S2X1 && service == null) context.getString(R.string.widget_label_est, label) else label,
                value = text.value(slot, value, today, hidden, short = size != WidgetSize.S2X1),
                muted = value is WidgetValue.Empty,
                estimate = estimate,
                icon = iconOf(slot),
                bar = (value as? WidgetValue.FuelLeft)?.let { if (hidden) 0f else it.fraction.toFloat() },
                warn = !hidden && ((value as? WidgetValue.FuelLeft)?.reserve == true || service?.overdue == true),
                reason = (value as? WidgetValue.Empty)?.reason,
            )
        }
        val cells = if (skipNoRide) {
            val kept = allCells.filterIndexed { i, c -> i == 0 || c.reason != WidgetEmpty.NO_NEXT_RIDE && c.reason != WidgetEmpty.NOTHING_PLANNED }
            kept.take(capacity)
        } else allCells
        // A custom widget never shows a blank: every unfilled slot of this size is a "+ Add" tile.
        val tiles = if (preset == WidgetPreset.CUSTOM) {
            List((capacity - cells.size).coerceAtLeast(0)) { WidgetCell(context.getString(R.string.widget_add), "", add = true) }
        } else emptyList()
        // The header says when the tank was filled, unless the Last refuel tile already does (#887).
        val lastRefuelLabels = setOf(text.label(WidgetSlot.LAST_REFUEL), text.label(WidgetSlot.LAST_REFUEL, short = true))
        val lastRefuelShown = cells.any { it.label in lastRefuelLabels }
        val header = WidgetNode.Header(
            contextOf(preset, summary, text, context, hidden, today),
            if (size == WidgetSize.S2X1 || size == WidgetSize.S2X2) ""
            else if (preset == WidgetPreset.FUEL && !hidden && !lastRefuelShown && summary.bike?.refuelAt != null) text.filledAgo(summary.bike!!.refuelAt!!, nowMs)
            else time(summary, text, cells.any { it.estimate }, locked = hidden),
            hidden,
        )
        // Every slot the size draws is empty: one message (the first slot's reason) and one action, not the same words over and over.
        val shown = (cells + tiles).let { if (tall) it else it.take(drawnCount(preset, size)) }
        // The fuel buttons are actions: with them on, the widget never collapses into one message.
        val collapsed = if (buttons != null) null else WidgetEmptyStates.collapse(shown.mapNotNull(::stateOf), anyReason = true)
        if (collapsed != null) {
            val keep = shown.filter { it.add }
            val body = when {
                preset == WidgetPreset.START -> startEmptyBody(text, size, collapsed, startLabel)
                else -> emptyBody(text, size, collapsed, keepTiles = keep, tilePerRow = perRow)
            }
            return WidgetModel(withHeader(header, body, tall), theme)
        }
        // Only some slots are empty: a quiet dash, with the reason kept in the spoken label.
        val dash = text.empty(WidgetEmpty.UNKNOWN_SLOT)
        val drawn = cells.map { c ->
            if (c.reason == null || c.place != null) c else c.copy(value = dash, description = text.emptyDescribed(c.label, c.reason))
        }
        // Three empty details under a real lead value (fuel under a range) are one line.
        val groupNote = if (preset == WidgetPreset.FUEL && cells.size > 1) {
            val lead = stateOf(cells[0])
            val group = cells.drop(1).take(if (tall) perRow else 3).mapNotNull(::stateOf)
            if (lead != null) WidgetEmptyStates.group(lead, group)?.let(text::groupLine) else null
        } else null
        val body = layout(preset, size, drawn + tiles, startLabel, context.getString(R.string.widget_navigate), rows, perRow, groupNote, buttons)
        return WidgetModel(withHeader(header, body, tall), theme)
    }

    /** What a slot is for the collapse rules; null for an "+ Add" tile, which a collapse never hides and never counts. */
    private fun stateOf(cell: WidgetCell): WidgetSlotState? = when {
        cell.add || cell.addPlace -> null
        cell.place != null || cell.pinned -> WidgetSlotState.Pinned
        cell.reason != null -> WidgetSlotState.Empty(cell.reason)
        else -> WidgetSlotState.Filled
    }

    /** How many slots the layout of [size] draws, so a slot that is not on screen never decides a collapse (the tall sizes draw all). */
    private fun drawnCount(preset: WidgetPreset, size: WidgetSize): Int = when (size) {
        WidgetSize.S2X1 -> 1
        WidgetSize.S4X1 -> if (preset == WidgetPreset.START || preset == WidgetPreset.NEXT_RIDE) 2 else 3
        WidgetSize.S2X2 -> if (preset == WidgetPreset.START) 2 else 3
        WidgetSize.S4X2 -> when (preset) {
            WidgetPreset.START, WidgetPreset.NEXT_RIDE -> 3
            WidgetPreset.CUSTOM -> 6
            else -> 4
        }
        WidgetSize.S4X3, WidgetSize.S4X4 -> size.maxSlots
    }

    /**
     * The collapsed widget: what is missing and the one action that fixes it. 2x1 shows the action only, as a link;
     * 4x1 the action only, as a button; 2x2 the message and a link; 4x2 and up the message and a button. [keepTiles] (Custom):
     * its "+ Add" tiles stay, and the action then shrinks to a link to leave them room.
     */
    private fun emptyBody(
        text: WidgetText,
        size: WidgetSize,
        reason: WidgetEmpty,
        message: WidgetNode = WidgetNode.Text(text.empty(reason), WidgetRole.VALUE, muted = true),
        keepTiles: List<WidgetCell> = emptyList(),
        tilePerRow: Int = 3,
    ): WidgetNode {
        val action = WidgetEmptyAction.of(reason) ?: return message
        val label = text.action(action)
        val target = if (action == WidgetEmptyAction.ADD_BIKE || action == WidgetEmptyAction.SET_UP_GARAGE) WidgetTarget.Garage else WidgetTarget.PlanRide
        fun tap(child: WidgetNode) = WidgetNode.Tap(target, child, label)
        val link = tap(WidgetNode.Link(label, WidgetIcon.PLUS))
        val button = tap(WidgetNode.Button(label, WidgetIcon.PLUS))
        val tiles = keepTiles.take(if (size == WidgetSize.S2X2) 1 else tilePerRow)
        fun tileRow(chip: Int? = null): WidgetNode {
            val nodes = tiles.map { if (size == WidgetSize.S2X2) lineNode(it) else cellNode(it, chip = chip) }
            return WidgetNode.Row(nodes + List((tilePerRow - nodes.size).coerceAtLeast(0)) { WidgetNode.Text("", WidgetRole.LABEL) })
        }
        return when (size) {
            WidgetSize.S2X1 -> link
            WidgetSize.S4X1 -> if (tiles.isEmpty()) button else WidgetNode.Row(listOf(link) + tiles.take(2).map { cellNode(it, chip = WidgetStyle.PLACE_CHIP_4X1_DP) })
            WidgetSize.S2X2 -> WidgetNode.Col(listOf(message, WidgetNode.Gap(6), link) + if (tiles.isEmpty()) emptyList() else listOf(WidgetNode.Gap(3), tileRow()))
            else -> WidgetNode.Col(listOf(message, WidgetNode.Gap(6), if (tiles.isEmpty()) button else link) + if (tiles.isEmpty()) emptyList() else listOf(WidgetNode.Gap(6), tileRow()))
        }
    }

    /** The Start ride widget keeps its button (the action it exists for): the slots next to it become one muted line. */
    private fun startEmptyBody(text: WidgetText, size: WidgetSize, reason: WidgetEmpty, startLabel: String): WidgetNode {
        val button = WidgetNode.Button(startLabel, WidgetIcon.PLAY)
        val message = WidgetNode.Text(text.empty(reason), WidgetRole.VALUE, muted = true)
        return if (size == WidgetSize.S4X1) WidgetNode.Row(listOf(button, message)) else WidgetNode.Col(listOf(button, WidgetNode.Gap(6), message))
    }

    private fun isEstimate(value: WidgetValue): Boolean = when (value) {
        is WidgetValue.Distance -> value.estimate
        is WidgetValue.FuelLeft -> true
        is WidgetValue.Service -> value.limit is ServiceLimit.Km
        is WidgetValue.Litres -> value.estimate
        is WidgetValue.Cost -> true
        else -> false
    }

    private fun time(summary: WidgetSummary, text: WidgetText, estimate: Boolean, locked: Boolean): String {
        val parts = listOfNotNull(
            text.estimatedMark().takeIf { estimate && !locked },
            text.time(summary.updatedAt).takeIf { summary.updatedAt > 0 },
        )
        return parts.joinToString(" · ")
    }

    private fun contextOf(preset: WidgetPreset, summary: WidgetSummary?, text: WidgetText, context: android.content.Context, hidden: Boolean, today: Int): String {
        val app = context.getString(R.string.widget_label)
        val bike = if (hidden) context.getString(R.string.widget_bike_generic) else summary?.bike?.name
        return when (preset) {
            WidgetPreset.START, WidgetPreset.CUSTOM, WidgetPreset.PLACES -> app
            WidgetPreset.LAST_RIDE -> summary?.lastRide?.let { context.getString(R.string.widget_context_with, text.preset(preset), text.day(it.day, today)) } ?: text.preset(preset)
            WidgetPreset.NEXT_RIDE -> summary?.nextRide?.let { context.getString(R.string.widget_context_with, text.preset(preset), text.dayLong(it.day)) } ?: text.preset(preset)
            WidgetPreset.BIKE -> if (hidden) context.getString(R.string.widget_context_with, app, bike) else bike ?: text.preset(preset)
            WidgetPreset.FUEL -> bike?.let { context.getString(R.string.widget_context_with, text.preset(preset), it) } ?: text.preset(preset)
        }
    }

    internal fun iconOf(slot: WidgetSlot?): WidgetIcon? = when (slot) {
        WidgetSlot.LAST_RIDE_DISTANCE -> WidgetIcon.ROUTE
        WidgetSlot.LAST_RIDE_DURATION -> WidgetIcon.CLOCK
        WidgetSlot.LAST_RIDE_DATE, WidgetSlot.NEXT_RIDE_DAY -> WidgetIcon.CALENDAR
        WidgetSlot.KM_WEEK, WidgetSlot.KM_MONTH, WidgetSlot.KM_YEAR -> WidgetIcon.BARS
        WidgetSlot.TOTAL_RIDES, WidgetSlot.NEXT_RIDE_NAME -> WidgetIcon.FLAG
        WidgetSlot.BIKE_ODOMETER -> WidgetIcon.GAUGE
        WidgetSlot.NEXT_SERVICE -> WidgetIcon.WRENCH
        WidgetSlot.SAFE_RANGE, WidgetSlot.TANK_SIZE, WidgetSlot.FUEL_LEFT -> WidgetIcon.PUMP
        WidgetSlot.KM_LEFT -> WidgetIcon.ROUTE
        WidgetSlot.FUEL_NEXT_RIDE -> WidgetIcon.DROP
        WidgetSlot.COST_NEXT_RIDE -> WidgetIcon.COIN
        WidgetSlot.REFUEL_STOP -> WidgetIcon.CHECK
        WidgetSlot.KM_SINCE_REFUEL, WidgetSlot.LAST_REFUEL -> WidgetIcon.REFUEL
        WidgetSlot.NEXT_RIDE_DISTANCE -> WidgetIcon.LENGTH
        WidgetSlot.PLACE_NEXT -> WidgetIcon.PLACE_PIN
        null -> null
    }

    /** On a tall widget a filling body goes straight under the header; a short note or button is centred in the free height. */
    private fun withHeader(header: WidgetNode.Header, body: WidgetNode, tall: Boolean = false): WidgetNode = when {
        tall && body is WidgetNode.Col && body.fill -> WidgetNode.Col(listOf(header, WidgetNode.Flex) + body.items, fill = true)
        tall -> WidgetNode.Col(listOf(header, WidgetNode.Flex, body, WidgetNode.Flex), fill = true)
        else -> WidgetNode.Col(listOf(header, WidgetNode.Gap(5), body))
    }

    /**
     * Why the fuel left is unknown and the one button that fixes it (#920): the title, the reason, the button. A 2x1 widget has
     * room for the action only, a 2x2 for a quiet link instead of the button; a 4x1 puts the reason next to the button.
     */
    internal fun fuelUnknownBody(context: android.content.Context, reason: FuelUnknownReason, size: WidgetSize): WidgetNode {
        val fix = reason.fixes.first()
        val label = context.getString(
            when (fix) {
                FuelUnknownFix.LOG_FILL_UP -> R.string.widget_fuel_fix_fill_up
                FuelUnknownFix.SET_TANK -> R.string.widget_fuel_fix_tank
                FuelUnknownFix.OPEN_GARAGE -> R.string.widget_fuel_fix_garage
            },
        )
        val target = when (fix) {
            FuelUnknownFix.LOG_FILL_UP -> WidgetTarget.FilledUp
            FuelUnknownFix.SET_TANK -> WidgetTarget.TankSize
            FuelUnknownFix.OPEN_GARAGE -> WidgetTarget.Garage
        }
        val icon = if (fix == FuelUnknownFix.LOG_FILL_UP) WidgetIcon.REFUEL else if (fix == FuelUnknownFix.SET_TANK) WidgetIcon.PUMP else WidgetIcon.PLUS
        val title = WidgetNode.Text(context.getString(R.string.widget_fuel_unknown_title), WidgetRole.VALUE)
        val why = note(
            context.getString(
                when (reason) {
                    FuelUnknownReason.NO_TANK_CAPACITY -> R.string.widget_fuel_unknown_no_tank
                    FuelUnknownReason.NO_FILL_UP -> R.string.widget_fuel_unknown_no_fill_up
                    FuelUnknownReason.NO_TANK_CAPACITY_AND_FILL_UP -> R.string.widget_fuel_unknown_no_tank_and_fill_up
                    FuelUnknownReason.NO_CONSUMPTION -> R.string.widget_fuel_unknown_no_consumption
                    FuelUnknownReason.ODOMETER_NOT_FROM_RIDES -> R.string.widget_fuel_unknown_odometer_not_from_rides
                    FuelUnknownReason.ODOMETER_UNKNOWN -> R.string.widget_fuel_unknown_odometer_unknown
                },
            ),
        )
        val hint = note(
            context.getString(
                when (fix) {
                    FuelUnknownFix.LOG_FILL_UP -> R.string.widget_fuel_hint_fill_up
                    FuelUnknownFix.SET_TANK -> R.string.widget_fuel_hint_tank
                    FuelUnknownFix.OPEN_GARAGE -> R.string.widget_fuel_hint_garage
                },
            ),
        )
        fun tap(child: WidgetNode) = WidgetNode.Tap(target, child, label)
        return when (size) {
            // A 2x1 widget has one short hint above the action, so the body is never just a link (#942).
            WidgetSize.S2X1 -> WidgetNode.Col(listOf(hint, tap(WidgetNode.Link(label, icon))))
            WidgetSize.S4X1 -> WidgetNode.Row(listOf(tap(WidgetNode.Button(label, icon)), why))
            WidgetSize.S2X2 -> WidgetNode.Col(listOf(why, WidgetNode.Gap(6), tap(WidgetNode.Link(label, icon))))
            else -> WidgetNode.Col(listOf(title, why, WidgetNode.Gap(8), tap(WidgetNode.Button(label, icon))))
        }
    }

    /** The height of the fuel buttons row, with its gap, in dp at font scale 1. */
    private const val BUTTON_ROW_DP = 44

    /**
     * How many rows of tiles (between [min] and [max]) fit under the header in [heightDp] at [fontScale]:
     * a rough height of every part, in dp, so a large font drops a row instead of cutting text off.
     */
    internal fun fitRows(heightDp: Int, fontScale: Float, withLead: Boolean, max: Int, min: Int, insets: WidgetInsets = WidgetInsets.DEFAULT): Int {
        val f = fontScale.coerceAtLeast(1f)
        val header = maxOf(WidgetStyle.LOGO_DP.toFloat(), 1.2f * WidgetStyle.HEADER_SP * f)
        val lead = if (withLead) 1.2f * (WidgetStyle.size(WidgetRole.LABEL, false) + WidgetStyle.size(WidgetRole.HERO, false)) * f + 5 else 0f
        val row = 1.2f * (WidgetStyle.size(WidgetRole.LABEL, false) + WidgetStyle.size(WidgetRole.VALUE, false)) * f + 5
        val free = heightDp - 2 * insets.verticalDp - header - lead - 5
        return (free / row).toInt().coerceIn(min, max)
    }

    private fun note(text: String): WidgetNode = WidgetNode.Text(text, WidgetRole.NOTE)

    /**
     * The "Filled up" and "Fuel station" buttons (#878), a per-widget switch: null when it is off, on a 2x1 widget, or when
     * the Garage has no tank. They stay when the widget hides its figures. [Undo] replaces "Filled up" for 2 minutes after a
     * fill-up; "Fuel station" is there only in reserve. One slot is wide enough for one button: Undo, else the station, else Filled up.
     */
    internal fun fuelButtons(context: android.content.Context, config: WidgetConfig, bike: WidgetBike?, size: WidgetSize, nowMs: Long): WidgetNode.Row? {
        if (!config.fuelButtons || size == WidgetSize.S2X1 || bike?.tankLitres == null) return null
        val undo = bike.undoUntil?.let { nowMs < it } == true
        fun button(target: WidgetTarget, label: Int, icon: WidgetIcon?, description: Int): WidgetNode =
            WidgetNode.Tap(target, WidgetNode.Button(context.getString(label), icon), context.getString(description))
        val fill = if (undo) button(WidgetTarget.UndoFilledUp, R.string.widget_button_undo, null, R.string.widget_button_undo_description)
        else button(WidgetTarget.FilledUp, R.string.widget_button_filled_up, WidgetIcon.REFUEL, R.string.widget_button_filled_up_description)
        val station = if (bike.reserve) button(WidgetTarget.FuelStation, R.string.widget_button_station, WidgetIcon.PUMP, R.string.widget_button_station_description) else null
        val narrow = size == WidgetSize.S4X1 || size == WidgetSize.S2X2
        return WidgetNode.Row(if (narrow) listOf(if (undo) fill else station ?: fill) else listOfNotNull(fill, station))
    }

    /** [chip]: the height of a "Go to" tile where the widget has no room for the two-line tile (2x1, 2x2, 4x1). */
    private fun cellNode(cell: WidgetCell, role: WidgetRole = WidgetRole.VALUE, chip: Int? = null): WidgetNode = when {
        cell.place != null -> placeNode(cell.place, chip != null, chip ?: WidgetStyle.PLACE_TILE_DP)
        cell.addPlace -> addPlaceNode(cell.label, chip != null, chip ?: WidgetStyle.PLACE_TILE_DP)
        cell.add -> WidgetNode.AddTile(cell.label)
        else -> WidgetNode.Cell(cell.icon, cell.label, cell.value, role, cell.muted, cell.description, cell.bar, cell.warn)
    }

    private fun lineNode(cell: WidgetCell): WidgetNode = when {
        cell.place != null || cell.addPlace -> cellNode(cell, chip = WidgetStyle.PLACE_CHIP_2X2_DP)
        cell.add -> WidgetNode.AddTile(cell.label, compact = true)
        else -> WidgetNode.Line(cell.icon, cell.label, cell.value, cell.muted, cell.description, cell.warn)
    }

    private fun placeNode(cell: PlaceCell, chip: Boolean, heightDp: Int): WidgetNode =
        WidgetNode.Tap(WidgetTarget.Place(cell.placeId), WidgetNode.PlaceTile(cell.icon, cell.name, chip, heightDp), cell.description)

    private fun addPlaceNode(label: String, chip: Boolean, heightDp: Int): WidgetNode =
        WidgetNode.Tap(WidgetTarget.PlacesPage, WidgetNode.AddTile(label, compact = chip, heightDp = heightDp), label)

    /** The tile of the place [number] (from 1): its name and pin, or "Place 2" and the plain pin when names are hidden. */
    private fun placeCellOf(context: android.content.Context, place: WidgetPlace, number: Int, hide: Boolean): PlaceCell =
        if (hide) {
            val name = context.getString(R.string.widget_place_hidden, number)
            PlaceCell(place.id, name, WidgetIcon.PLACE_PIN, context.getString(R.string.widget_go_to_place, name))
        } else {
            PlaceCell(place.id, place.name, WidgetIcon.ofPlace(place.icon), context.getString(R.string.widget_go_to_place, place.name))
        }

    /** The cell of a "Go to" slot of a Custom widget: the place, "+ Add" when no place is left, or why there is none. */
    private fun placeCell(context: android.content.Context, config: WidgetConfig, places: WidgetPlaces?, resolved: WidgetPlaceLayout.Resolved, index: Int): WidgetCell {
        val goTo = context.getString(R.string.widget_go_to)
        return when {
            places == null -> WidgetCell(goTo, context.getString(R.string.widget_places_pending), muted = true, icon = WidgetIcon.PLACE_PIN, pinned = true)
            !places.enabled -> WidgetCell(goTo, context.getString(R.string.widget_places_off_short), muted = true, icon = WidgetIcon.PLACE_PIN, pinned = true)
            else -> {
                val place = resolved.place
                if (place == null) WidgetCell(context.getString(R.string.widget_add), "", addPlace = true)
                else WidgetCell(place.name, "", place = placeCellOf(context, place, WidgetPlaceLayout.number(index), config.hidePlaceNames || places.hideAll))
            }
        }
    }

    /** The Places preset (#755): "Go to" tiles in the order of the Home row, the number a size holds; the states when there are none. */
    private fun placesBody(
        context: android.content.Context,
        config: WidgetConfig,
        places: WidgetPlaces?,
        size: WidgetSize,
        heightDp: Int,
        fontScale: Float,
        insets: WidgetInsets,
    ): WidgetNode {
        val header = WidgetNode.Header(context.getString(R.string.widget_go_to), "", false)
        val small = size == WidgetSize.S2X1
        fun framed(body: WidgetNode) = if (small) body else withHeader(header, body, size.tall)
        val goPage = { label: String -> WidgetNode.Tap(WidgetTarget.PlacesPage, WidgetNode.Button(label, WidgetIcon.PLUS), label) }
        if (places == null) return framed(if (small) WidgetNode.Text(context.getString(R.string.widget_places_pending), WidgetRole.SMALL, muted = true) else note(context.getString(R.string.widget_open_app_first)))
        if (!places.enabled) return framed(if (small) WidgetNode.Text(context.getString(R.string.widget_places_off_short), WidgetRole.SMALL, muted = true) else note(context.getString(R.string.widget_places_off)))
        if (places.places.isEmpty()) {
            return framed(
                if (small) goPage(context.getString(R.string.widget_places_add_short))
                else WidgetNode.Col(listOf(note(context.getString(R.string.widget_places_empty)), WidgetNode.Gap(6), goPage(context.getString(R.string.widget_places_add)))),
            )
        }
        val hide = config.hidePlaceNames || places.hideAll
        val all = places.places
        fun cell(index: Int) = placeCellOf(context, all[index], WidgetPlaceLayout.number(index), hide)
        fun chip(index: Int, h: Int) = placeNode(cell(index), true, h)
        val add = context.getString(R.string.widget_add)
        return when (size) {
            WidgetSize.S2X1 -> chip(0, WidgetStyle.PLACE_CHIP_2X1_DP)
            WidgetSize.S2X2 -> framed(WidgetNode.Col(all.indices.take(3).flatMap { listOf(chip(it, WidgetStyle.PLACE_CHIP_2X2_DP), WidgetNode.Gap(3)) }.dropLast(1)))
            WidgetSize.S4X1 -> framed(WidgetNode.Row(all.indices.take(3).map { chip(it, WidgetStyle.PLACE_CHIP_4X1_DP) }))
            WidgetSize.S4X2 -> framed(WidgetNode.Col(placeRows(all, WidgetPlaceLayout.cap(size), 3, WidgetStyle.PLACE_TILE_DP, add, hide, context, false)))
            WidgetSize.S4X3, WidgetSize.S4X4 -> {
                val tile = (WidgetStyle.PLACE_TILE_DP * fontScale.coerceIn(1f, 1.6f)).toInt()
                val perRow = perRow(fontScale)
                val headerDp = maxOf(WidgetStyle.LOGO_DP.toFloat(), 1.2f * WidgetStyle.HEADER_SP * fontScale.coerceAtLeast(1f))
                val free = heightDp - 2 * insets.verticalDp - headerDp - 5
                val rows = ((free + 5) / (tile + 5)).toInt().coerceIn(1, WidgetPlaceLayout.cap(size) / perRow)
                framed(WidgetNode.Col(placeRows(all, rows * perRow, perRow, tile, add, hide, context, true), fill = true))
            }
        }
    }

    /**
     * Rows of "Go to" tiles: the first [capacity] places, then one "Add" tile while there is room; a short last row is padded.
     * [spread]: flexible space between the rows, for the 4x3 and 4x4 widgets that fill their height.
     */
    private fun placeRows(all: List<WidgetPlace>, capacity: Int, perRow: Int, tile: Int, addLabel: String, hide: Boolean, context: android.content.Context, spread: Boolean): List<WidgetNode> {
        val shown = all.take(capacity)
        val nodes = shown.mapIndexed { i, p -> placeNode(placeCellOf(context, p, WidgetPlaceLayout.number(i), hide), false, tile) } +
            (if (all.size < capacity) listOf(addPlaceNode(addLabel, false, tile)) else emptyList())
        val rows = nodes.chunked(perRow).map { chunk -> WidgetNode.Row(chunk + List(perRow - chunk.size) { WidgetNode.Text("", WidgetRole.LABEL) }) }
        val gap: WidgetNode = if (spread) WidgetNode.Flex else WidgetNode.Gap(5)
        return rows.flatMapIndexed { i, r -> if (i == 0) listOf(r) else listOf(gap, r) }
    }

    /** Rows of [perRow] cells; a short last row is padded so the columns line up. */
    private fun rows(cells: List<WidgetCell>, perRow: Int): List<WidgetNode> =
        cells.chunked(perRow).flatMap { chunk ->
            val items = chunk.map { cellNode(it, if (cells.size > 3) WidgetRole.SMALL else WidgetRole.VALUE) } + List(perRow - chunk.size) { WidgetNode.Text("", WidgetRole.LABEL) }
            listOf(WidgetNode.Row(items), WidgetNode.Gap(5))
        }.dropLast(1)

    internal fun layout(preset: WidgetPreset, size: WidgetSize, cells: List<WidgetCell>, startLabel: String, navigateLabel: String, tallRows: Int = size.extraRows, tallPerRow: Int = 3, groupNote: String? = null, bottom: WidgetNode.Row? = null): WidgetNode {
        val perRow = 3
        val button = WidgetNode.Button(startLabel, WidgetIcon.PLAY)
        return when (size) {
            WidgetSize.S2X1 -> if (preset == WidgetPreset.START) button else cells.firstOrNull()?.let { cellNode(it, chip = WidgetStyle.PLACE_CHIP_2X1_DP) } ?: WidgetNode.Col(emptyList())
            WidgetSize.S4X1 -> when (preset) {
                WidgetPreset.START -> WidgetNode.Row(listOf(button) + cells.take(2).map { cellNode(it) })
                WidgetPreset.NEXT_RIDE -> WidgetNode.Row(cells.take(2).map { cellNode(it) } + WidgetNode.Button(navigateLabel))
                // With the fuel buttons one slot of the row is theirs.
                else -> if (bottom != null) WidgetNode.Row(cells.take(2).map { cellNode(it, chip = WidgetStyle.PLACE_CHIP_4X1_DP) } + bottom)
                else WidgetNode.Row(cells.take(3).map { cellNode(it, chip = WidgetStyle.PLACE_CHIP_4X1_DP) })
            }
            WidgetSize.S2X2 -> WidgetNode.Col(
                (if (preset == WidgetPreset.START) listOf(button, WidgetNode.Gap(4)) else emptyList()) +
                    (if (preset == WidgetPreset.START) cells.take(2) else cells.take(if (bottom != null) 2 else 3)).flatMap { listOf(lineNode(it), WidgetNode.Gap(3)) }.dropLast(1) +
                    (if (bottom != null) listOf(WidgetNode.Gap(3), bottom) else emptyList()),
            )
            WidgetSize.S4X3, WidgetSize.S4X4 -> tall(preset, cells, button, navigateLabel, tallRows, tallPerRow, groupNote, bottom)
            WidgetSize.S4X2 -> when (preset) {
                WidgetPreset.START -> WidgetNode.Col(listOf(button, WidgetNode.Gap(6), WidgetNode.Row(cells.take(3).map { cellNode(it) })))
                WidgetPreset.CUSTOM -> WidgetNode.Col(rows(cells, perRow))
                // A 4x2 widget is about 110 dp tall: with the fuel buttons the bottom row is theirs and the 3 other slots are one row, no hero.
                else -> if (bottom != null) WidgetNode.Col(listOf(WidgetNode.Row(cells.take(3).map { cellNode(it) }), WidgetNode.Gap(6), bottom))
                else hero(preset, cells, navigateLabel, groupNote)
            }
        }
    }

    /**
     * The 4x3 and 4x4 widget: the 4x2 layout with more rows of tiles, spread over the whole height so nothing sits
     * crammed at the top. Custom has no hero: only rows. START has its button, then rows.
     */
    private fun tall(preset: WidgetPreset, cells: List<WidgetCell>, button: WidgetNode, navigateLabel: String, rows: Int, perRow: Int, groupNote: String? = null, bottom: WidgetNode.Row? = null): WidgetNode {
        val items = mutableListOf<WidgetNode>()
        fun add(node: WidgetNode) { if (items.isNotEmpty()) items += WidgetNode.Flex; items += node }
        fun tileRow(nodes: List<WidgetNode>) = WidgetNode.Row(nodes + List((perRow - nodes.size).coerceAtLeast(0)) { WidgetNode.Text("", WidgetRole.LABEL) })
        when (preset) {
            WidgetPreset.CUSTOM -> cells.chunked(perRow).take(rows).forEach { add(tileRow(it.map { c -> cellNode(c) })) }
            WidgetPreset.START -> { add(button); cells.chunked(perRow).take(rows).forEach { add(tileRow(it.map { c -> cellNode(c) })) } }
            else -> {
                cells.firstOrNull()?.let { add(cellNode(it, WidgetRole.HERO)) }
                val rest = cells.drop(1)
                // The Navigate button takes the place of the third detail of the first row.
                val lead = (perRow - 1).coerceAtLeast(1)
                val first = if (preset == WidgetPreset.NEXT_RIDE) listOf(tileRow(rest.take(lead).map { cellNode(it) } + WidgetNode.Button(navigateLabel))) else emptyList()
                val laterRows = (if (preset == WidgetPreset.NEXT_RIDE) rest.drop(lead) else rest).chunked(perRow).toMutableList()
                // The first row of details is one line when all of it is missing for one reason (fuel under a range).
                val groupRow = if (groupNote != null && preset != WidgetPreset.NEXT_RIDE && laterRows.isNotEmpty()) {
                    laterRows.removeAt(0)
                    listOf<WidgetNode>(WidgetNode.Text(groupNote, WidgetRole.VALUE, muted = true))
                } else emptyList()
                val others = laterRows.map { tileRow(it.map { c -> cellNode(c) }) }
                (groupRow + first + others).take(rows).forEach { add(it) }
            }
        }
        bottom?.let { add(it) }
        // Only the lead value fits (a very large font): it sits in the middle of the free height.
        if (items.size == 1) items += WidgetNode.Flex
        return WidgetNode.Col(items, fill = true)
    }

    /** Tiles per row on a tall widget: a large font makes the columns too narrow for three. */
    internal fun perRow(fontScale: Float): Int = if (fontScale > 1.3f) 2 else 3

    /** A large first value with one row of details under it: only on a 4x2 widget, where there is room. */
    private fun hero(preset: WidgetPreset, cells: List<WidgetCell>, navigateLabel: String, groupNote: String? = null, bottom: WidgetNode.Row? = null): WidgetNode {
        val first = cells.firstOrNull() ?: return WidgetNode.Col(emptyList())
        val rest = cells.drop(1)
        val lead = cellNode(first, WidgetRole.HERO)
        if (groupNote != null && preset != WidgetPreset.NEXT_RIDE) return WidgetNode.Col(listOf(lead, WidgetNode.Gap(5), WidgetNode.Text(groupNote, WidgetRole.VALUE, muted = true)))
        // The Navigate button takes the place of the third detail: a 4x2 widget is only about 110 dp tall.
        val details = if (preset == WidgetPreset.NEXT_RIDE) rest.take(2).map { cellNode(it) } + WidgetNode.Button(navigateLabel) else rest.take(if (bottom != null) 2 else 3).map { cellNode(it) }
        return WidgetNode.Col(listOf(lead, WidgetNode.Gap(5), WidgetNode.Row(details)) + (if (bottom != null) listOf(WidgetNode.Gap(4), bottom) else emptyList()))
    }
}
