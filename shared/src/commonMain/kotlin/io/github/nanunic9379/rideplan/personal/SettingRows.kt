package io.github.nanunic9379.rideplan.personal

import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import io.github.nanunic9379.rideplan.ui.largeText
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import io.github.nanunic9379.rideplan.resources.settings_advanced
import io.github.nanunic9379.rideplan.resources.tour_functions_collapsed
import io.github.nanunic9379.rideplan.resources.tour_functions_expanded
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.setting_details
import io.github.nanunic9379.rideplan.resources.setting_done
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * One line of a settings page (#499): the name of the setting and, at the end, a switch or the
 * current value with a chevron. Nothing else shows on the row: the explanation, a check-list of
 * key facts and any further options live in the bottom sheet that tapping the row (or its "i")
 * opens, where the same switch is repeated.
 *
 * - [checked] set: the row has a switch. With details, tapping the label opens the sheet and the
 *   switch toggles on its own; without any, the whole row toggles.
 * - [value] set (or neither): the row shows the current value; with details a tap opens the sheet,
 *   otherwise [onClick] goes to another page.
 * - [explanation], [facts], [options]: the sheet. [options] are the sub-options, in a grouped card.
 */
@Composable
fun SettingRow(
    title: String,
    icon: ImageVector? = null,
    checked: Boolean? = null,
    onChecked: (Boolean) -> Unit = {},
    value: String? = null,
    enabled: Boolean = true,
    explanation: String? = null,
    facts: List<String> = emptyList(),
    onClick: (() -> Unit)? = null,
    options: (@Composable ColumnScope.() -> Unit)? = null,
    key: String? = null,
    /** A second line under the title of a switch row that opens a sheet, or of a row that opens a page. */
    summary: String? = null,
) {
    // [key]: the search (#559) can send the rider here; the row then scrolls into view and flashes.
    Box(Modifier.settingFocus(key)) {
        SettingRowContent(title, icon, checked, onChecked, value, enabled, explanation, facts, onClick, options, summary)
    }
}

/**
 * A row drawn from its [SettingEntry] (#559): the title and the explanation come from the entry,
 * the same text the search finds. [explanation] can be replaced when the row says something else
 * in some state.
 */
@Composable
fun SettingRow(
    entry: SettingEntry,
    icon: ImageVector? = null,
    checked: Boolean? = null,
    onChecked: (Boolean) -> Unit = {},
    value: String? = null,
    enabled: Boolean = true,
    explanation: String? = entry.help?.let { stringResource(it) },
    facts: List<String> = emptyList(),
    onClick: (() -> Unit)? = null,
    options: (@Composable ColumnScope.() -> Unit)? = null,
) = SettingRow(stringResource(entry.title), icon, checked, onChecked, value, enabled, explanation, facts, onClick, options, entry.key)

/** Row titles may break long compound words with a hyphen (de) instead of in the middle of a word at large text (#118). */
@Composable
private fun rowTitleStyle() = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)

@Composable
private fun SettingRowContent(
    title: String,
    icon: ImageVector?,
    checked: Boolean?,
    onChecked: (Boolean) -> Unit,
    value: String?,
    enabled: Boolean,
    explanation: String?,
    facts: List<String>,
    onClick: (() -> Unit)?,
    options: (@Composable ColumnScope.() -> Unit)?,
    summary: String? = null,
) {
    val hasDetails = explanation != null || facts.isNotEmpty() || options != null
    var open by remember { mutableStateOf(false) }
    val alpha = if (enabled || hasDetails) 1f else 0.5f
    val titleColor = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
    if (checked != null && !hasDetails) {
        // Nothing to explain: the whole row is the switch.
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChecked)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) RowIcon(icon, alpha)
            Text(title, Modifier.weight(1f), style = rowTitleStyle(), color = titleColor)
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
        return
    }
    if (checked != null) {
        Row(Modifier.fillMaxWidth().heightIn(min = Touch.Glove), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = Touch.Glove)
                    .clickable(onClickLabel = stringResource(Res.string.setting_details), role = Role.Button) { open = true }
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icon != null) RowIcon(icon, alpha)
                // The "i" sits on the right, next to the switch, so every row ends in the same column (#516).
                if (summary != null) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = rowTitleStyle(), color = titleColor)
                        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else Text(title, Modifier.weight(1f), style = rowTitleStyle(), color = titleColor)
                Icon(
                    AppIcons.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                Modifier.heightIn(min = Touch.Glove).widthIn(min = 72.dp)
                    .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChecked)
                    .semantics { contentDescription = title },
                contentAlignment = Alignment.Center,
            ) { Switch(checked = checked, onCheckedChange = null, enabled = enabled) }
        }
    } else BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The value is capped at a share of the row instead of taking a weight: a weight left
        // the unused part of its share empty, so the chevron stopped short of the end.
        val valueMax = maxWidth * 0.4f
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
                .then(
                    when {
                        // A row with its own page or action opens it, even when it has help text (#938).
                        onClick != null && enabled -> Modifier.clickable(role = Role.Button, onClick = onClick)
                        hasDetails -> Modifier.clickable(onClickLabel = stringResource(Res.string.setting_details), role = Role.Button) { open = true }
                        else -> Modifier
                    },
                )
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) RowIcon(icon, alpha)
            if (summary != null) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = rowTitleStyle(), color = titleColor)
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (value != null && largeText()) {
                // Large text (#118): the value goes under the title instead of squeezing it.
                Column(Modifier.weight(1f)) {
                    Text(title, style = rowTitleStyle(), color = titleColor)
                    Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Text(title, Modifier.weight(1f), style = rowTitleStyle(), color = titleColor)
                if (value != null) {
                    Text(
                        value,
                        Modifier.widthIn(max = valueMax),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                }
            }
            if (hasDetails || (onClick != null && enabled)) {
                Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (open && hasDetails) {
        SettingSheet(title, checked, onChecked, enabled, explanation, facts, options) { open = false }
    }
}

/** The thin line between two rows of a [SettingGroup]. */
@Composable
fun SettingDivider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

/** A group of setting rows on one card, with an optional [title] above it. */
@Composable
fun SettingGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) SectionLabel(title, Modifier.padding(start = 4.dp))
        RowGroup(content = content)
    }
}

/**
 * The collapsed "Advanced" group at the end of a settings page (#896): one row that opens the rows
 * in [content] under it. It starts closed on every visit (nothing is saved), and opens by itself
 * when the search sent the rider to a row whose key is in [keys], so the row can scroll into view.
 */
@Composable
fun SettingAdvanced(keys: Set<String>, content: @Composable ColumnScope.() -> Unit) {
    val focusKey = LocalSettingFocus.current?.key
    var open by remember { mutableStateOf(focusKey != null && focusKey in keys) }
    LaunchedEffect(focusKey) { if (focusKey != null && focusKey in keys) open = true }
    val state = stringResource(if (open) Res.string.tour_functions_expanded else Res.string.tour_functions_collapsed)
    RowGroup {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
                .clickable(role = Role.Button) { open = !open }
                // A screen reader says whether the group is open, and can open or close it (#896).
                .semantics {
                    stateDescription = state
                    if (open) collapse { open = false; true } else expand { open = true; true }
                }
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.settings_advanced), Modifier.weight(1f), style = rowTitleStyle())
            Icon(
                AppIcons.Chevron,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(if (open) -90f else 90f),
            )
        }
        if (open) {
            SettingDivider()
            content()
        }
    }
}

/** A sub-option of a setting's sheet: its name and a switch, nothing more. */
@Composable
fun SettingOptionSwitch(title: String, checked: Boolean, enabled: Boolean = true, description: String? = null, onChange: (Boolean) -> Unit) {
    val alpha = if (enabled) 1f else 0.5f
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A sub-option of a setting's sheet that is one of several [options], in a segmented grid. */
@Composable
fun SettingChoices(
    options: List<String>,
    selected: Int,
    columns: Int? = null,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    Column(Modifier.padding(12.dp)) { ChoiceGrid(options, selected, columns = columns, enabled = enabled, onSelect = onSelect) }
}

/**
 * A setting with several choices: one row showing the current one; the sheet has the choices
 * ([note] explains them).
 */
@Composable
fun ChoiceSettingRow(
    title: String,
    options: List<String>,
    selected: Int,
    note: String? = null,
    facts: List<String> = emptyList(),
    columns: Int? = null,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    SettingRow(
        title,
        value = options.getOrNull(selected),
        enabled = enabled,
        explanation = note,
        facts = facts,
        options = { SettingChoices(options, selected, columns, enabled, onSelect) },
    )
}

/** [ChoiceSettingRow] drawn from its [SettingEntry] (#559): the note is the entry's help. */
@Composable
fun ChoiceSettingRow(
    entry: SettingEntry,
    options: List<String>,
    selected: Int,
    facts: List<String> = emptyList(),
    columns: Int? = null,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    SettingRow(
        entry,
        value = options.getOrNull(selected),
        enabled = enabled,
        facts = facts,
        options = { SettingChoices(options, selected, columns, enabled, onSelect) },
    )
}

/** The row the search sent the rider to (#559): the key to find and what to do once it was shown. */
class SettingFocus(val key: String, val done: () -> Unit)

val LocalSettingFocus = compositionLocalOf<SettingFocus?> { null }

/** The row with the search's [key] scrolls into view and flashes twice; other rows are left alone. */
@Composable
private fun Modifier.settingFocus(key: String?): Modifier {
    val focus = LocalSettingFocus.current
    if (key == null || focus == null || focus.key != key) return this
    val requester = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(key) {
        delay(200) // the page has been laid out
        requester.bringIntoView()
        repeat(2) {
            flash.animateTo(1f, tween(280))
            flash.animateTo(0f, tween(280))
        }
        focus.done()
    }
    val color = MaterialTheme.colorScheme.primaryContainer
    return this.bringIntoViewRequester(requester).drawBehind { drawRect(color.copy(alpha = flash.value)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingSheet(
    title: String,
    checked: Boolean?,
    onChecked: (Boolean) -> Unit,
    enabled: Boolean,
    explanation: String?,
    facts: List<String>,
    options: (@Composable ColumnScope.() -> Unit)?,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        // imePadding: a sheet can hold a text field (the numbers of a bike), the keyboard must not cover it.
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            // Scrolls on its own, so a large font never pushes "Done" off the screen.
            Column(
                // Bottom padding: the last card must not touch "Done" or be cut by the scroll edge (#945).
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        title,
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (checked != null) {
                        Box(
                            Modifier.heightIn(min = Touch.Glove).widthIn(min = 64.dp)
                                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChecked)
                                .semantics { contentDescription = title },
                            contentAlignment = Alignment.Center,
                        ) { Switch(checked = checked, onCheckedChange = null, enabled = enabled) }
                    }
                }
                if (explanation != null) {
                    Text(explanation, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (facts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        facts.forEach { fact ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                // A plain bullet: the lines are information, not things that were ticked off (#945).
                                Text("\u2022", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                Text(fact, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (options != null) {
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = Radius.Card,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) { Column(content = options) }
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).heightIn(min = Touch.Glove),
            ) { Text(stringResource(Res.string.setting_done)) }
        }
    }
}
