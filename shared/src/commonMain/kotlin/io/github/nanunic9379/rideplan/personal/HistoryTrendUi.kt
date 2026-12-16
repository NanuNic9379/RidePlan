package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.log.LeanScale
import io.github.nanunic9379.rideplan.profile.HistoryFigures
import io.github.nanunic9379.rideplan.profile.HistoryFilter
import io.github.nanunic9379.rideplan.profile.MetricTrend
import io.github.nanunic9379.rideplan.profile.MonthHistory
import io.github.nanunic9379.rideplan.profile.SurfaceFilter
import io.github.nanunic9379.rideplan.profile.TechniqueMetric
import io.github.nanunic9379.rideplan.profile.TechniqueTrend
import io.github.nanunic9379.rideplan.profile.TechniqueTrendResult
import io.github.nanunic9379.rideplan.profile.TrendStats
import io.github.nanunic9379.rideplan.profile.TrendVerdict
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.filter_show
import io.github.nanunic9379.rideplan.resources.filter_any
import io.github.nanunic9379.rideplan.resources.filter_bike
import io.github.nanunic9379.rideplan.resources.filter_reset
import io.github.nanunic9379.rideplan.resources.history_curves
import io.github.nanunic9379.rideplan.resources.history_curves_missing
import io.github.nanunic9379.rideplan.resources.history_lean_title
import io.github.nanunic9379.rideplan.resources.history_none
import io.github.nanunic9379.rideplan.resources.history_outings
import io.github.nanunic9379.rideplan.resources.history_partial
import io.github.nanunic9379.rideplan.resources.history_time_missing
import io.github.nanunic9379.rideplan.resources.how_all_surfaces
import io.github.nanunic9379.rideplan.resources.how_based_on
import io.github.nanunic9379.rideplan.resources.how_excluded
import io.github.nanunic9379.rideplan.resources.how_excluded_title
import io.github.nanunic9379.rideplan.resources.how_filter_title
import io.github.nanunic9379.rideplan.resources.how_info_title
import io.github.nanunic9379.rideplan.resources.how_more_outings
import io.github.nanunic9379.rideplan.resources.stats_time
import io.github.nanunic9379.rideplan.resources.surface_title
import io.github.nanunic9379.rideplan.resources.surface_unknown
import io.github.nanunic9379.rideplan.resources.trend_axis_braking_bad
import io.github.nanunic9379.rideplan.resources.trend_axis_braking_good
import io.github.nanunic9379.rideplan.resources.trend_axis_consistency_bad
import io.github.nanunic9379.rideplan.resources.trend_axis_consistency_good
import io.github.nanunic9379.rideplan.resources.trend_axis_smooth_bad
import io.github.nanunic9379.rideplan.resources.trend_axis_smooth_good
import io.github.nanunic9379.rideplan.resources.trend_axis_speed_bad
import io.github.nanunic9379.rideplan.resources.trend_axis_speed_good
import io.github.nanunic9379.rideplan.resources.trend_band_legend
import io.github.nanunic9379.rideplan.resources.trend_braking_text
import io.github.nanunic9379.rideplan.resources.trend_braking_title
import io.github.nanunic9379.rideplan.resources.trend_chart_description
import io.github.nanunic9379.rideplan.resources.trend_consistency_text
import io.github.nanunic9379.rideplan.resources.trend_consistency_title
import io.github.nanunic9379.rideplan.resources.trend_intro
import io.github.nanunic9379.rideplan.resources.trend_latest_words
import io.github.nanunic9379.rideplan.resources.trend_left_out
import io.github.nanunic9379.rideplan.resources.trend_rule
import io.github.nanunic9379.rideplan.resources.trend_scope
import io.github.nanunic9379.rideplan.resources.trend_sentence_dropping
import io.github.nanunic9379.rideplan.resources.trend_sentence_improving
import io.github.nanunic9379.rideplan.resources.trend_sentence_steady
import io.github.nanunic9379.rideplan.resources.trend_sentence_unclear
import io.github.nanunic9379.rideplan.resources.trend_smooth_text
import io.github.nanunic9379.rideplan.resources.trend_smooth_title
import io.github.nanunic9379.rideplan.resources.trend_speed_text
import io.github.nanunic9379.rideplan.resources.trend_speed_title
import io.github.nanunic9379.rideplan.resources.trend_words_braking
import io.github.nanunic9379.rideplan.resources.trend_words_consistency
import io.github.nanunic9379.rideplan.resources.trend_words_smooth
import io.github.nanunic9379.rideplan.resources.trend_words_speed
import io.github.nanunic9379.rideplan.resources.trend_worst
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The text of a surface filter on a chip: "All surfaces" when it keeps them all. */
@Composable
internal fun surfaceFilterText(f: SurfaceFilter): String = when (f) {
    SurfaceFilter.ANY -> stringResource(Res.string.how_all_surfaces)
    SurfaceFilter.UNSPECIFIED -> stringResource(Res.string.surface_unknown)
    else -> stringResource(surfaceText(f.surface))
}

/**
 * The bike and road surface filter of Month by month and How you ride (#593): two chips that open
 * one bottom sheet, like the rides list. The chips say what is really applied ([bikeLabel],
 * [surfaceLabel]); the bike chip is left out when there is only one bike. [extra] adds more chips
 * after them. [count] says how many outings a filter would keep.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatsFilterBar(
    bikes: List<String>,
    filter: HistoryFilter,
    bikeLabel: String,
    surfaceLabel: String,
    count: (HistoryFilter) -> Int,
    onChange: (HistoryFilter) -> Unit,
    extra: @Composable () -> Unit = {},
) {
    var sheet by remember { mutableStateOf(false) }
    if (sheet) StatsFilterSheet(bikes, filter, count, onChange, onDismiss = { sheet = false })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (bikes.size > 1) FilterChipWithArrow(bikeLabel, filter.bike != null) { sheet = true }
        FilterChipWithArrow(surfaceLabel, filter.surface != SurfaceFilter.ANY) { sheet = true }
        extra()
    }
}

/** A chip that opens something: the little arrow says so. */
@Composable
internal fun FilterChipWithArrow(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        trailingIcon = { Icon(AppIcons.Chevron, contentDescription = null, modifier = Modifier.size(18.dp).rotate(90f)) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatsFilterSheet(
    bikes: List<String>,
    current: HistoryFilter,
    count: (HistoryFilter) -> Int,
    onChange: (HistoryFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var q by remember { mutableStateOf(current) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(Res.string.how_filter_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (bikes.size > 1) {
                SectionLabel(stringResource(Res.string.filter_bike))
                val choices = listOf(null) + bikes
                ChoiceGrid(
                    choices.map { it ?: stringResource(Res.string.filter_any) },
                    choices.indexOfFirst { if (it == null) q.bike == null else q.bike.equals(it, ignoreCase = true) },
                ) { q = q.copy(bike = choices[it]) }
            }
            SectionLabel(stringResource(Res.string.surface_title))
            ChoiceGrid(
                SurfaceFilter.entries.map { f ->
                    when (f) {
                        SurfaceFilter.ANY -> stringResource(Res.string.filter_any)
                        SurfaceFilter.UNSPECIFIED -> stringResource(Res.string.surface_unknown)
                        else -> stringResource(surfaceText(f.surface))
                    }
                },
                SurfaceFilter.entries.indexOf(q.surface),
            ) { q = q.copy(surface = SurfaceFilter.entries[it]) }
            val n = count(q)
            Button(
                onClick = { onChange(q); onDismiss() },
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) {
                Text(pluralStringResource(Res.plurals.filter_show, n, n), style = MaterialTheme.typography.titleMedium)
            }
            TextButton(onClick = { q = HistoryFilter() }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.filter_reset))
            }
        }
    }
}

/**
 * Month by month (#296 E5, #593): per month its outings and distance and one stacked bar with the
 * bands of the lean scale that were ridden. A tap opens the month's details: riding time and
 * curves, and from how many outings each comes. A figure the recordings cannot give is said to be
 * missing, never shown as 0.
 */
@Composable
internal fun HistorySection(months: List<MonthHistory>) {
    if (months.isEmpty()) {
        Note(stringResource(Res.string.history_none))
        return
    }
    RowGroup {
        months.forEachIndexed { i, m ->
            if (i > 0) GroupDivider()
            MonthBlock(m)
        }
    }
}

@Composable
private fun MonthBlock(m: MonthHistory) {
    var open by remember(m.year, m.month) { mutableStateOf(false) }
    val f = m.figures
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${monthLong(m.month)} ${m.year}", style = MaterialTheme.typography.titleMedium)
                Text(
                    pluralStringResource(Res.plurals.history_outings, f.outings, f.outings) + " · " + distanceText(f.km),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Icon(
                AppIcons.Chevron, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).rotate(if (open) -90f else 90f),
            )
        }
        val bands = f.leanBands
        if (bands != null && bands.sum() > 0) StackedBands(bands)
        if (open) {
            Note(
                f.ridingS?.let { stringResource(Res.string.stats_time, durationText(it.toDouble())) + partial(f.timedOutings, f) }
                    ?: stringResource(Res.string.history_time_missing),
            )
            Note(
                f.curves?.let { pluralStringResource(Res.plurals.history_curves, it, it) + partial(f.leanOutings, f) }
                    ?: stringResource(Res.string.history_curves_missing),
            )
        }
    }
}

/** " (from 2 of 3 outings)" when a figure does not cover every outing of the month. */
@Composable
private fun partial(from: Int, f: HistoryFigures): String =
    if (from < f.outings) " (" + stringResource(Res.string.history_partial, from, f.outings) + ")" else ""

/**
 * The greatest lean of each curve in one stacked bar, with a legend of the bands that are in it
 * (the same labels and colours as the track): a band with no curve is not listed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StackedBands(bands: List<Int>) {
    val total = bands.sum().coerceAtLeast(1)
    val present = bands.indices.filter { bands[it] > 0 }
    val title = stringResource(Res.string.history_lean_title)
    val spoken = present.joinToString(", ") { "${LeanScale.label(it)} ${(bands[it] * 100f / total).roundToInt()}%" }
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "$title: $spoken" }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(4.dp))) {
            present.forEach { i -> Box(Modifier.weight(bands[i].toFloat()).fillMaxHeight().background(bandColor(i))) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            present.forEach { i ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(8.dp).background(bandColor(i), CircleShape))
                    Text(
                        "${LeanScale.label(i)} ${(bands[i] * 100f / total).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * The technique trend (#296, #593): per metric a sentence on what happened, the value of each
 * outing with the rider's usual range in grey, and the latest and worst outing in words. Only
 * from good recordings, like with like, and only once there are enough; until then a bar shows
 * how far it is. [openOuting] opens the outing of a tapped point.
 */
@Composable
internal fun TechniqueTrendSection(r: TechniqueTrendResult?, openOuting: (rideId: String, day: Long) -> Unit) {
    if (r == null) return
    var info by remember { mutableStateOf(false) }
    var excluded by remember { mutableStateOf(false) }
    val explanation = stringResource(Res.string.trend_intro) + "\n\n" + stringResource(Res.string.trend_scope) + "\n\n" + stringResource(Res.string.trend_rule)
    if (info) InfoDialog(stringResource(Res.string.how_info_title), explanation) { info = false }
    if (excluded) {
        InfoDialog(
            stringResource(Res.string.how_excluded_title),
            pluralStringResource(Res.plurals.trend_left_out, r.leftOut, r.leftOut),
        ) { excluded = false }
    }
    if (r.needed > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pluralStringResource(Res.plurals.how_more_outings, r.needed, r.needed),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            InfoButton(stringResource(Res.string.how_info_title)) { info = true }
        }
        TrendProgress(r.qualifying, TechniqueTrend.MIN_OUTINGS, "${r.qualifying} / ${TechniqueTrend.MIN_OUTINGS}")
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(pluralStringResource(Res.plurals.how_based_on, r.qualifying, r.qualifying), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        InfoButton(stringResource(Res.string.how_info_title)) { info = true }
    }
    if (r.leftOut > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Note(pluralStringResource(Res.plurals.how_excluded, r.leftOut, r.leftOut), Modifier.weight(1f))
            InfoButton(stringResource(Res.string.how_excluded_title)) { excluded = true }
        }
    }
    RowGroup {
        r.metrics.forEachIndexed { i, m ->
            if (i > 0) GroupDivider()
            MetricBlock(m, openOuting)
        }
    }
}

@Composable
private fun MetricBlock(m: MetricTrend, openOuting: (String, Long) -> Unit) {
    val title = stringResource(metricTitle(m.metric))
    TrendFrame(title, stringResource(metricText(m.metric))) {
        val fit = m.fit
        val verdict = m.verdict
        if (fit == null || verdict == null) {
            TrendProgress(
                m.points.size, TechniqueTrend.MIN_OUTINGS,
                pluralStringResource(Res.plurals.how_more_outings, m.missing, m.missing),
            )
            return@TrendFrame
        }
        val values = m.points.map { it.value }
        val k = minOf(3, values.size / 2)
        val sentence = when (verdict) {
            TrendVerdict.IMPROVING -> stringResource(Res.string.trend_sentence_improving, k)
            TrendVerdict.STABLE -> stringResource(Res.string.trend_sentence_steady, k)
            TrendVerdict.WORSENING -> stringResource(Res.string.trend_sentence_dropping, k)
            TrendVerdict.UNCLEAR -> stringResource(Res.string.trend_sentence_unclear)
        }
        val comma = decimalComma()
        val worst = if (m.metric.higherIsBetter) values.min() else values.max()
        val latestLine = stringResource(Res.string.trend_latest_words, metricWords(m.metric, values.last(), comma))
        val worstLine = stringResource(Res.string.trend_worst, metricWords(m.metric, worst, comma))
        val usual = TrendStats.median(values)!!
        val description = stringResource(
            Res.string.trend_chart_description, title,
            metricValue(m.metric, fit.at(0), comma), metricValue(m.metric, fit.at(m.points.size - 1), comma), sentence,
        )
        Text(sentence, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 12.dp))
        TrendChart(
            series = listOf(values),
            labels = m.points.map { dayLabel(it.day) },
            valueLabel = { metricValue(m.metric, it, comma) },
            first = MaterialTheme.colorScheme.primary,
            second = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.padding(end = 12.dp).semantics { contentDescription = description },
            flip = !m.metric.higherIsBetter,
            band = (usual - m.metric.tolerance)..(usual + m.metric.tolerance),
            axisTop = stringResource(axisGood(m.metric)),
            axisBottom = stringResource(axisBad(m.metric)),
            onOpen = { i -> m.points[i].rideId?.let { openOuting(it, m.points[i].day) } },
        )
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(latestLine, style = MaterialTheme.typography.bodyMedium)
            Note(worstLine)
            Note(stringResource(Res.string.trend_band_legend))
        }
    }
}

/** "9/11": the day of an outing, to put under its point. */
internal fun dayLabel(day: Long): String {
    val (d, m, _) = civilDate(day)
    return "$d/$m"
}

private fun metricTitle(m: TechniqueMetric): StringResource = when (m) {
    TechniqueMetric.SMOOTHNESS -> Res.string.trend_smooth_title
    TechniqueMetric.CONSISTENCY -> Res.string.trend_consistency_title
    TechniqueMetric.SPEED_SET_BEFORE -> Res.string.trend_speed_title
    TechniqueMetric.BRAKING_BEFORE_LEAN -> Res.string.trend_braking_title
}

private fun metricText(m: TechniqueMetric): StringResource = when (m) {
    TechniqueMetric.SMOOTHNESS -> Res.string.trend_smooth_text
    TechniqueMetric.CONSISTENCY -> Res.string.trend_consistency_text
    TechniqueMetric.SPEED_SET_BEFORE -> Res.string.trend_speed_text
    TechniqueMetric.BRAKING_BEFORE_LEAN -> Res.string.trend_braking_text
}

/** The top of the chart: what the better end of the figure looks like, in words. */
private fun axisGood(m: TechniqueMetric): StringResource = when (m) {
    TechniqueMetric.SMOOTHNESS -> Res.string.trend_axis_smooth_good
    TechniqueMetric.CONSISTENCY -> Res.string.trend_axis_consistency_good
    TechniqueMetric.SPEED_SET_BEFORE -> Res.string.trend_axis_speed_good
    TechniqueMetric.BRAKING_BEFORE_LEAN -> Res.string.trend_axis_braking_good
}

/** The bottom of the chart, in words. */
private fun axisBad(m: TechniqueMetric): StringResource = when (m) {
    TechniqueMetric.SMOOTHNESS -> Res.string.trend_axis_smooth_bad
    TechniqueMetric.CONSISTENCY -> Res.string.trend_axis_consistency_bad
    TechniqueMetric.SPEED_SET_BEFORE -> Res.string.trend_axis_speed_bad
    TechniqueMetric.BRAKING_BEFORE_LEAN -> Res.string.trend_axis_braking_bad
}

/** A value as a short sentence: shares as "9 out of 10", the others with their unit. */
@Composable
private fun metricWords(m: TechniqueMetric, v: Double, comma: Boolean): String = when (m) {
    TechniqueMetric.SMOOTHNESS -> stringResource(Res.string.trend_words_smooth, oneDecimal(v, comma))
    TechniqueMetric.CONSISTENCY -> stringResource(Res.string.trend_words_consistency, oneDecimal(v, comma))
    TechniqueMetric.SPEED_SET_BEFORE -> stringResource(Res.string.trend_words_speed, (v * 10).roundToInt())
    TechniqueMetric.BRAKING_BEFORE_LEAN -> stringResource(Res.string.trend_words_braking, (v * 10).roundToInt())
}

/** "1.5" corrections, "2.5°" from the usual lean, "92%" of the entry speed or of the curves. */
internal fun metricValue(m: TechniqueMetric, v: Double, comma: Boolean): String = when (m) {
    TechniqueMetric.SMOOTHNESS -> oneDecimal(v, comma)
    TechniqueMetric.CONSISTENCY -> oneDecimal(v, comma) + "°"
    TechniqueMetric.SPEED_SET_BEFORE, TechniqueMetric.BRAKING_BEFORE_LEAN -> "${(v * 100).roundToInt()}%"
}

internal fun oneDecimal(x: Double, comma: Boolean): String {
    val text = "${(x * 10).roundToInt() / 10.0}"
    return if (comma) text.replace('.', ',') else text
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
