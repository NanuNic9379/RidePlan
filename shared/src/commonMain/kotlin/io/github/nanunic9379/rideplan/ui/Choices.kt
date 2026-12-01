package io.github.nanunic9379.rideplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Space between chips, both along a row and between wrapped rows. */
val ChipGap = 8.dp

/**
 * The one selection chip of the app: a check when selected, the same corners as the buttons
 * ([Radius.Control]) and at least a touch target tall. Chips with a meaningful icon of their
 * own use [FilterChip] directly, with [Radius.Control] and the same height.
 */
@Composable
fun ChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(),
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        enabled = enabled,
        leadingIcon = if (selected) {
            { Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
        shape = Radius.Control,
        colors = colors,
        modifier = modifier.heightIn(min = Touch.Min),
    )
}

/** Chips that wrap: the same gap across and down, so wrapped rows never touch. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceChipRow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
        verticalArrangement = Arrangement.spacedBy(ChipGap),
        content = content,
    )
}

/** Where one option of a [ChoiceGrid] sits, and which corners of the whole block it carries. */
data class GridCell(
    val index: Int,
    val row: Int,
    val column: Int,
    /** Cells in this cell's row: fewer than the columns only on a last row, which then stretches. */
    val rowSize: Int,
    val topStart: Boolean,
    val topEnd: Boolean,
    val bottomStart: Boolean,
    val bottomEnd: Boolean,
)

/**
 * The layout of a [ChoiceGrid] as a pure function: up to 3 options on one row, 4 as 2 × 2,
 * more on 3 columns, unless [columns] says otherwise. Returns the rows of cells; only the four
 * outer corners of the block are rounded.
 */
fun choiceGridLayout(count: Int, columns: Int? = null): List<List<GridCell>> {
    if (count <= 0) return emptyList()
    val cols = (columns ?: when {
        count <= 3 -> count
        count == 4 -> 2
        else -> 3
    }).coerceIn(1, count)
    val rowCount = (count + cols - 1) / cols
    return List(rowCount) { row ->
        val first = row * cols
        val size = minOf(cols, count - first)
        val top = row == 0
        val bottom = row == rowCount - 1
        List(size) { column ->
            GridCell(
                index = first + column,
                row = row,
                column = column,
                rowSize = size,
                topStart = top && column == 0,
                topEnd = top && column == size - 1,
                bottomStart = bottom && column == 0,
                bottomEnd = bottom && column == size - 1,
            )
        }
    }
}

/** The corners of [Radius.Control] this cell carries; the others are square. */
private fun GridCell.shape(): Shape {
    val base = Radius.Control
    val square = CornerSize(0.dp)
    return base.copy(
        topStart = if (topStart) base.topStart else square,
        topEnd = if (topEnd) base.topEnd else square,
        bottomStart = if (bottomStart) base.bottomStart else square,
        bottomEnd = if (bottomEnd) base.bottomEnd else square,
    )
}

/**
 * The one single choice of forms and settings: a segmented button extended to several rows when
 * needed ([choiceGridLayout]). Full width, equal cells joined into one shape with shared 1 dp
 * dividers, the colours, check and label of the Material segmented button, so it matches it in
 * light and dark. [selected] is the index of the chosen option, or -1 for none.
 * [minCellHeight]: [Touch.Min], or [Touch.Glove] in dialogs used on the bike.
 */
@Composable
fun ChoiceGrid(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    columns: Int? = null,
    enabled: Boolean = true,
    minCellHeight: Dp = Touch.Min,
    onSelect: (Int) -> Unit,
) {
    val colors = SegmentedButtonDefaults.colors()
    val line = if (enabled) colors.inactiveBorderColor else colors.disabledInactiveBorderColor
    val width = SegmentedButtonDefaults.BorderWidth
    val rows = choiceGridLayout(options.size, columns)
    Column(
        modifier
            .fillMaxWidth()
            .clip(Radius.Control)
            .border(width, line, Radius.Control)
            .selectableGroup(),
    ) {
        rows.forEachIndexed { r, cells ->
            if (r > 0) Box(Modifier.fillMaxWidth().height(width).background(line))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                cells.forEach { cell ->
                    if (cell.column > 0) Box(Modifier.width(width).fillMaxHeight().background(line))
                    val on = cell.index == selected
                    val container = when {
                        !on -> if (enabled) colors.inactiveContainerColor else colors.disabledInactiveContainerColor
                        enabled -> colors.activeContainerColor
                        else -> colors.disabledActiveContainerColor
                    }
                    val content = when {
                        on && enabled -> colors.activeContentColor
                        on -> colors.disabledActiveContentColor
                        enabled -> colors.inactiveContentColor
                        else -> colors.disabledInactiveContentColor
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = minCellHeight)
                            .clip(cell.shape())
                            .background(container)
                            .selectable(selected = on, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(cell.index) })
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides content) {
                            if (on) {
                                SegmentedButtonDefaults.ActiveIcon()
                                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            }
                            Text(
                                options[cell.index],
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }
        }
    }
}
