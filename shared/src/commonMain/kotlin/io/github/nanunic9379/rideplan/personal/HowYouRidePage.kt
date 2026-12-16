package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RideFilter
import io.github.nanunic9379.rideplan.profile.RideStats
import io.github.nanunic9379.rideplan.profile.RidingTrends
import io.github.nanunic9379.rideplan.profile.TechniqueTrend
import io.github.nanunic9379.rideplan.profile.TechniqueTrendResult
import io.github.nanunic9379.rideplan.profile.TrendSpan
import io.github.nanunic9379.rideplan.profile.showRidingTrends
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.how_all_bikes
import io.github.nanunic9379.rideplan.resources.how_info_title
import io.github.nanunic9379.rideplan.resources.how_tab_lean
import io.github.nanunic9379.rideplan.resources.how_tab_technique
import io.github.nanunic9379.rideplan.resources.how_title
import io.github.nanunic9379.rideplan.resources.trend_bike_unknown
import io.github.nanunic9379.rideplan.resources.trends_months
import io.github.nanunic9379.rideplan.resources.trends_switch
import io.github.nanunic9379.rideplan.resources.trends_weeks
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * How you ride (#593): the technique trend and the lean trends on one page, as two tabs under the
 * same Bike and Surface filter as Month by month. The explanations are behind the (i); the switch
 * of the trends sits at the bottom, on one line. To look back and learn, never a score.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HowYouRidePage(store: ProfileStore, rides: RideScreenState, startOnLean: Boolean) {
    val on = store.data.settings.showRidingTrends
    var lean by remember { mutableStateOf(startOnLean) }
    var span by remember { mutableStateOf(TrendSpan.WEEK) }
    var estimate by remember { mutableStateOf(false) }
    val filter = rides.statsFilter
    val all = remember(store.data) { RideStats.outings(store.data) }
    val bikes = remember(store.data) { RideFilter.bikes(store.data) }
    // Matching curves across outings takes a moment: off the main thread.
    val technique by produceState<TechniqueTrendResult?>(null, all, filter) {
        value = withContext(Dispatchers.Default) { TechniqueTrend.of(all, filter) }
    }
    val leanResult = remember(all, filter, span, on) { if (on) RidingTrends.of(all, filter, span) else null }

    // The chips say what is really applied: the technique trend picks the group of outings with the
    // most good recordings when the filter is open, the lean trends use the filter as it is.
    val t = technique
    val applied = !lean && t != null && t.qualifying > 0
    val bikeLabel = if (applied) t?.bike ?: stringResource(Res.string.trend_bike_unknown) else filter.bike ?: stringResource(Res.string.how_all_bikes)
    val surfaceLabel = if (applied) stringResource(surfaceText(t?.surface)) else surfaceFilterText(filter.surface)

    // One muted line under the chips, one (i) for everything it mentions.
    val summary = if (lean) leanSummary(leanResult) else techniqueSummary(t)
    if (estimate) InfoDialog(stringResource(Res.string.how_info_title), summary.details) { estimate = false }
    SubPage(stringResource(Res.string.how_title), onBack = { rides.back() }) {
        PrimaryTabRow(selectedTabIndex = if (lean) 1 else 0) {
            Tab(selected = !lean, onClick = { lean = false }, text = { Text(stringResource(Res.string.how_tab_technique)) })
            Tab(selected = lean, onClick = { lean = true }, text = { Text(stringResource(Res.string.how_tab_lean)) })
        }
        StatsFilterBar(
            bikes, filter, bikeLabel, surfaceLabel,
            count = { f -> all.count { f.matches(it) } },
            onChange = { rides.statsFilter = it },
        ) {
            if (lean) SpanChip(span) { span = it }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(
                summary.line,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            InfoButton(stringResource(Res.string.how_info_title)) { estimate = true }
        }
        if (lean) LeanTrendsSection(leanResult, span)
        else TechniqueTrendSection(technique) { id, day -> rides.open(Dest.Outing(id, day)) }
        RowGroup {
            SwitchRow(AppIcons.Chart, stringResource(Res.string.trends_switch), null, on) { v ->
                store.update { it.copy(settings = it.settings.copy(ridingTrends = v)) }
            }
        }
        // Room under the last chart for the now-playing bubble.
        Spacer(Modifier.height(96.dp))
    }
}

/** Weeks or Months as a chip that opens a small menu. */
@Composable
private fun SpanChip(span: TrendSpan, onChange: (TrendSpan) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChipWithArrow(stringResource(if (span == TrendSpan.WEEK) Res.string.trends_weeks else Res.string.trends_months), false) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(Res.string.trends_weeks)) }, onClick = { onChange(TrendSpan.WEEK); open = false })
            DropdownMenuItem(text = { Text(stringResource(Res.string.trends_months)) }, onClick = { onChange(TrendSpan.MONTH); open = false })
        }
    }
}
