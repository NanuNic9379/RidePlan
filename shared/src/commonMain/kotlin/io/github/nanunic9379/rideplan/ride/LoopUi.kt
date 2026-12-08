package io.github.nanunic9379.rideplan.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.personal.distanceText
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.loop_about
import io.github.nanunic9379.rideplan.resources.loop_by_distance
import io.github.nanunic9379.rideplan.resources.loop_by_time
import io.github.nanunic9379.rideplan.resources.loop_cancel
import io.github.nanunic9379.rideplan.resources.loop_close
import io.github.nanunic9379.rideplan.resources.loop_find
import io.github.nanunic9379.rideplan.resources.loop_hint
import io.github.nanunic9379.rideplan.resources.loop_n
import io.github.nanunic9379.rideplan.resources.loop_need_start
import io.github.nanunic9379.rideplan.resources.loop_no_route
import io.github.nanunic9379.rideplan.resources.loop_not_covered
import io.github.nanunic9379.rideplan.resources.loop_other
import io.github.nanunic9379.rideplan.resources.loop_searching
import io.github.nanunic9379.rideplan.resources.loop_some_twice
import io.github.nanunic9379.rideplan.resources.loop_stats
import io.github.nanunic9379.rideplan.resources.loop_title
import io.github.nanunic9379.rideplan.resources.loop_use
import io.github.nanunic9379.rideplan.route.LoopCandidate
import io.github.nanunic9379.rideplan.route.LoopSearch
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Brand
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.map.MapState
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.util.toDpPadding
import org.maplibre.spatialk.geojson.BoundingBox

/** A loop that rides more than this share twice gets a note in the list. */
private const val TWICE_NOTE = 0.15

/**
 * The loop generator's sheet (#168), in place of the plan sheet: length or time, "Find loops",
 * then the loops found to pick one. The riding mode is the one in the chips above the map.
 */
@Composable
fun LoopSheet(
    setup: LoopSetup,
    /** The start of the plan: the loop starts and ends there. Null until one is set. */
    start: LatLon?,
    onChange: (LoopSetup) -> Unit,
    onFind: () -> Unit,
    onCancel: () -> Unit,
    onOther: () -> Unit,
    onUse: (LoopCandidate) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val units = LocalUnits.current
    val found = setup.found(start)
    Surface(
        shape = Radius.Sheet,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Loop, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(12.dp))
                Text(stringResource(Res.string.loop_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose, modifier = Modifier.size(Touch.Glove)) {
                    Icon(AppIcons.Close, contentDescription = stringResource(Res.string.loop_close))
                }
            }
            Text(
                stringResource(if (start == null) Res.string.loop_need_start else Res.string.loop_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChoiceGrid(
                listOf(stringResource(Res.string.loop_by_distance), stringResource(Res.string.loop_by_time)),
                if (setup.byTime) 1 else 0,
                enabled = !setup.searching,
                minCellHeight = Touch.Glove,
            ) { i -> onChange(setup.withByTime(i == 1)) }
            val amount = if (setup.byTime) durationText(setup.minutes * 60.0) else distanceText(setup.km)
            Text(stringResource(Res.string.loop_about, amount), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (setup.byTime) {
                Slider(
                    value = setup.minutes.toFloat(),
                    onValueChange = { onChange(setup.withMinutes(LoopSetup.minutesFromSlider(it))) },
                    valueRange = LoopSetup.MIN_MINUTES.toFloat()..LoopSetup.MAX_MINUTES.toFloat(),
                    steps = (LoopSetup.MAX_MINUTES - LoopSetup.MIN_MINUTES) / LoopSetup.MINUTES_STEP - 1,
                    enabled = !setup.searching,
                )
            } else {
                val (min, max, step) = LoopSetup.sliderRange(units)
                Slider(
                    value = LoopSetup.sliderFromKm(setup.km, units).toFloat(),
                    onValueChange = { onChange(setup.withKm(LoopSetup.kmFromSlider(it.toDouble(), units))) },
                    valueRange = min.toFloat()..max.toFloat(),
                    steps = ((max - min) / step).toInt() - 1,
                    enabled = !setup.searching,
                )
            }
            when (val phase = setup.phase) {
                is LoopSetup.Phase.Searching -> {
                    LinearProgressIndicator(
                        progress = { (phase.done.toFloat() / LoopSearch.MAX_ATTEMPTS).coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.loop_searching), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = Touch.Glove)) { Text(stringResource(Res.string.loop_cancel)) }
                    }
                }
                else -> {
                    if (phase == LoopSetup.Phase.NotCovered) {
                        Text(stringResource(Res.string.loop_not_covered), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    } else if (phase == LoopSetup.Phase.NoRoute) {
                        Text(stringResource(Res.string.loop_no_route), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                    if (found != null) {
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            found.loops.forEachIndexed { i, loop ->
                                LoopRow(i, loop, selected = i == found.selected) { onChange(setup.withSelected(i)) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FilledTonalButton(
                                onClick = onOther,
                                modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                                shape = Radius.Control,
                            ) {
                                Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                Text(stringResource(Res.string.loop_other), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = { found.chosen?.let(onUse) },
                                modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                                shape = Radius.Control,
                            ) {
                                Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                Text(stringResource(Res.string.loop_use), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        Button(
                            onClick = onFind,
                            enabled = start != null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                            shape = Radius.Control,
                        ) {
                            Icon(AppIcons.Loop, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(stringResource(Res.string.loop_find))
                        }
                    }
                }
            }
        }
    }
}

/** One loop found: its number, km and time; the chosen one is the orange line on the map. */
@Composable
private fun LoopRow(index: Int, loop: LoopCandidate, selected: Boolean, onSelect: () -> Unit) {
    Surface(
        shape = Radius.Control,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.loop_n, index + 1) + " · " +
                        stringResource(Res.string.loop_stats, distanceText(loop.km), durationText(loop.seconds)),
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (loop.overlap > TWICE_NOTE) {
                    Text(stringResource(Res.string.loop_some_twice), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The loops found (#168) on the map: the others quiet and grey, the chosen one in the ride's orange. */
@Composable
fun LoopLayers(found: LoopSetup.Phase.Found) {
    val others = found.loops.filterIndexed { i, _ -> i != found.selected }.filter { it.shape.size >= 2 }
    val othersJson = if (others.isEmpty()) EMPTY_FEATURES
    else others.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { lineJson(it.shape) }
    val chosen = found.chosen?.shape?.takeIf { it.size >= 2 }
    val otherSource = rememberGeoJsonSource(GeoJsonData.JsonString(othersJson))
    LineLayer(id = "loop-alt-casing", source = otherSource, color = const(Color.White), width = const(6.dp))
    LineLayer(id = "loop-alt", source = otherSource, color = const(Color(0xFF6B7280)), width = const(3.dp))
    val chosenSource = rememberGeoJsonSource(GeoJsonData.JsonString(chosen?.let(::lineJson) ?: EMPTY_FEATURES))
    LineLayer(id = "loop-casing", source = chosenSource, color = const(Color(0xFF7A3300)), width = const(7.dp))
    LineLayer(id = "loop-line", source = chosenSource, color = const(Brand.Orange), width = const(4.dp))
}

/** Frames every loop found, so the rider sees them side by side before picking one. */
suspend fun MapState.fitLoops(found: LoopSetup.Phase.Found, padding: PaddingValues) {
    val points = found.loops.flatMap { it.shape } + found.start
    animateCameraToBounds(
        BoundingBox(points.minOf { it.lon }, points.minOf { it.lat }, points.maxOf { it.lon }, points.maxOf { it.lat }),
        CameraFit(fitPadding = padding.toDpPadding(LayoutDirection.Ltr)),
    )
}
