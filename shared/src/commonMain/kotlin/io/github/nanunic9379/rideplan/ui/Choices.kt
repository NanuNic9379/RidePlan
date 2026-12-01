package io.github.nanunic9379.rideplan.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
 * One cell of a choice control. [icon] shows while it is not selected (selected cells show the
 * check, as in a segmented button). [onLongClick]: a second action, such as deleting a preset.
 * [role]: null takes the role of the group (radio button or checkbox); an action cell such as
 * "Save" passes [Role.Button].
 */
data class Choice(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val onLongClick: (() -> Unit)? = null,
    val enabled: Boolean = true,
    val role: Role? = null,
)

/**
 * The one choice control of the app, for forms, settings and filters alike: the Material segmented
 * button (its colours, border, check, label and corners, so it matches in light and dark),
 * extended to several rows when needed ([choiceGridLayout]). Full width, equal cells joined into
 * one shape with shared 1 dp dividers. [selected] is the index of the chosen option, or -1.
 * [minCellHeight]: [Touch.Min], or [Touch.Glove] where it is used on the bike.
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
) = ChoiceGrid(
    options.mapIndexed { i, label -> Choice(label, i == selected, { onSelect(i) }, enabled = enabled) },
    modifier, columns, minCellHeight,
)

/** [ChoiceGrid] with several options on at once: each cell is a checkbox. */
@Composable
fun MultiChoiceGrid(
    options: List<String>,
    selected: (Int) -> Boolean,
    modifier: Modifier = Modifier,
    columns: Int? = null,
    enabled: Boolean = true,
    minCellHeight: Dp = Touch.Min,
    onToggle: (Int) -> Unit,
) = ChoiceGrid(
    options.mapIndexed { i, label -> Choice(label, selected(i), { onToggle(i) }, enabled = enabled) },
    modifier, columns, minCellHeight, multiple = true,
)

/** [ChoiceGrid] from ready cells, for icons, long presses or an action cell among the choices. */
@Composable
fun ChoiceGrid(
    items: List<Choice>,
    modifier: Modifier = Modifier,
    columns: Int? = null,
    minCellHeight: Dp = Touch.Min,
    multiple: Boolean = false,
) {
    val colors = SegmentedButtonDefaults.colors()
    val enabled = items.any { it.enabled }
    val line = if (enabled) colors.inactiveBorderColor else colors.disabledInactiveBorderColor
    val width = SegmentedButtonDefaults.BorderWidth
    Column(
        modifier
            .fillMaxWidth()
            .clip(Radius.Control)
            .border(width, line, Radius.Control)
            .selectableGroup(),
    ) {
        choiceGridLayout(items.size, columns).forEachIndexed { r, cells ->
            if (r > 0) Box(Modifier.fillMaxWidth().height(width).background(line))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                cells.forEach { cell ->
                    if (cell.column > 0) Box(Modifier.width(width).fillMaxHeight().background(line))
                    ChoiceCell(items[cell.index], cell.shape(), colors, multiple, minCellHeight, Modifier.weight(1f), fits = true)
                }
            }
        }
    }
}

/**
 * The same control as one row that scrolls sideways when it does not fit: cells as wide as their
 * label, the whole bar one shape. For rows of filters and choices over a list or the map; over the
 * map pass a [container] (the surface) so it stays readable.
 */
@Composable
fun ChoiceBar(
    items: List<Choice>,
    modifier: Modifier = Modifier,
    container: Color = Color.Transparent,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    minCellHeight: Dp = Touch.Min,
    multiple: Boolean = false,
) {
    if (items.isEmpty()) return
    val colors = SegmentedButtonDefaults.colors()
    val line = colors.inactiveBorderColor
    val width = SegmentedButtonDefaults.BorderWidth
    val cells = choiceGridLayout(items.size, columns = items.size).single()
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(contentPadding)) {
        Row(
            Modifier
                .height(IntrinsicSize.Min)
                .clip(Radius.Control)
                .background(container)
                .border(width, line, Radius.Control)
                .selectableGroup(),
        ) {
            cells.forEach { cell ->
                if (cell.column > 0) Box(Modifier.width(width).fillMaxHeight().background(line))
                ChoiceCell(items[cell.index], cell.shape(), colors, multiple, minCellHeight, Modifier.widthIn(min = Touch.Min * 1.5f), fits = false)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChoiceCell(item: Choice, shape: Shape, colors: SegmentedButtonColors, multiple: Boolean, minHeight: Dp, modifier: Modifier, fits: Boolean) {
    val on = item.selected
    val enabled = item.enabled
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
    val role = item.role ?: if (multiple) Role.Checkbox else Role.RadioButton
    val click = when {
        item.onLongClick != null -> Modifier
            .semantics { selected = on }
            .combinedClickable(enabled = enabled, role = role, onLongClick = item.onLongClick, onClick = item.onClick)
        role == Role.Checkbox -> Modifier.toggleable(value = on, enabled = enabled, role = role, onValueChange = { item.onClick() })
        else -> Modifier.selectable(selected = on, enabled = enabled, role = role, onClick = item.onClick)
    }
    Row(
        modifier
            .fillMaxHeight()
            .heightIn(min = minHeight)
            .clip(shape)
            .background(container)
            .then(click)
            .padding(ButtonDefaults.TextButtonContentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            ChoiceContent(item, on, fits)
        }
    }
}

@Composable
private fun RowScope.ChoiceContent(item: Choice, on: Boolean, fits: Boolean) {
    when {
        on -> SegmentedButtonDefaults.ActiveIcon()
        item.icon != null -> Icon(item.icon, contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize))
    }
    if (on || item.icon != null) Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(
        item.label,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        // In a cell of fixed width the label shrinks to an ellipsis; in a scrolling bar the cell grows.
        modifier = if (fits) Modifier.weight(1f, fill = false) else Modifier,
    )
}
