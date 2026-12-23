package io.github.nanunic9379.rideplan.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import io.github.nanunic9379.rideplan.R
import io.github.nanunic9379.rideplan.RideDetectionRuntime
import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.ThemeMode
import io.github.nanunic9379.rideplan.profile.unitsFor
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Set-up of a launcher widget (#643): opened when the widget is placed and again from "Reconfigure"
 * (Android 12 and later). Three steps (preset, slots, tap and options) with a live preview at the
 * size of the widget. Backing out of the first step cancels, and Android removes the widget.
 */
class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Cancelled until Done: the launcher then does not keep the widget.
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val widgets = WidgetStore(this)
        val profile = RideDetectionRuntime.store(this)
        val options = AppWidgetManager.getInstance(this).getAppWidgetOptions(widgetId)
        val size = WidgetSize.ofDp(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110),
        )
        val start = widgets.config(widgetId) ?: WidgetConfig.of(WidgetPreset.START)
        setContent {
            val dark = when (profile.data.settings.theme) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            RidePlanTheme(dark = dark) {
                SetupScreen(widgets, profile, size, start, onCancel = { finish() }, onDone = { config, allow -> done(widgets, profile, config, allow) })
            }
        }
    }

    private fun done(widgets: WidgetStore, profile: ProfileStore, config: WidgetConfig, allow: Boolean) {
        if (allow && !profile.data.settings.widgetSummary) profile.update { it.copy(settings = it.settings.copy(widgetSummary = true)) }
        // The widgets draw the summary and the saved places as soon as they are saved.
        HomeWidgets.writeNow(this, profile)
        widgets.saveConfig(widgetId, config)
        lifecycleScope.launch {
            RidePlanWidget.refresh(this@WidgetConfigActivity, widgetId)
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}

private const val STEPS = 3

@Composable
private fun SetupScreen(
    widgets: WidgetStore,
    profile: ProfileStore,
    size: WidgetSize,
    start: WidgetConfig,
    onCancel: () -> Unit,
    onDone: (WidgetConfig, Boolean) -> Unit,
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(1) }
    var config by remember { mutableStateOf(start) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var allow by remember { mutableStateOf(profile.data.settings.widgetSummary || widgets.summaryAllowed) }
    val real = widgets.summary()
    val units = profile.data.settings.unitsFor(Locale.getDefault().country)
    val now = System.currentTimeMillis()
    val today = ((now + localUtcOffsetMinutes(now) * 60_000L).floorDiv(86_400_000L)).toInt()
    val summary = real ?: WidgetPreviewData.sample(today, units == Units.MILES, now)
    // The saved places the widget will show; with none yet, an example so the design can be seen (#755).
    val savedPlaces = WidgetPlaces.from(profile.data)
    val examplePlaces = savedPlaces.enabled && savedPlaces.places.isEmpty() && (config.presetValue == WidgetPreset.PLACES || config.slots.any { WidgetPlaceSlots.isPlace(it) })
    val previewPlaces = if (examplePlaces) WidgetPreviewData.samplePlaces(context) else savedPlaces
    val text = remember(units) { WidgetText(context, units == Units.MILES) }
    BackHandler { if (step > 1) step -= 1 else onCancel() }

    SetupSurface {
        // The title, the step and the live preview stay on top: every change in the steps below shows at once.
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.widget_setup_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.widget_setup_step, step, STEPS, stepName(step)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            val model = WidgetModels.build(text, context, config, summary, allowed = true, size = size, today = today, places = previewPlaces)
            WidgetPreview(model, size)
            if (examplePlaces) {
                Text(stringResource(R.string.widget_preview_sample_places), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (real == null && config.presetValue != WidgetPreset.PLACES) {
                Text(stringResource(R.string.widget_preview_sample), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (step) {
                1 -> PresetStep(text, config) { preset -> config = config.withPreset(preset).copy(hideSensitive = config.hideSensitive, theme = config.theme); selected = null }
                2 -> SlotStep(text, config, summary, today, selected, { selected = it }, { config = it }, savedPlaces.places)
                else -> OptionStep(text, config, allow, { config = it }, { allow = it })
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (step > 1) step -= 1 else onCancel() }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(stringResource(if (step > 1) R.string.widget_back else R.string.widget_cancel))
            }
            Button(onClick = { if (step < STEPS) step += 1 else onDone(config, allow) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(stringResource(if (step < STEPS) R.string.widget_next else R.string.widget_done))
            }
        }
    }
}

/** Root of the set-up screen: a Surface sets the on-surface content colour, so plain text is readable in dark mode too. */
@Composable
internal fun SetupSurface(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.safeDrawingPadding(), content = content)
    }
}

@Composable
private fun stepName(step: Int): String = stringResource(
    when (step) {
        1 -> R.string.widget_step_preset
        2 -> R.string.widget_step_slots
        else -> R.string.widget_step_options
    },
)

@Composable
internal fun PresetStep(text: WidgetText, config: WidgetConfig, pick: (WidgetPreset) -> Unit) {
    Text(stringResource(R.string.widget_preset_intro), style = MaterialTheme.typography.bodyMedium)
    WidgetPreset.entries.forEach { preset ->
        Choice(text.preset(preset), text.presetNote(preset), config.presetValue == preset) { pick(preset) }
    }
}

@Composable
private fun SlotIcon(icon: WidgetIcon?, tint: androidx.compose.ui.graphics.Color) {
    if (icon != null) androidx.compose.material3.Icon(painterResource(icon.res), null, Modifier.size(22.dp), tint = tint)
}

private fun groupIcon(group: WidgetSlotGroup): WidgetIcon = when (group) {
    WidgetSlotGroup.RIDES -> WidgetIcon.ROUTE
    WidgetSlotGroup.TOTALS -> WidgetIcon.BARS
    WidgetSlotGroup.BIKE -> WidgetIcon.GAUGE
    WidgetSlotGroup.FUEL -> WidgetIcon.PUMP
    WidgetSlotGroup.NEXT_RIDE -> WidgetIcon.FLAG
    WidgetSlotGroup.PLACES -> WidgetIcon.PLACE_PIN
}

@Composable
internal fun SlotStep(
    text: WidgetText,
    config: WidgetConfig,
    summary: WidgetSummary,
    today: Int,
    selected: Int?,
    select: (Int?) -> Unit,
    change: (WidgetConfig) -> Unit,
    places: List<WidgetPlace> = emptyList(),
) {
    // The Places preset follows the saved places by itself: nothing to pick (#755).
    if (config.presetValue == WidgetPreset.PLACES) {
        Text(stringResource(R.string.widget_slots_places), style = MaterialTheme.typography.bodyMedium)
        return
    }
    Text(stringResource(R.string.widget_slots_intro), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.widget_slots_taller), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (config.slots.isEmpty()) {
        Text(stringResource(R.string.widget_slots_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    config.slots.forEachIndexed { index, id ->
        val slot = WidgetSlot.of(id)
        val named = (WidgetPlaceSlots.parse(id) as? WidgetPlaceSlot.Named)?.placeId
        val place = named?.let { n -> places.firstOrNull { it.id == n } }
        val isSelected = selected == index
        Card(
            colors = CardDefaults.cardColors(containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant),
            border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            modifier = Modifier.fillMaxWidth().semantics { this.selected = isSelected },
        ) {
            Row(Modifier.fillMaxWidth().clickable { select(if (isSelected) null else index) }.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SlotIcon(if (named != null) WidgetIcon.ofPlace(place?.icon) else WidgetModels.iconOf(slot), MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(vertical = 10.dp, horizontal = 10.dp)) {
                    Text("${index + 1}. ${if (named != null) place?.name ?: stringResource(R.string.widget_slot_place_next) else text.label(slot)}", fontWeight = FontWeight.Medium)
                    Text(
                        if (slot == WidgetSlot.PLACE_NEXT || named != null) stringResource(R.string.widget_go_to_this_place) else text.value(slot, WidgetValues.valueOf(slot, summary, today), today, hidden = false),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SmallButton("↑", stringResource(R.string.widget_move_up), index > 0) { change(config.movedSlot(index, index - 1)); select(index - 1) }
                SmallButton("↓", stringResource(R.string.widget_move_down), index < config.slots.lastIndex) { change(config.movedSlot(index, index + 1)); select(index + 1) }
                SmallButton("✕", stringResource(R.string.widget_remove), true) { change(config.withoutSlot(index)); select(null) }
            }
        }
    }
    val full = config.slots.size >= WIDGET_MAX_SLOTS
    Text(
        when {
            selected != null -> stringResource(R.string.widget_catalog_replace, selected + 1)
            full -> stringResource(R.string.widget_catalog_full, WIDGET_MAX_SLOTS)
            else -> stringResource(R.string.widget_catalog_add)
        },
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
    )
    WidgetSlotGroup.entries.forEach { group ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SlotIcon(groupIcon(group), MaterialTheme.colorScheme.primary)
            Text(text.group(group), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        // The Places group: the next free place, then each saved place by name, in the order of the Home row (#755).
        val options = if (group == WidgetSlotGroup.PLACES) {
            listOf(Triple(WidgetSlot.PLACE_NEXT.id, stringResource(R.string.widget_slot_place_next), WidgetIcon.PLACE_PIN)) +
                places.map { Triple(WidgetPlaceSlots.slotId(it.id), it.name, WidgetIcon.ofPlace(it.icon)) }
        } else {
            WidgetSlot.entries.filter { it.group == group }.map { Triple(it.id, text.label(it), WidgetModels.iconOf(it) ?: WidgetIcon.PLACE_PIN) }
        }
        options.forEach { (slotId, label, icon) ->
            val enabled = selected != null || !full
            val slot = WidgetSlot.of(slotId)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled) {
                    change(config.withSlotId(selected ?: config.slots.size, slotId))
                    select(null)
                }.defaultMinSize(minHeight = 48.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SlotIcon(icon, if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline)
                Text(label, Modifier.weight(1f).padding(horizontal = 10.dp), color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(
                    if (group == WidgetSlotGroup.PLACES) stringResource(R.string.widget_go_to_this_place) else text.value(slot, WidgetValues.valueOf(slot, summary, today), today, hidden = false),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Text(stringResource(R.string.widget_catalog_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun OptionStep(text: WidgetText, config: WidgetConfig, allow: Boolean, change: (WidgetConfig) -> Unit, setAllow: (Boolean) -> Unit) {
    // A Places widget has no widget-wide tap: every tile starts its own trip (#755).
    val placesOnly = config.presetValue == WidgetPreset.PLACES
    val hasPlaces = placesOnly || config.slots.any { WidgetPlaceSlots.isPlace(it) }
    if (!placesOnly) {
        Text(stringResource(R.string.widget_tap_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        WidgetTap.entries.forEach { tap -> Choice(text.tap(tap), text.tapNote(tap), config.tapValue == tap) { change(config.copy(tap = tap.id)) } }
    }
    Text(stringResource(R.string.widget_options_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    if (hasPlaces) {
        SwitchRow(stringResource(R.string.widget_hide_places_title), stringResource(R.string.widget_hide_places_note), config.hidePlaceNames) { change(config.copy(hidePlaceNames = it)) }
    }
    if (!placesOnly) {
        if (config.presetValue == WidgetPreset.FUEL || config.slots.any { it == WidgetSlot.FUEL_LEFT.id || it == WidgetSlot.KM_LEFT.id }) {
            SwitchRow(stringResource(R.string.widget_fuel_buttons_title), stringResource(R.string.widget_fuel_buttons_note), config.fuelButtons) { change(config.copy(fuelButtons = it)) }
        }
        SwitchRow(stringResource(R.string.widget_hide_title), stringResource(R.string.widget_hide_note), config.hideSensitive) { change(config.copy(hideSensitive = it)) }
        SwitchRow(stringResource(R.string.widget_allow_title), stringResource(R.string.widget_allow_note), allow, setAllow)
    }
    Text(stringResource(R.string.widget_theme_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidgetTheme.entries.forEach { theme ->
            val chosen = config.themeValue == theme
            OutlinedButton(
                onClick = { change(config.copy(theme = theme.id)) },
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).semantics { selected = chosen },
                border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            ) { Text(text.theme(theme), fontSize = 13.sp, maxLines = 2) }
        }
    }
}

@Composable
private fun Choice(title: String, note: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton, onClick = onClick).defaultMinSize(minHeight = 56.dp)
            .background(if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = chosen, onClick = null, modifier = Modifier.padding(8.dp))
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchRow(title: String, note: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChecked, modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun SmallButton(glyph: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp).semantics { contentDescription = description }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
        Text(glyph, fontSize = 18.sp)
    }
}

/** The widget as it will look on the home screen, at its real size, drawn from the same tree as the Glance widget. */
@Composable
internal fun WidgetPreview(model: WidgetModel, size: WidgetSize) {
    val context = LocalContext.current
    val palette = WidgetPalette.of(model.theme)
    // Typical phone sizes of the launcher grid (the guide's minimums are a little smaller).
    val w = if (size == WidgetSize.S2X1 || size == WidgetSize.S2X2) 156 else 320
    val h = size.nominalHeightDp
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.widget_preview_title, size.name.removePrefix("S").lowercase()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier.width(w.dp).height(h.dp).clip(RoundedCornerShape(WidgetInsets.DEFAULT.cornerDp.dp)).background(palette.surface.compose(context)).padding(horizontal = WidgetInsets.DEFAULT.horizontalDp.dp, vertical = WidgetInsets.DEFAULT.forHeight(h).verticalDp.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            PreviewNode(model.root, palette)
        }
    }
}

@Composable
private fun PreviewIcon(icon: WidgetIcon, color: androidx.compose.ui.graphics.Color, dp: Int) {
    androidx.compose.material3.Icon(painterResource(icon.res), null, Modifier.size(dp.dp), tint = color)
}

/** Text of the preview with the plain line height of a widget: Material text carries a 24 sp one that no widget has. */
@Composable
private fun WText(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    overflow: androidx.compose.ui.text.style.TextOverflow = androidx.compose.ui.text.style.TextOverflow.Clip,
    color: androidx.compose.ui.graphics.Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight? = null,
) {
    Text(text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, lineHeight = fontSize * 1.2f, maxLines = maxLines, overflow = overflow)
}

@Composable
private fun PreviewNode(node: WidgetNode, palette: WidgetPalette) {
    val context = LocalContext.current
    val text = palette.text.compose(context)
    val subtle = palette.subtle.compose(context)
    val accent = palette.accent.compose(context)
    val onAccent = palette.onAccent.compose(context)
    when (node) {
        is WidgetNode.Text -> WText(
            node.text,
            maxLines = if (node.role == WidgetRole.NOTE) 3 else 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            color = if (node.muted || node.role == WidgetRole.LABEL) subtle else text,
            fontSize = WidgetStyle.size(node.role, node.muted).sp,
            fontWeight = if (node.muted || node.role == WidgetRole.LABEL || node.role == WidgetRole.NOTE) FontWeight.Medium else FontWeight.Bold,
        )
        is WidgetNode.Gap -> Spacer(Modifier.height(node.dp.dp))
        is WidgetNode.Button -> Box(
            Modifier.clip(RoundedCornerShape(18.dp)).background(accent).padding(horizontal = 12.dp, vertical = WidgetStyle.BUTTON_VPAD_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                node.icon?.let { PreviewIcon(it, onAccent, WidgetStyle.BUTTON_ICON_DP); Spacer(Modifier.width(5.dp)) }
                WText(node.text, maxLines = 1, color = onAccent, fontSize = WidgetStyle.BUTTON_SP.sp, fontWeight = FontWeight.Bold)
            }
        }
        is WidgetNode.Header -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(painterResource(R.drawable.widget_app_icon), null, Modifier.size(WidgetStyle.LOGO_DP.dp))
            Spacer(Modifier.width(6.dp))
            WText(node.context, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = text, fontSize = WidgetStyle.HEADER_SP.sp, fontWeight = FontWeight.Medium)
            if (node.locked) { PreviewIcon(WidgetIcon.LOCK, subtle, WidgetStyle.HEADER_ICON_DP); Spacer(Modifier.width(3.dp)) }
            if (node.trailing.isNotEmpty()) WText(node.trailing, maxLines = 1, color = subtle, fontSize = WidgetStyle.TRAILING_SP.sp)
        }
        is WidgetNode.Link -> Row(verticalAlignment = Alignment.CenterVertically) {
            node.icon?.let { PreviewIcon(it, accent, WidgetStyle.LABEL_ICON_DP); Spacer(Modifier.width(4.dp)) }
            WText(node.text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = accent, fontSize = WidgetStyle.LINK_SP.sp, fontWeight = FontWeight.Bold)
        }
        is WidgetNode.Cell -> Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                node.icon?.let { PreviewIcon(it, subtle, WidgetStyle.LABEL_ICON_DP); Spacer(Modifier.width(3.dp)) }
                WText(node.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = subtle, fontSize = WidgetStyle.size(WidgetRole.LABEL, false).sp, fontWeight = FontWeight.Medium)
            }
            WText(
                node.value,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                color = if (node.warn) palette.warn.compose(context) else if (node.muted) subtle else text,
                fontSize = WidgetStyle.size(node.role, node.muted).sp,
                fontWeight = if (node.muted) FontWeight.Medium else FontWeight.Bold,
            )
            node.bar?.let { bar ->
                Spacer(Modifier.height(3.dp))
                Box(Modifier.fillMaxWidth().height(WidgetStyle.BAR_DP.dp).clip(RoundedCornerShape(WidgetStyle.BAR_DP.dp)).background(palette.tile.compose(context))) {
                    Box(Modifier.fillMaxWidth(bar.coerceIn(0f, 1f)).height(WidgetStyle.BAR_DP.dp).background(if (node.warn) palette.warn.compose(context) else accent))
                }
            }
        }
        is WidgetNode.AddTile -> Box(
            Modifier.fillMaxWidth().height((node.heightDp ?: if (node.compact) WidgetStyle.TILE_COMPACT_DP else WidgetStyle.TILE_DP).dp)
                .clip(RoundedCornerShape(if (node.heightDp != null && node.compact) (node.heightDp / 2).dp else if (node.heightDp != null) 14.dp else 10.dp)).background(palette.tile.compose(context)),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PreviewIcon(WidgetIcon.PLUS, accent, WidgetStyle.LABEL_ICON_DP)
                Spacer(Modifier.width(3.dp))
                WText(node.label, maxLines = 1, color = accent, fontSize = WidgetStyle.size(WidgetRole.LABEL, false).sp, fontWeight = FontWeight.Bold)
            }
        }
        is WidgetNode.PlaceTile -> Box(
            Modifier.fillMaxWidth().height(node.heightDp.dp).clip(RoundedCornerShape(if (node.chip) (node.heightDp / 2).dp else 14.dp)).background(palette.tile.compose(context)).padding(horizontal = if (node.chip) 10.dp else 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (node.chip) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PreviewIcon(node.icon, accent, WidgetStyle.PLACE_ICON_DP)
                    Spacer(Modifier.width(6.dp))
                    WText(node.name, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = text, fontSize = WidgetStyle.PLACE_SP.sp, fontWeight = FontWeight.Medium)
                }
            } else {
                Column {
                    PreviewIcon(node.icon, accent, WidgetStyle.PLACE_ICON_DP)
                    WText(node.name, Modifier.fillMaxWidth(), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = text, fontSize = WidgetStyle.PLACE_SP.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        is WidgetNode.Tap -> Box(Modifier.fillMaxWidth()) { PreviewNode(node.child, palette) }
        is WidgetNode.Line -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            node.icon?.let { PreviewIcon(it, subtle, WidgetStyle.LABEL_ICON_DP); Spacer(Modifier.width(4.dp)) }
            WText(node.label, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = subtle, fontSize = WidgetStyle.size(WidgetRole.LABEL, false).sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(4.dp))
            WText(node.value, maxLines = 1, color = if (node.warn) palette.warn.compose(context) else if (node.muted) subtle else text, fontSize = (if (node.muted) 12 else WidgetStyle.LINE_SP).sp, fontWeight = FontWeight.Bold)
        }
        is WidgetNode.Col -> Column(if (node.fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            node.items.forEach { if (it is WidgetNode.Flex) Spacer(Modifier.weight(1f)) else PreviewNode(it, palette) }
        }
        is WidgetNode.Flex -> Unit
        is WidgetNode.Row -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            node.items.forEachIndexed { index, item ->
                Box(Modifier.weight(1f).padding(end = if (index < node.items.lastIndex) WidgetStyle.CELL_GAP_DP.dp else 0.dp)) { PreviewNode(item, palette) }
            }
        }
    }
}

/** Example numbers for the preview before the app has saved a summary: clearly marked as an example. */
object WidgetPreviewData {
    /** Example places for the set-up preview of a rider with none saved yet (#755): clearly marked as an example. */
    fun samplePlaces(context: android.content.Context): WidgetPlaces = WidgetPlaces(
        enabled = true,
        places = listOf(
            WidgetPlace("example-1", context.getString(R.string.widget_example_home), io.github.nanunic9379.rideplan.profile.PlaceIcon.HOME.key),
            WidgetPlace("example-2", context.getString(R.string.widget_example_work), io.github.nanunic9379.rideplan.profile.PlaceIcon.WORK.key),
            WidgetPlace("example-3", context.getString(R.string.widget_example_garage), io.github.nanunic9379.rideplan.profile.PlaceIcon.GARAGE.key),
        ),
    )

    fun sample(today: Int, miles: Boolean, updatedAt: Long = 0): WidgetSummary = WidgetSummary(
        miles = miles,
        rideCount = 38,
        days = listOf(WidgetDay(today, 212.0)),
        lastRide = WidgetLastRide(day = today - 2, km = 86.2, seconds = 7_500),
        bike = WidgetBike(
            12_480, 520, serviceTask = io.github.nanunic9379.rideplan.profile.MaintenanceTask.ENGINE_OIL, name = "Moto Guzzi V7", safeRangeKm = 252, tankLitres = 16.0, kmSinceRefuel = 112,
            fuelLitres = 9.0, fuelKm = 127, fuelFraction = 0.56, refuelAt = if (updatedAt > 0) updatedAt - 4 * 86_400_000L else null,
        ),
        nextRide = WidgetNextRide("sample", 142.0, today + 2, null, litres = 7.7, cost = 14.2),
        updatedAt = updatedAt,
    )
}
