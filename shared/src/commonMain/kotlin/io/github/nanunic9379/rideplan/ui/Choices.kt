package io.github.nanunic9379.rideplan.ui

import androidx.compose.foundation.layout.Arrangement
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

/** Segment [index] of [count] in a segmented control, with the corners of a button. */
@Composable
fun segmentShape(index: Int, count: Int): Shape =
    SegmentedButtonDefaults.itemShape(index, count, baseShape = Radius.Control)
