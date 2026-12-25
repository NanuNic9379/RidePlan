package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.settings_advanced
import io.github.nanunic9379.rideplan.ride.SettingsSection
import io.github.nanunic9379.rideplan.resources.settings_search_clear
import io.github.nanunic9379.rideplan.resources.settings_search_count
import io.github.nanunic9379.rideplan.resources.settings_search_empty_text
import io.github.nanunic9379.rideplan.resources.settings_search_empty_title
import io.github.nanunic9379.rideplan.resources.settings_search_hint
import io.github.nanunic9379.rideplan.resources.settings_search_suggest
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The search field at the top of Settings (#559): a pill, 48 dp tall, with a magnifier and, once
 * something is typed, a button that clears it. It is a navigation aid, so it has no switch. What
 * is typed stays in memory while Settings is open; it is never saved or sent.
 */
@Composable
fun SettingsSearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val focused = source.collectIsFocusedAsState().value
    val hint = stringResource(Res.string.settings_search_hint)
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().heightIn(min = Touch.Min)
            .background(colors.surfaceContainerHigh, CircleShape)
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant, CircleShape)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(AppIcons.Search, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(24.dp))
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.weight(1f).semantics { contentDescription = hint },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            interactionSource = source,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = Touch.Min), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQuery("") }, modifier = Modifier.size(Touch.Min)) {
                Icon(AppIcons.Close, contentDescription = stringResource(Res.string.settings_search_clear))
            }
        } else {
            Box(Modifier.size(width = 4.dp, height = Touch.Min))
        }
    }
}

/**
 * What the search found (#559), in one flat card: the name of the setting, under it its group and,
 * when only the help text matched, a piece of that text. A plain switch can be flipped right here;
 * every other row opens its page, which scrolls to it.
 */
@Composable
fun SettingsSearchResults(query: String, store: ProfileStore, rides: RideScreenState, platform: PlatformActions?) {
    val advancedLabel = stringResource(Res.string.settings_advanced)
    val rows = SettingEntries.all.filter { it.available(platform) }.map { e ->
        SettingsSearch.rowOf(
            e,
            title = stringResource(e.title),
            group = SettingsSearch.groupLabel(stringResource(e.section.title), e.advanced, advancedLabel),
            help = e.help?.let { stringResource(it) },
            synonyms = e.synonyms?.let { stringResource(it) },
        )
    }
    val hits = SettingsSearch.search(rows, query)
    if (hits.isEmpty()) {
        SettingsSearchEmpty(query, platform)
        return
    }
    val entries = SettingEntries.all.associateBy { it.key }
    Text(
        pluralStringResource(Res.plurals.settings_search_count, hits.size, hits.size),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        // The count is read out as it changes while typing.
        modifier = Modifier.padding(start = 4.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite },
    )
    RowGroup {
        hits.forEachIndexed { i, hit ->
            if (i > 0) SettingDivider()
            val entry = entries.getValue(hit.row.key)
            val toggle = entry.toggle
            if (toggle != null) {
                val on = toggle.read(store.data.settings)
                SearchResultRow(
                    hit,
                    trailing = { Switch(checked = on, onCheckedChange = null) },
                    modifier = Modifier.toggleable(
                        value = on,
                        role = Role.Switch,
                        onValueChange = { v -> store.editSettings { toggle.write(this, v) } },
                    ),
                )
            } else {
                SearchResultRow(
                    hit,
                    trailing = { Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    modifier = Modifier.clickable(role = Role.Button) {
                        val page = entry.page
                        // An Advanced row opens its group first; a row that is an option of another row scrolls to that one.
                        val target = entry.scrollTo ?: entry.key
                        if (page != null) {
                            // The page of About and updates holds rows of its own (#896).
                            if (entry.section == SettingsSection.ABOUT) rides.settingFocus = target
                            rides.open(page)
                        } else {
                            rides.settingFocus = target
                            rides.open(Dest.SettingsGroup(entry.section))
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchResultRow(hit: SettingHit, trailing: @Composable () -> Unit, modifier: Modifier) {
    val highlight = MaterialTheme.colorScheme.primaryContainer
    Row(
        modifier.fillMaxWidth().heightIn(min = Touch.Glove).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            // One line each, cut with an ellipsis: a long name must not push the group away (D1).
            Text(
                highlighted(hit.row.title, hit.titleMarks, highlight),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val second = buildAnnotatedString {
                append(hit.row.group)
                if (hit.snippet != null) {
                    append(" · ")
                    append(highlighted(hit.snippet, hit.snippetMarks, highlight))
                }
            }
            Text(
                second,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

private fun highlighted(text: String, marks: List<Mark>, background: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    var at = 0
    for (m in marks) {
        if (m.start < at || m.end > text.length) continue
        append(text.substring(at, m.start))
        withStyle(SpanStyle(background = background)) { append(text.substring(m.start, m.end)) }
        at = m.end
    }
    append(text.substring(at))
}

/** Nothing found: say so, and let the rider tell us what was missing. */
@Composable
private fun SettingsSearchEmpty(query: String, platform: PlatformActions?) {
    val report = platform?.reportProblem
    Column(
        Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(AppIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
        Text(
            stringResource(Res.string.settings_search_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            // Announced when it appears.
            modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
        )
        Text(
            stringResource(Res.string.settings_search_empty_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (report != null && platform != null) {
            Button(
                onClick = { report(ProblemReport.suggestionSubject(platform.versionName), ProblemReport.suggestionBody(platform.versionName, query.trim())) },
                modifier = Modifier.heightIn(min = Touch.Min),
            ) { Text(stringResource(Res.string.settings_search_suggest)) }
        }
    }
}
