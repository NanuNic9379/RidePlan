package io.github.nanunic9379.rideplan.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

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
 * more on 3 columns, unless [columns] says otherwise. With [largeText] (#118) never more than 2
 * columns, so each label keeps room to be read. Returns the rows of cells; only the four outer
 * corners of the block are rounded.
 */
fun choiceGridLayout(count: Int, columns: Int? = null, largeText: Boolean = false): List<List<GridCell>> {
    if (count <= 0) return emptyList()
    val wanted = columns ?: when {
        count <= 3 -> count
        count == 4 -> 2
        else -> 3
    }
    val cols = (if (largeText) minOf(wanted, 2) else wanted).coerceIn(1, count)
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
        choiceGridLayout(items.size, columns, largeText()).forEachIndexed { r, cells ->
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
 * How wide each cell of a [ChoiceBar] is, from the widths the cells need ([natural], in px), the
 * width of a divider and the room there is ([available]). When every cell fits at the width of the
 * widest, the cells are equal and fill the row; when they only fit at their own widths, the spare
 * room is shared out evenly; otherwise the bar scrolls and [peek] decides the widths.
 * [viewport]: what shows before scrolling (the room plus the end padding, which scrolls in last).
 */
fun choiceBarWidths(natural: List<Int>, divider: Int, available: Int, viewport: Int = available): List<Int> {
    if (natural.isEmpty()) return emptyList()
    val n = natural.size
    val room = available - divider * (n - 1)
    if (room <= 0) return natural
    val widest = natural.max()
    if (widest * n <= room) {
        val base = room / n
        val extra = room % n
        return List(n) { base + if (it < extra) 1 else 0 }
    }
    val spare = room - natural.sum()
    if (spare < 0) return peek(natural, divider, viewport)
    return natural.mapIndexed { i, w -> w + spare / n + if (i < spare % n) 1 else 0 }
}

/**
 * Widths for a bar that scrolls, so that it never ends neatly on the edge of a cell: a beginner
 * would not guess there is more. The cells before the edge grow until the cell under the edge
 * shows about half of itself; when less than a third of it would show, the cell before it is
 * the one cut in half instead.
 */
fun peek(natural: List<Int>, divider: Int, viewport: Int): List<Int> {
    val widths = natural.toMutableList()
    val starts = IntArray(widths.size)
    var x = 0
    widths.forEachIndexed { i, w ->
        starts[i] = x
        x += w + divider
    }
    val cut = widths.indices.firstOrNull { starts[it] + widths[it] > viewport } ?: return widths
    val shown = (viewport - starts[cut]).coerceAtLeast(0)
    val (target, grow) = when {
        shown * 3 > widths[cut] * 2 && cut >= 1 -> cut to shown - widths[cut] / 2
        shown * 3 < widths[cut] && cut >= 2 -> (cut - 1) to viewport - starts[cut - 1] - widths[cut - 1] / 2
        else -> return widths
    }
    if (grow <= 0) return widths
    for (i in 0 until target) widths[i] += grow / target + if (i < grow % target) 1 else 0
    return widths
}

/** [ChoiceBar] for a plain list of options, one of them chosen ([selected], or -1). */
@Composable
fun ChoiceBar(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minCellHeight: Dp = Touch.Min,
    onSelect: (Int) -> Unit,
) = ChoiceBar(
    options.mapIndexed { i, label -> Choice(label, i == selected, { onSelect(i) }, enabled = enabled) },
    modifier,
    minCellHeight = minCellHeight,
)

/**
 * The same control as one row: it fills the width with equal cells when they fit
 * ([choiceBarWidths]) and scrolls sideways when they do not. A row that scrolls shows that there
 * is more: a cell cut in half at the edge ([peek]), a soft fade on each side with more to see, and
 * the chosen cell scrolled into view when the bar first shows. The whole bar is one shape. For
 * rows of filters and choices over a list or the map, and forms whose options would wrap; over the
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
    val layoutDirection = LocalLayoutDirection.current
    val scroll = rememberScrollState()
    // Where each cell starts and how wide it is, from the last measure: to bring the chosen one in.
    val placed = remember(items.size) { IntArray(items.size * 2) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val viewportPx = with(density) { maxWidth.roundToPx() }
        val padStartPx = with(density) { contentPadding.calculateStartPadding(layoutDirection).roundToPx() }
        val padEndPx = with(density) { contentPadding.calculateEndPadding(layoutDirection).roundToPx() }
        val available = viewportPx - padStartPx - padEndPx
        val fadePx = with(density) { 24.dp.toPx() }
        val chosen = items.indexOfFirst { it.selected }
        LaunchedEffect(Unit) {
            if (chosen < 0) return@LaunchedEffect
            // Wait for the first measure: a bar that fits never scrolls and this simply stays put.
            val max = snapshotFlow { scroll.maxValue }.first { it in 1 until Int.MAX_VALUE }
            val start = padStartPx + placed[chosen * 2]
            val end = start + placed[chosen * 2 + 1]
            if (end > viewportPx) scroll.scrollTo((start + (end - start) / 2 - viewportPx / 2).coerceIn(0, max))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val before = scroll.value > 0
                    val after = scroll.value < scroll.maxValue
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val fade = fadePx.coerceAtMost(size.width / 4)
                    if (if (rtl) after else before) {
                        drawRect(
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = fade),
                            size = Size(fade, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    if (if (rtl) before else after) {
                        drawRect(
                            Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - fade, endX = size.width),
                            topLeft = Offset(size.width - fade, 0f),
                            size = Size(fade, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
                .horizontalScroll(scroll)
                .padding(contentPadding),
        ) {
            Layout(
                content = {
                    cells.forEach { cell ->
                        ChoiceCell(items[cell.index], cell.shape(), colors, multiple, minCellHeight, Modifier.widthIn(min = Touch.Min * 1.5f), fits = false)
                    }
                    repeat(cells.size - 1) { Box(Modifier.background(line)) }
                },
                modifier = Modifier
                    .clip(Radius.Control)
                    .background(container)
                    .border(width, line, Radius.Control)
                    .selectableGroup(),
            ) { measurables, _ ->
                val count = cells.size
                val cellMeasurables = measurables.take(count)
                val dividers = measurables.drop(count)
                val dividerPx = width.roundToPx()
                val natural = cellMeasurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
                val widths = choiceBarWidths(natural, dividerPx, available, viewport = viewportPx - padStartPx)
                val height = cellMeasurables.mapIndexed { i, m -> m.maxIntrinsicHeight(widths[i]) }.max()
                val placeables = cellMeasurables.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i], height)) }
                val lines = dividers.map { it.measure(Constraints.fixed(dividerPx, height)) }
                val total = widths.sum() + dividerPx * lines.size
                layout(total, height) {
                    var x = 0
                    placeables.forEachIndexed { i, p ->
                        if (i > 0) {
                            lines[i - 1].placeRelative(x, 0)
                            x += dividerPx
                        }
                        if (i * 2 + 1 < placed.size) {
                            placed[i * 2] = x
                            placed[i * 2 + 1] = p.width
                        }
                        p.placeRelative(x, 0)
                        x += p.width
                    }
                }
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
        // A cell of fixed width takes a second line (large text, long words, #118) before the ellipsis.
        maxLines = if (fits) 2 else 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        // In a cell of fixed width the label wraps, then ends with an ellipsis; in a scrolling bar the cell grows.
        modifier = if (fits) Modifier.weight(1f, fill = false) else Modifier,
    )
}
