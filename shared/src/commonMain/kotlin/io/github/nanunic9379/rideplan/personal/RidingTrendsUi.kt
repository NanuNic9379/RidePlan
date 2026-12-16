package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.RidingTrends
import io.github.nanunic9379.rideplan.profile.RidingTrendsResult
import io.github.nanunic9379.rideplan.profile.SideTrend
import io.github.nanunic9379.rideplan.profile.TrendBucket
import io.github.nanunic9379.rideplan.profile.TrendSpan
import io.github.nanunic9379.rideplan.profile.TrendStats
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.trends_left_out
import io.github.nanunic9379.rideplan.resources.trends_set_aside
import io.github.nanunic9379.rideplan.resources.how_based_on
import io.github.nanunic9379.rideplan.resources.how_excluded
import io.github.nanunic9379.rideplan.resources.how_excluded_title
import io.github.nanunic9379.rideplan.resources.how_more_months
import io.github.nanunic9379.rideplan.resources.how_more_weeks
import io.github.nanunic9379.rideplan.resources.trend_band_legend
import io.github.nanunic9379.rideplan.resources.trends_changes_text
import io.github.nanunic9379.rideplan.resources.trends_changes_title
import io.github.nanunic9379.rideplan.resources.trends_chart_description
import io.github.nanunic9379.rideplan.resources.trends_curves_text
import io.github.nanunic9379.rideplan.resources.trends_curves_title
import io.github.nanunic9379.rideplan.resources.trends_high_text
import io.github.nanunic9379.rideplan.resources.trends_high_title
import io.github.nanunic9379.rideplan.resources.trends_highest
import io.github.nanunic9379.rideplan.resources.trends_latest
import io.github.nanunic9379.rideplan.resources.trends_latest_sides
import io.github.nanunic9379.rideplan.resources.trends_missing
import io.github.nanunic9379.rideplan.resources.trends_none
import io.github.nanunic9379.rideplan.resources.trends_off
import io.github.nanunic9379.rideplan.resources.trends_sentence_falling
import io.github.nanunic9379.rideplan.resources.trends_sentence_rising
import io.github.nanunic9379.rideplan.resources.trends_sentence_steady
import io.github.nanunic9379.rideplan.resources.trends_slowing_text
import io.github.nanunic9379.rideplan.resources.trends_slowing_title
import io.github.nanunic9379.rideplan.resources.trends_typical_text
import io.github.nanunic9379.rideplan.resources.trends_typical_title
import io.github.nanunic9379.rideplan.resources.trends_words_slowing
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Riding trends over weeks or months (#296, #593): curves analysed, high and typical lean on each
 * side, slowing down while leaned and lean changes, each with a sentence on how it moved and a
 * small chart. To look back and learn: no score, nothing while riding. Worked out on the phone
 * from the outings' lean summaries and never shared. [result] is null while the trends are off.
 */
@Composable
internal fun LeanTrendsSection(result: RidingTrendsResult?, span: TrendSpan) {
    if (result == null) {
        Muted(stringResource(Res.string.trends_off))
        return
    }
    var excluded by remember { mutableStateOf(false) }
    val buckets = result.buckets
    // Why outings and curves were left out sits behind the (i), one line says how many.
    val reasons = buildList {
        if (result.leftOut > 0) add(pluralStringResource(Res.plurals.trends_left_out, result.leftOut, result.leftOut))
        if (result.setAside > 0) {
            add(pluralStringResource(Res.plurals.trends_set_aside, result.setAside, result.setAside, RidingTrends.MAX_PLAUSIBLE_LEAN))
        }
    }.joinToString("\n\n")
    if (excluded) InfoDialog(stringResource(Res.string.how_excluded_title), reasons) { excluded = false }
    if (buckets.isEmpty()) Muted(stringResource(Res.string.trends_none))
    if (!result.enough) {
        val need = RidingTrends.MIN_BUCKETS - buckets.size
        TrendProgress(
            buckets.size, RidingTrends.MIN_BUCKETS,
            pluralStringResource(if (span == TrendSpan.WEEK) Res.plurals.how_more_weeks else Res.plurals.how_more_months, need, need),
        )
    }
    if (buckets.isNotEmpty()) {
        Text(pluralStringResource(Res.plurals.how_based_on, result.outings, result.outings), style = MaterialTheme.typography.bodyMedium)
    }
    if (result.enough) {
        val labels = buckets.map { periodLabel(it.start, span) }
        val comma = decimalComma()
        RowGroup {
            val curves = listOf(buckets.map { it.curves.toDouble() })
            val curvesLabel = { v: Double -> "${v.roundToInt()}" }
            LeanMetric(
                stringResource(Res.string.trends_curves_title), stringResource(Res.string.trends_curves_text),
                labels, curves, curvesLabel, tolerance = 5.0, latest = latestOf(curves, curvesLabel), bars = true,
            )
            GroupDivider()
            SidesBlock(
                stringResource(Res.string.trends_high_title),
                stringResource(Res.string.trends_high_text, RidingTrends.MIN_SIDE_CURVES),
                labels, buckets, SideTrend::high,
            )
            GroupDivider()
            SidesBlock(
                stringResource(Res.string.trends_typical_title), stringResource(Res.string.trends_typical_text),
                labels, buckets, SideTrend::typical,
            )
            GroupDivider()
            val slowing = listOf(buckets.map { it.leanedSlowing })
            val slowingLabel = { v: Double -> "${(v * 100).roundToInt()}%" }
            // Shares as words ("9 curves out of 10"), the highest period below.
            val lastSlowing = slowing[0].lastOrNull { it != null }
                ?.let { stringResource(Res.string.trends_words_slowing, (it * 10).roundToInt()) }
            val highest = slowing[0].filterNotNull().maxOrNull()
                ?.let { stringResource(Res.string.trends_highest, stringResource(Res.string.trends_words_slowing, (it * 10).roundToInt())) }
            LeanMetric(
                stringResource(Res.string.trends_slowing_title), stringResource(Res.string.trends_slowing_text),
                labels, slowing, slowingLabel, tolerance = 0.05,
                latest = stringResource(Res.string.trends_latest, lastSlowing ?: "–"),
                extra = highest,
            )
            GroupDivider()
            val changes = listOf(buckets.map { it.corrections })
            val changesLabel = { v: Double -> oneDecimal(v, comma) }
            LeanMetric(
                stringResource(Res.string.trends_changes_title), stringResource(Res.string.trends_changes_text),
                labels, changes, changesLabel, tolerance = 0.3, latest = latestOf(changes, changesLabel),
            )
        }
    }
    if (reasons.isNotEmpty()) {
        if (result.leftOut > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Note(pluralStringResource(Res.plurals.how_excluded, result.leftOut, result.leftOut), Modifier.weight(1f))
                InfoButton(stringResource(Res.string.how_excluded_title)) { excluded = true }
            }
        } else {
            Muted(reasons)
        }
    }
}

/** "Latest: 12" or "Latest: left 12°, right 14°". */
@Composable
private fun latestOf(series: List<List<Double?>>, label: (Double) -> String): String {
    val latest = series.map { s -> s.lastOrNull { it != null }?.let(label) ?: "–" }
    return if (series.size == 2) stringResource(Res.string.trends_latest_sides, latest[0], latest[1])
    else stringResource(Res.string.trends_latest, latest[0])
}

/** Left and right of one lean figure: two series, told apart by shape as well as colour. */
@Composable
private fun SidesBlock(title: String, text: String, labels: List<String>, buckets: List<TrendBucket>, value: (SideTrend) -> Int?) {
    val series = listOf(buckets.map { b -> value(b.left)?.toDouble() }, buckets.map { b -> value(b.right)?.toDouble() })
    val label = { v: Double -> "${v.roundToInt()}°" }
    LeanMetric(title, text, labels, series, label, tolerance = 2.0, latest = latestOf(series, label))
}

/**
 * One figure: its title with what it means behind the (i), a sentence on how it moved, the chart
 * and the latest value. [series] holds one list (or two: left and right) with a value per period,
 * null where the period cannot tell. [tolerance] is the change that still counts as steady.
 */
@Composable
private fun LeanMetric(
    title: String,
    text: String,
    labels: List<String>,
    series: List<List<Double?>>,
    label: (Double) -> String,
    tolerance: Double,
    latest: String,
    bars: Boolean = false,
    extra: String? = null,
) {
    TrendFrame(title, text) {
        val values = series.flatten().filterNotNull()
        if (values.isEmpty()) {
            Muted(stringResource(Res.string.trends_missing))
            return@TrendFrame
        }
        val sentence = when (direction(series, tolerance)) {
            1 -> stringResource(Res.string.trends_sentence_rising)
            -1 -> stringResource(Res.string.trends_sentence_falling)
            0 -> stringResource(Res.string.trends_sentence_steady)
            else -> null
        }
        val first = MaterialTheme.colorScheme.primary
        val second = MaterialTheme.colorScheme.tertiary
        val usual = TrendStats.median(values)!!
        val description = stringResource(Res.string.trends_chart_description, title, labels.first(), labels.last()) + ". " + latest
        sentence?.let { Text(it, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 12.dp)) }
        TrendChart(
            series, labels, label, first, second,
            modifier = Modifier.padding(end = 12.dp).semantics { contentDescription = description },
            bars = bars,
            band = (usual - tolerance)..(usual + tolerance),
        )
        if (series.size == 2) TrendLegend(first, second)
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(latest, style = MaterialTheme.typography.bodyMedium)
            extra?.let { Note(it) }
            Note(stringResource(Res.string.trend_band_legend))
        }
    }
}

/**
 * How the figure moved: 1 up, -1 down, 0 steady, null when no series has two periods. The last
 * few periods are compared with the first few; a change within [tolerance] is steady.
 */
private fun direction(series: List<List<Double?>>, tolerance: Double): Int? {
    var biggest = 0.0
    var any = false
    for (s in series) {
        val v = s.filterNotNull()
        if (v.size < 2) continue
        any = true
        val k = max(1, min(3, v.size / 2))
        val diff = v.takeLast(k).average() - v.take(k).average()
        if (abs(diff) > abs(biggest)) biggest = diff
    }
    return when {
        !any -> null
        abs(biggest) <= tolerance -> 0
        biggest > 0 -> 1
        else -> -1
    }
}

/** "2/11" for a week (its Monday), "Nov 26" for a month. */
@Composable
private fun periodLabel(start: Long, span: TrendSpan): String {
    val (d, m, y) = civilDate(start)
    return when (span) {
        TrendSpan.WEEK -> "$d/$m"
        TrendSpan.MONTH -> "${monthShort(m)} ${y % 100}"
    }
}

@Composable
private fun Muted(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
