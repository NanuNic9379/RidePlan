package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.profile.HistoryFilter
import io.github.nanunic9379.rideplan.profile.Period
import io.github.nanunic9379.rideplan.profile.PeriodStats
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RideFilter
import io.github.nanunic9379.rideplan.profile.RideHistory
import io.github.nanunic9379.rideplan.profile.RideStats
import io.github.nanunic9379.rideplan.profile.showRidingTrends
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.history_title
import io.github.nanunic9379.rideplan.resources.stats_always
import io.github.nanunic9379.rideplan.resources.stats_best_month
import io.github.nanunic9379.rideplan.resources.stats_best_year
import io.github.nanunic9379.rideplan.resources.stats_bike
import io.github.nanunic9379.rideplan.resources.stats_bike_sub
import io.github.nanunic9379.rideplan.resources.stats_compare_less_to_date
import io.github.nanunic9379.rideplan.resources.stats_compare_less_year
import io.github.nanunic9379.rideplan.resources.stats_compare_more_to_date
import io.github.nanunic9379.rideplan.resources.stats_compare_more_year
import io.github.nanunic9379.rideplan.resources.stats_compare_same_to_date
import io.github.nanunic9379.rideplan.resources.stats_compare_same_year
import io.github.nanunic9379.rideplan.resources.stats_empty
import io.github.nanunic9379.rideplan.resources.stats_favourite_times
import io.github.nanunic9379.rideplan.resources.stats_favourites
import io.github.nanunic9379.rideplan.resources.stats_in_outings
import io.github.nanunic9379.rideplan.resources.stats_none_title
import io.github.nanunic9379.rideplan.resources.stats_per_month
import io.github.nanunic9379.rideplan.resources.stats_per_year
import io.github.nanunic9379.rideplan.resources.stats_tile_longest
import io.github.nanunic9379.rideplan.resources.stats_tile_time
import io.github.nanunic9379.rideplan.resources.stats_tile_typical
import io.github.nanunic9379.rideplan.resources.stats_time
import io.github.nanunic9379.rideplan.resources.stats_time_sub_all
import io.github.nanunic9379.rideplan.resources.stats_time_sub_some
import io.github.nanunic9379.rideplan.resources.stats_title
import io.github.nanunic9379.rideplan.resources.stats_typical
import io.github.nanunic9379.rideplan.resources.stats_typical_sub
import io.github.nanunic9379.rideplan.resources.trend_title
import io.github.nanunic9379.rideplan.resources.trends_open
import io.github.nanunic9379.rideplan.resources.trends_open_text
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.StatsSection
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.TabularFigures
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import kotlin.math.abs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Statistics (#21), calm at a glance (#519): one big number, the km of the period, with how it
 * compares to last year; three tiles; the months (or years) as bars; and rows that open the rest
 * one tap below: favourite rides, month by month, the technique trend and the riding trends.
 * No scores: only what you rode. Computed on the phone.
 */
@Composable
fun StatsPage(store: ProfileStore, rides: RideScreenState) {
    var period by remember { mutableStateOf(Period.THIS_YEAR) }
    val now = store.time()
    val year = RideStats.yearOf(now)
    val s = remember(store.data, period) { RideStats.of(store.data, period, now) }
    val all = remember(store.data) { RideStats.outings(store.data) }
    SubPage(stringResource(Res.string.stats_title), onBack = { rides.back() }, scroll = false) {
        // The period stays in view while the page scrolls under it.
        ChoiceGrid(
            listOf("$year", "${year - 1}", stringResource(Res.string.stats_always)),
            Period.entries.indexOf(period),
        ) { period = Period.entries[it] }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (s.outings == 0) {
                EmptyState(stringResource(Res.string.stats_none_title), stringResource(Res.string.stats_empty))
                // The trends span every outing, not the chosen year: keep them when other years have rides.
                if (all.isNotEmpty()) StatsLinks(store, rides, s, period)
                return@Column
            }
            StatsHeadline(s)
            StatsTiles(s, rides)
            if (s.showChart) StatsChart(s)
            StatsLinks(store, rides, s, period)
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** "3,240 km", "in 42 outings", how it compares with last year and the bike used most. */
@Composable
private fun StatsHeadline(s: PeriodStats) {
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            distanceText(s.km),
            style = MaterialTheme.typography.displaySmall.merge(TabularFigures),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = MaterialTheme.typography.displaySmall.fontSize),
        )
        Text(pluralStringResource(Res.plurals.stats_in_outings, s.outings, s.outings), style = MaterialTheme.typography.titleMedium)
        s.comparison?.let { c ->
            val delta = c.deltaKm(s.km)
            val diff = distanceText(abs(delta))
            val line = when {
                // Under a kilometre either way is "about the same": no decimals to chase.
                abs(delta) < 1.0 -> if (c.toDate) stringResource(Res.string.stats_compare_same_to_date)
                else stringResource(Res.string.stats_compare_same_year, "${c.year}")
                delta > 0 -> if (c.toDate) stringResource(Res.string.stats_compare_more_to_date, diff)
                else stringResource(Res.string.stats_compare_more_year, diff, "${c.year}")
                else -> if (c.toDate) stringResource(Res.string.stats_compare_less_to_date, diff)
                else stringResource(Res.string.stats_compare_less_year, diff, "${c.year}")
            }
            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
        s.topBike?.let { b ->
            Text(
                stringResource(Res.string.stats_bike, b.name) + " · " + pluralStringResource(Res.plurals.stats_bike_sub, s.outings, b.outings, s.outings),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Time on the bike, the longest ride (it opens) and the usual length. Time and usual length open
 * a line on what they mean.
 */
@Composable
private fun StatsTiles(s: PeriodStats, rides: RideScreenState) {
    var explain by remember { mutableStateOf<Pair<String, String>?>(null) }
    explain?.let { (title, text) ->
        AlertDialog(
            onDismissRequest = { explain = null },
            title = { Text(title) },
            text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { explain = null }) { Text(stringResource(Res.string.close)) } },
        )
    }
    val seconds = s.ridingSeconds?.takeIf { it > 0 }
    // With a single outing the usual length is the same ride again.
    val typical = s.typicalKm?.takeIf { s.outings >= 2 }
    if (seconds == null && s.longest == null && typical == null) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        seconds?.let {
            val time = durationText(it.toDouble())
            val title = stringResource(Res.string.stats_time, time)
            val text = if (s.recordedOutings == s.outings) stringResource(Res.string.stats_time_sub_all)
            else pluralStringResource(Res.plurals.stats_time_sub_some, s.recordedOutings, s.recordedOutings)
            StatTile(time, stringResource(Res.string.stats_tile_time), Modifier.weight(1f)) { explain = title to text }
        }
        s.longest?.let { o ->
            StatTile(distanceNumber(o.km), stringResource(Res.string.stats_tile_longest), Modifier.weight(1f), unit = distanceUnit()) {
                rides.open(Dest.Outing(o.ride.id, o.day))
            }
        }
        typical?.let { km ->
            val title = stringResource(Res.string.stats_typical, distanceText(km))
            val text = stringResource(Res.string.stats_typical_sub)
            StatTile(distanceNumber(km), stringResource(Res.string.stats_tile_typical), Modifier.weight(1f), unit = distanceUnit()) {
                explain = title to text
            }
        }
    }
}

/** The months (or years) as bars, on a card, with the busiest one in words. */
@Composable
private fun StatsChart(s: PeriodStats) {
    RowGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (s.barsAreYears) Res.string.stats_per_year else Res.string.stats_per_month),
                style = MaterialTheme.typography.titleSmall,
            )
            Bars(s.bars.map { (if (s.barsAreYears) "${it.label}".takeLast(2) else monthShort(it.label).take(1)) to it.km })
            s.best?.let { b ->
                Text(
                    if (s.barsAreYears) stringResource(Res.string.stats_best_year, "${b.label}", distanceText(b.km))
                    else stringResource(Res.string.stats_best_month, monthLong(b.label), distanceText(b.km)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The details, one tap below: favourite rides, month by month, technique trend, riding trends. */
@Composable
private fun StatsLinks(store: ProfileStore, rides: RideScreenState, s: PeriodStats, period: Period) {
    RowGroup {
        if (s.repeated.isNotEmpty()) {
            NavRow(AppIcons.Loop, stringResource(Res.string.stats_favourites), trailing = "${s.repeated.size}", onClick = {
                rides.open(Dest.StatsDetail(StatsSection.FAVOURITES, period))
            })
            GroupDivider()
        }
        if (s.outings > 0) {
            NavRow(AppIcons.Calendar, stringResource(Res.string.history_title), onClick = { rides.open(Dest.StatsDetail(StatsSection.MONTHS, period)) })
            GroupDivider()
        }
        NavRow(AppIcons.Chart, stringResource(Res.string.trend_title), onClick = { rides.open(Dest.StatsDetail(StatsSection.TECHNIQUE, period)) })
        // Lean left and right and the other curve figures week by week (#296), unless turned off.
        if (store.data.settings.showRidingTrends) {
            GroupDivider()
            NavRow(AppIcons.Chart, stringResource(Res.string.trends_open), stringResource(Res.string.trends_open_text), onClick = { rides.open(Dest.Trends) })
        }
    }
}

/**
 * The pages one tap below the statistics (#519): the rides done again, month by month (#296 E5)
 * and the technique trend, each with the filters it uses.
 */
@Composable
fun StatsDetailPage(store: ProfileStore, rides: RideScreenState, section: StatsSection, period: Period) {
    val now = store.time()
    val all = remember(store.data) { RideStats.outings(store.data) }
    val bikes = remember(store.data) { RideFilter.bikes(store.data) }
    var filter by remember { mutableStateOf(HistoryFilter()) }
    when (section) {
        StatsSection.FAVOURITES -> SubPage(stringResource(Res.string.stats_favourites), onBack = { rides.back() }) {
            val s = remember(store.data, period) { RideStats.of(store.data, period, now) }
            RowGroup {
                s.repeated.forEachIndexed { i, r ->
                    if (i > 0) GroupDivider()
                    NavRow(
                        AppIcons.Loop,
                        title(r.ride),
                        pluralStringResource(Res.plurals.stats_favourite_times, r.times, r.times, distanceText(r.ride.km)),
                        onClick = { rides.open(Dest.RideDetail(r.ride.id)) },
                    )
                }
            }
        }
        StatsSection.MONTHS -> SubPage(stringResource(Res.string.history_title), onBack = { rides.back() }) {
            val months = remember(all, period, filter) { RideHistory.months(RideStats.inPeriod(all, period, now), filter) }
            HistoryFilters(bikes, filter) { filter = it }
            HistorySection(months)
        }
        StatsSection.TECHNIQUE -> SubPage(stringResource(Res.string.trend_title), onBack = { rides.back() }) {
            HistoryFilters(bikes, filter) { filter = it }
            TechniqueTrendSection(all, filter)
        }
    }
}

/** A bar per month (or year): the riding season at a glance. */
@Composable
private fun Bars(bars: List<Pair<String, Double>>) {
    val max = bars.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    val color = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        bars.forEach { (label, km) ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                val f = (km / max).toFloat().coerceIn(0.02f, 1f)
                val spoken = distanceText(km)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(f)
                            .background(if (km > 0) color else empty, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .semantics { contentDescription = "$label $spoken" },
                    )
                }
                // A month under a narrow bar: with large text (#118) it shrinks to fit rather than being cut.
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize),
                )
            }
        }
    }
}
