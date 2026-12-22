package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.R

/** How a piece of text is drawn: the same in the real widget and in the preview of the set-up screen. */
enum class WidgetRole { HERO, TITLE, COMPACT, VALUE, LABEL, NOTE }

/** The layout of a widget as a small tree: two renderers (Glance and Compose) draw the same tree. */
sealed interface WidgetNode {
    data class Text(val text: String, val role: WidgetRole, val muted: Boolean = false) : WidgetNode
    data class Col(val items: List<WidgetNode>) : WidgetNode
    data class Row(val items: List<WidgetNode>) : WidgetNode
    data class Button(val text: String) : WidgetNode
    data class Gap(val dp: Int) : WidgetNode
}

/** One slot as the widget shows it: [muted] marks an honest empty state, drawn calmer than a value. */
data class WidgetCell(val label: String, val value: String, val muted: Boolean = false)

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
    ): WidgetModel {
        if (config == null) {
            return WidgetModel(note(context.getString(R.string.widget_needs_setup)), WidgetTheme.WALLPAPER, needsSetup = true)
        }
        val preset = config.presetValue
        val theme = if (preset == WidgetPreset.BIKE && config.themeValue == WidgetTheme.WALLPAPER) WidgetTheme.DARK else config.themeValue
        val startLabel = context.getString(R.string.widget_start_ride)
        // A Start button needs no data at all.
        if (preset == WidgetPreset.START && size == WidgetSize.S2X1) return WidgetModel(WidgetNode.Button(startLabel), theme)
        if (config.slots.isEmpty() && preset != WidgetPreset.START) {
            return WidgetModel(note(context.getString(R.string.widget_pick_data)), theme, needsSetup = true)
        }
        if (summary == null) {
            val message = context.getString(if (allowed) R.string.widget_open_app_first else R.string.widget_turn_on)
            val root = if (preset == WidgetPreset.START) WidgetNode.Col(listOf(WidgetNode.Button(startLabel), WidgetNode.Gap(6), note(message)))
            else note(message)
            return WidgetModel(root, theme)
        }
        val hidden = config.hideSensitive || summary.hideAll
        val cells = config.slotsFor(size).map { slot ->
            val value = WidgetValues.valueOf(slot, summary, today)
            WidgetCell(text.label(slot), text.value(slot, value, today, hidden), muted = value is WidgetValue.Empty)
        }
        return WidgetModel(layout(preset, size, cells, startLabel, context.getString(R.string.widget_navigate)), theme)
    }

    private fun note(text: String): WidgetNode = WidgetNode.Text(text, WidgetRole.NOTE)

    private fun cellNode(cell: WidgetCell): WidgetNode = WidgetNode.Col(
        listOf(
            WidgetNode.Text(cell.value, WidgetRole.VALUE, cell.muted),
            WidgetNode.Text(cell.label, WidgetRole.LABEL),
        ),
    )

    private fun heroNode(cell: WidgetCell, role: WidgetRole = WidgetRole.HERO): WidgetNode = WidgetNode.Col(
        listOf(
            WidgetNode.Text(cell.label, WidgetRole.LABEL),
            WidgetNode.Text(cell.value, role, cell.muted),
        ),
    )

    /** Rows of [perRow] cells; a short last row is padded so the columns line up. */
    private fun rows(cells: List<WidgetCell>, perRow: Int): List<WidgetNode> =
        cells.chunked(perRow).flatMap { chunk ->
            val items = chunk.map(::cellNode) + List(perRow - chunk.size) { WidgetNode.Text("", WidgetRole.LABEL) }
            listOf(WidgetNode.Row(items), WidgetNode.Gap(6))
        }.dropLast(1)

    private fun wide(size: WidgetSize) = size == WidgetSize.S4X1 || size == WidgetSize.S4X2

    internal fun layout(preset: WidgetPreset, size: WidgetSize, cells: List<WidgetCell>, startLabel: String, navigateLabel: String): WidgetNode {
        val perRow = if (wide(size)) 3 else 2
        return when (preset) {
            WidgetPreset.START -> {
                val button = WidgetNode.Button(startLabel)
                when (size) {
                    WidgetSize.S4X1 -> WidgetNode.Row(listOf(button) + cells.take(3).map(::cellNode))
                    else -> WidgetNode.Col(listOf(button, WidgetNode.Gap(8)) + rows(cells, perRow))
                }
            }
            WidgetPreset.LAST_RIDE, WidgetPreset.BIKE, WidgetPreset.NEXT_RIDE -> hero(preset, size, cells, perRow, navigateLabel)
            WidgetPreset.CUSTOM ->
                if (size == WidgetSize.S4X1) WidgetNode.Row(cells.map(::cellNode)) else WidgetNode.Col(rows(cells, perRow))
        }
    }

    private fun hero(preset: WidgetPreset, size: WidgetSize, cells: List<WidgetCell>, perRow: Int, navigateLabel: String): WidgetNode {
        // Big type only where there is room: a 4x2 widget. Smaller ones lead with a medium line.
        val role = when {
            size != WidgetSize.S4X2 -> if (size == WidgetSize.S2X2) WidgetRole.COMPACT else WidgetRole.VALUE
            preset == WidgetPreset.NEXT_RIDE -> WidgetRole.TITLE
            else -> WidgetRole.HERO
        }
        val first = cells.firstOrNull() ?: return WidgetNode.Col(emptyList())
        val rest = cells.drop(1)
        // One row: value over label like the other cells, so everything fits a short widget.
        val lead = if (size == WidgetSize.S2X1 || size == WidgetSize.S4X1) cellNode(first) else heroNode(first, role)
        // Navigate needs room: only on the two bigger widgets (2x2 has the tap on the whole widget).
        val navigate = if (preset == WidgetPreset.NEXT_RIDE && size == WidgetSize.S4X2) WidgetNode.Button(navigateLabel) else null
        return when (size) {
            WidgetSize.S2X1 -> lead
            WidgetSize.S4X1 -> WidgetNode.Row(listOf(lead) + rest.take(3).map(::cellNode))
            WidgetSize.S2X2 -> WidgetNode.Col(listOf(lead, WidgetNode.Gap(8)) + rows(rest, perRow))
            // The Navigate button sits in the row of details: a 4x2 widget is only about 110 dp tall.
            WidgetSize.S4X2 ->
                if (navigate == null) WidgetNode.Col(listOf(lead, WidgetNode.Gap(8)) + rows(rest, perRow))
                else WidgetNode.Col(listOf(lead, WidgetNode.Gap(8), WidgetNode.Row(rest.take(2).map(::cellNode) + navigate)))
        }
    }
}
