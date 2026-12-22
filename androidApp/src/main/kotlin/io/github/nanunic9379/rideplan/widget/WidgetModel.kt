package io.github.nanunic9379.rideplan.widget

import androidx.annotation.DrawableRes
import io.github.nanunic9379.rideplan.R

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
    data class Cell(val icon: WidgetIcon?, val label: String, val value: String, val role: WidgetRole, val muted: Boolean) : WidgetNode

    /** An unfilled slot of a custom widget: a tinted tile with a plus, never a blank. */
    data class AddTile(val label: String, val compact: Boolean = false) : WidgetNode

    /** A label on the left and its value on the right: the 2x2 widget is too narrow for two columns. */
    data class Line(val icon: WidgetIcon?, val label: String, val value: String, val muted: Boolean) : WidgetNode
}

/** One slot as the widget shows it: [muted] marks an honest empty state, drawn calmer than a value. [add]: an unfilled slot. */
data class WidgetCell(
    val label: String,
    val value: String,
    val muted: Boolean = false,
    val estimate: Boolean = false,
    val icon: WidgetIcon? = null,
    val add: Boolean = false,
)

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
        if (config.slots.isEmpty()) {
            // An empty custom widget has one clear call to action; a preset always has slots.
            val choose = WidgetNode.Col(listOf(WidgetNode.Gap(4), WidgetNode.Button(context.getString(R.string.widget_choose))))
            return WidgetModel(withHeader(WidgetNode.Header(app, "", false), choose, size.tall), theme, needsSetup = true)
        }
        val hidden = config.hideSensitive || summary?.hideAll == true
        if (summary == null) {
            val message = context.getString(if (allowed) R.string.widget_open_app_first else R.string.widget_turn_on)
            val body = if (preset == WidgetPreset.START) WidgetNode.Col(listOf(WidgetNode.Button(startLabel, WidgetIcon.PLAY), WidgetNode.Gap(4), note(message)))
            else note(message)
            return WidgetModel(withHeader(WidgetNode.Header(contextOf(preset, null, text, context, hidden, today), "", false), body, size.tall), theme)
        }
        // A fuel widget with no tank or consumption says what to add, with the way to the Garage.
        if (preset == WidgetPreset.FUEL && summary.bike?.safeRangeKm == null && size != WidgetSize.S2X1) {
            val body = WidgetNode.Col(
                listOf(note(context.getString(R.string.widget_fuel_set_up)), WidgetNode.Gap(6), WidgetNode.Button(context.getString(R.string.widget_open_garage), WidgetIcon.PUMP)),
            )
            return WidgetModel(withHeader(WidgetNode.Header(contextOf(preset, summary, text, context, hidden, today), time(summary, text, false, locked = hidden), hidden), body, size.tall), theme)
        }
        // A tall widget shows as many extra rows as its height holds at the rider's font size.
        val tall = size.tall
        val rows = if (tall) fitRows(heightDp, fontScale, withLead = preset != WidgetPreset.CUSTOM, max = size.extraRows + (if (preset == WidgetPreset.CUSTOM) 1 else 0), min = if (preset == WidgetPreset.CUSTOM || preset == WidgetPreset.START) 1 else 0, insets = insets) else 0
        val perRow = perRow(fontScale)
        val capacity = when {
            !tall -> size.maxSlots
            preset == WidgetPreset.CUSTOM || preset == WidgetPreset.START -> perRow * rows
            else -> 1 + perRow * rows
        }
        val configured = config.slotsFor(size).take(capacity)
        // A widget saved before the tall sizes has only the first slots of its preset: the preset's later ones fill the new rows.
        val slots = if (tall && preset != WidgetPreset.CUSTOM) {
            configured + preset.slots.filter { it.id !in config.slots }.map { it as WidgetSlot? }.take((capacity - configured.size).coerceAtLeast(0))
        } else configured
        val cells = slots.mapIndexed { index, slot ->
            val value = WidgetValues.valueOf(slot, summary, today)
            val estimate = !hidden && isEstimate(value)
            // The 2x2 widget has little width: short labels there; short "Planned" wherever the value shares a row.
            // Wider sizes keep the full label unless it is long (German "Kilometerstand"); a hero value has room for any.
            val hero = index == 0 && (size == WidgetSize.S4X2 || tall) && preset != WidgetPreset.START && preset != WidgetPreset.CUSTOM
            val full = text.label(slot)
            val label = if (size == WidgetSize.S2X2 || (!hero && size != WidgetSize.S2X1 && full.length > 12)) text.label(slot, short = true) else full
            WidgetCell(
                label = if (estimate && size == WidgetSize.S2X1) context.getString(R.string.widget_label_est, label) else label,
                value = text.value(slot, value, today, hidden, short = size != WidgetSize.S2X1),
                muted = value is WidgetValue.Empty,
                estimate = estimate,
                icon = iconOf(slot),
            )
        }
        // A custom widget never shows a blank: every unfilled slot of this size is a "+ Add" tile.
        val tiles = if (preset == WidgetPreset.CUSTOM) {
            List((capacity - cells.size).coerceAtLeast(0)) { WidgetCell(context.getString(R.string.widget_add), "", add = true) }
        } else emptyList()
        val header = WidgetNode.Header(
            contextOf(preset, summary, text, context, hidden, today),
            if (size == WidgetSize.S2X1 || size == WidgetSize.S2X2) "" else time(summary, text, cells.any { it.estimate }, locked = hidden),
            hidden,
        )
        val body = layout(preset, size, cells + tiles, startLabel, context.getString(R.string.widget_navigate), rows, perRow)
        return WidgetModel(withHeader(header, body, tall), theme)
    }

    private fun isEstimate(value: WidgetValue): Boolean = when (value) {
        is WidgetValue.Distance -> value.estimate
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
            WidgetPreset.START, WidgetPreset.CUSTOM -> app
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
        WidgetSlot.SAFE_RANGE, WidgetSlot.TANK_SIZE -> WidgetIcon.PUMP
        WidgetSlot.FUEL_NEXT_RIDE -> WidgetIcon.DROP
        WidgetSlot.COST_NEXT_RIDE -> WidgetIcon.COIN
        WidgetSlot.REFUEL_STOP -> WidgetIcon.CHECK
        WidgetSlot.KM_SINCE_REFUEL -> WidgetIcon.REFUEL
        WidgetSlot.NEXT_RIDE_DISTANCE -> WidgetIcon.LENGTH
        null -> null
    }

    /** On a tall widget a filling body goes straight under the header; a short note or button is centred in the free height. */
    private fun withHeader(header: WidgetNode.Header, body: WidgetNode, tall: Boolean = false): WidgetNode = when {
        tall && body is WidgetNode.Col && body.fill -> WidgetNode.Col(listOf(header, WidgetNode.Flex) + body.items, fill = true)
        tall -> WidgetNode.Col(listOf(header, WidgetNode.Flex, body, WidgetNode.Flex), fill = true)
        else -> WidgetNode.Col(listOf(header, WidgetNode.Gap(5), body))
    }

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

    private fun cellNode(cell: WidgetCell, role: WidgetRole = WidgetRole.VALUE): WidgetNode =
        if (cell.add) WidgetNode.AddTile(cell.label) else WidgetNode.Cell(cell.icon, cell.label, cell.value, role, cell.muted)

    private fun lineNode(cell: WidgetCell): WidgetNode =
        if (cell.add) WidgetNode.AddTile(cell.label, compact = true) else WidgetNode.Line(cell.icon, cell.label, cell.value, cell.muted)

    /** Rows of [perRow] cells; a short last row is padded so the columns line up. */
    private fun rows(cells: List<WidgetCell>, perRow: Int): List<WidgetNode> =
        cells.chunked(perRow).flatMap { chunk ->
            val items = chunk.map { cellNode(it, if (cells.size > 3) WidgetRole.SMALL else WidgetRole.VALUE) } + List(perRow - chunk.size) { WidgetNode.Text("", WidgetRole.LABEL) }
            listOf(WidgetNode.Row(items), WidgetNode.Gap(5))
        }.dropLast(1)

    internal fun layout(preset: WidgetPreset, size: WidgetSize, cells: List<WidgetCell>, startLabel: String, navigateLabel: String, tallRows: Int = size.extraRows, tallPerRow: Int = 3): WidgetNode {
        val perRow = 3
        val button = WidgetNode.Button(startLabel, WidgetIcon.PLAY)
        return when (size) {
            WidgetSize.S2X1 -> if (preset == WidgetPreset.START) button else cells.firstOrNull()?.let { cellNode(it) } ?: WidgetNode.Col(emptyList())
            WidgetSize.S4X1 -> when (preset) {
                WidgetPreset.START -> WidgetNode.Row(listOf(button) + cells.take(2).map { cellNode(it) })
                WidgetPreset.NEXT_RIDE -> WidgetNode.Row(cells.take(2).map { cellNode(it) } + WidgetNode.Button(navigateLabel))
                else -> WidgetNode.Row(cells.take(3).map { cellNode(it) })
            }
            WidgetSize.S2X2 -> WidgetNode.Col(
                (if (preset == WidgetPreset.START) listOf(button, WidgetNode.Gap(4)) else emptyList()) +
                    (if (preset == WidgetPreset.START) cells.take(2) else cells.take(3)).flatMap { listOf(lineNode(it), WidgetNode.Gap(3)) }.dropLast(1),
            )
            WidgetSize.S4X3, WidgetSize.S4X4 -> tall(preset, cells, button, navigateLabel, tallRows, tallPerRow)
            WidgetSize.S4X2 -> when (preset) {
                WidgetPreset.START -> WidgetNode.Col(listOf(button, WidgetNode.Gap(6), WidgetNode.Row(cells.take(3).map { cellNode(it) })))
                WidgetPreset.CUSTOM -> WidgetNode.Col(rows(cells, perRow))
                else -> hero(preset, cells, navigateLabel)
            }
        }
    }

    /**
     * The 4x3 and 4x4 widget: the 4x2 layout with more rows of tiles, spread over the whole height so nothing sits
     * crammed at the top. Custom has no hero: only rows. START has its button, then rows.
     */
    private fun tall(preset: WidgetPreset, cells: List<WidgetCell>, button: WidgetNode, navigateLabel: String, rows: Int, perRow: Int): WidgetNode {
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
                val others = (if (preset == WidgetPreset.NEXT_RIDE) rest.drop(lead) else rest).chunked(perRow).map { tileRow(it.map { c -> cellNode(c) }) }
                (first + others).take(rows).forEach { add(it) }
            }
        }
        // Only the lead value fits (a very large font): it sits in the middle of the free height.
        if (items.size == 1) items += WidgetNode.Flex
        return WidgetNode.Col(items, fill = true)
    }

    /** Tiles per row on a tall widget: a large font makes the columns too narrow for three. */
    internal fun perRow(fontScale: Float): Int = if (fontScale > 1.3f) 2 else 3

    /** A large first value with one row of details under it: only on a 4x2 widget, where there is room. */
    private fun hero(preset: WidgetPreset, cells: List<WidgetCell>, navigateLabel: String): WidgetNode {
        val first = cells.firstOrNull() ?: return WidgetNode.Col(emptyList())
        val rest = cells.drop(1)
        val lead = cellNode(first, WidgetRole.HERO)
        // The Navigate button takes the place of the third detail: a 4x2 widget is only about 110 dp tall.
        val details = if (preset == WidgetPreset.NEXT_RIDE) rest.take(2).map { cellNode(it) } + WidgetNode.Button(navigateLabel) else rest.take(3).map { cellNode(it) }
        return WidgetNode.Col(listOf(lead, WidgetNode.Gap(5), WidgetNode.Row(details)))
    }
}
