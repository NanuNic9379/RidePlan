package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.BikeType
import io.github.nanunic9379.rideplan.profile.Cooling
import io.github.nanunic9379.rideplan.profile.CylinderChoices
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.EngineLayout
import io.github.nanunic9379.rideplan.profile.FinalDrive
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.HistoryFilter
import io.github.nanunic9379.rideplan.profile.Period
import io.github.nanunic9379.rideplan.profile.PeriodStats
import io.github.nanunic9379.rideplan.profile.PrivateZonesSection
import io.github.nanunic9379.rideplan.profile.SavedPlacesSection
import io.github.nanunic9379.rideplan.resources.places_title
import io.github.nanunic9379.rideplan.ride.currentPosition
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.TYRES_MAX_LENGTH
import io.github.nanunic9379.rideplan.profile.TyreFitting
import io.github.nanunic9379.rideplan.profile.RideFilter
import io.github.nanunic9379.rideplan.profile.RideHistory
import io.github.nanunic9379.rideplan.profile.RideStats
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.appliesTo
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.profile.defaultMaintenanceRules
import io.github.nanunic9379.rideplan.profile.intervalShown
import io.github.nanunic9379.rideplan.profile.isDue
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.profile.parseDecimal
import io.github.nanunic9379.rideplan.profile.symbol
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.profile.toKm
import io.github.nanunic9379.rideplan.profile.tyreFitting
import io.github.nanunic9379.rideplan.profile.tyresValidOn
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.bike_adventure
import io.github.nanunic9379.rideplan.resources.bike_boxer_short
import io.github.nanunic9379.rideplan.resources.bike_custom
import io.github.nanunic9379.rideplan.resources.bike_cylinders
import io.github.nanunic9379.rideplan.resources.bike_cylinders_short
import io.github.nanunic9379.rideplan.resources.bike_default
import io.github.nanunic9379.rideplan.resources.bike_default_tag
import io.github.nanunic9379.rideplan.resources.bike_default_text
import io.github.nanunic9379.rideplan.resources.bike_delete
import io.github.nanunic9379.rideplan.resources.bike_delete_text
import io.github.nanunic9379.rideplan.resources.bike_delete_title
import io.github.nanunic9379.rideplan.resources.bike_electric_range
import io.github.nanunic9379.rideplan.resources.bike_engine
import io.github.nanunic9379.rideplan.resources.bike_inline_short
import io.github.nanunic9379.rideplan.resources.bike_layout
import io.github.nanunic9379.rideplan.resources.bike_layout_boxer
import io.github.nanunic9379.rideplan.resources.bike_layout_inline
import io.github.nanunic9379.rideplan.resources.bike_layout_v
import io.github.nanunic9379.rideplan.resources.bike_naked
import io.github.nanunic9379.rideplan.resources.bike_name
import io.github.nanunic9379.rideplan.resources.bike_new
import io.github.nanunic9379.rideplan.resources.bike_no_limits
import io.github.nanunic9379.rideplan.resources.bike_no_motorways
import io.github.nanunic9379.rideplan.resources.bike_range
import io.github.nanunic9379.rideplan.resources.bike_range_short
import io.github.nanunic9379.rideplan.resources.bike_range_text
import io.github.nanunic9379.rideplan.resources.bike_scooter
import io.github.nanunic9379.rideplan.resources.bike_small_rule
import io.github.nanunic9379.rideplan.resources.bike_sport
import io.github.nanunic9379.rideplan.resources.bike_tyres
import io.github.nanunic9379.rideplan.resources.bike_tyres_fitted
import io.github.nanunic9379.rideplan.resources.bike_tyres_fitted_km
import io.github.nanunic9379.rideplan.resources.bike_tyres_hint
import io.github.nanunic9379.rideplan.resources.bike_tyres_source
import io.github.nanunic9379.rideplan.resources.bike_tank
import io.github.nanunic9379.rideplan.resources.bike_touring
import io.github.nanunic9379.rideplan.resources.bike_type
import io.github.nanunic9379.rideplan.resources.bike_unknown
import io.github.nanunic9379.rideplan.resources.bike_use
import io.github.nanunic9379.rideplan.resources.bike_v_short
import io.github.nanunic9379.rideplan.resources.engine_big
import io.github.nanunic9379.rideplan.resources.engine_electric
import io.github.nanunic9379.rideplan.resources.engine_small
import io.github.nanunic9379.rideplan.resources.garage_add
import io.github.nanunic9379.rideplan.resources.garage_empty
import io.github.nanunic9379.rideplan.resources.garage_empty_title
import io.github.nanunic9379.rideplan.resources.garage_note
import io.github.nanunic9379.rideplan.resources.garage_title
import io.github.nanunic9379.rideplan.resources.log_empty
import io.github.nanunic9379.rideplan.resources.log_empty_title
import io.github.nanunic9379.rideplan.resources.log_recorded
import io.github.nanunic9379.rideplan.resources.log_title
import io.github.nanunic9379.rideplan.resources.log_total
import io.github.nanunic9379.rideplan.resources.maintenance_air
import io.github.nanunic9379.rideplan.resources.maintenance_belt
import io.github.nanunic9379.rideplan.resources.maintenance_belt_check
import io.github.nanunic9379.rideplan.resources.maintenance_brake_fluid
import io.github.nanunic9379.rideplan.resources.maintenance_brake_pads
import io.github.nanunic9379.rideplan.resources.maintenance_chain
import io.github.nanunic9379.rideplan.resources.maintenance_chain_lube
import io.github.nanunic9379.rideplan.resources.maintenance_chain_tension
import io.github.nanunic9379.rideplan.resources.maintenance_coolant
import io.github.nanunic9379.rideplan.resources.maintenance_cooling
import io.github.nanunic9379.rideplan.resources.maintenance_done
import io.github.nanunic9379.rideplan.resources.snack_undo
import io.github.nanunic9379.rideplan.resources.maintenance_done_needs_bike
import io.github.nanunic9379.rideplan.resources.maintenance_done_needs_odometer
import io.github.nanunic9379.rideplan.resources.maintenance_drive
import io.github.nanunic9379.rideplan.resources.maintenance_due
import io.github.nanunic9379.rideplan.resources.maintenance_due_count
import io.github.nanunic9379.rideplan.resources.maintenance_engine_oil
import io.github.nanunic9379.rideplan.resources.maintenance_general
import io.github.nanunic9379.rideplan.resources.maintenance_hint
import io.github.nanunic9379.rideplan.resources.maintenance_km_interval
import io.github.nanunic9379.rideplan.resources.maintenance_last
import io.github.nanunic9379.rideplan.resources.maintenance_liquid
import io.github.nanunic9379.rideplan.resources.maintenance_log
import io.github.nanunic9379.rideplan.resources.maintenance_month_interval
import io.github.nanunic9379.rideplan.resources.maintenance_odometer
import io.github.nanunic9379.rideplan.resources.maintenance_shaft
import io.github.nanunic9379.rideplan.resources.maintenance_shaft_oil
import io.github.nanunic9379.rideplan.resources.maintenance_tires
import io.github.nanunic9379.rideplan.resources.maintenance_title
import io.github.nanunic9379.rideplan.resources.maintenance_unknown
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.resources.save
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
import io.github.nanunic9379.rideplan.resources.stats_headline_always
import io.github.nanunic9379.rideplan.resources.stats_headline_this_year
import io.github.nanunic9379.rideplan.resources.stats_headline_year
import io.github.nanunic9379.rideplan.resources.stats_longest_sub
import io.github.nanunic9379.rideplan.resources.stats_none_title
import io.github.nanunic9379.rideplan.resources.stats_per_month
import io.github.nanunic9379.rideplan.resources.stats_per_year
import io.github.nanunic9379.rideplan.resources.stats_time
import io.github.nanunic9379.rideplan.resources.stats_time_sub_all
import io.github.nanunic9379.rideplan.resources.stats_time_sub_some
import io.github.nanunic9379.rideplan.resources.stats_title
import io.github.nanunic9379.rideplan.resources.stats_typical
import io.github.nanunic9379.rideplan.resources.stats_typical_sub
import io.github.nanunic9379.rideplan.resources.zones_delete
import io.github.nanunic9379.rideplan.resources.zones_title
import io.github.nanunic9379.rideplan.resources.trends_open
import io.github.nanunic9379.rideplan.resources.trends_open_text
import io.github.nanunic9379.rideplan.profile.showRidingTrends
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.scaledByText
import io.github.nanunic9379.rideplan.ui.ChoiceBar
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Statistics (#21), in plain words for any rider: a sentence with the period's outings and km,
 * a few facts that say what they mean, the months (or years) when there is more than one, and the
 * rides done again. No scores: only what you rode. Computed on the phone.
 */
@Composable
fun StatsPage(store: ProfileStore, rides: RideScreenState) {
    var period by remember { mutableStateOf(Period.THIS_YEAR) }
    val now = store.time()
    val year = RideStats.yearOf(now)
    val s = remember(store.data, period) { RideStats.of(store.data, period, now) }
    var filter by remember { mutableStateOf(HistoryFilter()) }
    val all = remember(store.data) { RideStats.outings(store.data) }
    val bikes = remember(store.data) { RideFilter.bikes(store.data) }
    val months = remember(all, period, filter) { RideHistory.months(RideStats.inPeriod(all, period, now), filter) }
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
                // The trend spans every outing, not the chosen year: keep it when other years have rides.
                if (all.isNotEmpty()) {
                    HistoryFilters(bikes, filter) { filter = it }
                    TechniqueTrendSection(all, filter)
                }
                return@Column
            }
            StatsHeadline(s, period, year)
            StatsFacts(s, rides)
            if (s.showChart) {
                SectionLabel(stringResource(if (s.barsAreYears) Res.string.stats_per_year else Res.string.stats_per_month))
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
            if (s.repeated.isNotEmpty()) {
                SectionLabel(stringResource(Res.string.stats_favourites))
                RowGroup {
                    s.repeated.take(5).forEachIndexed { i, r ->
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
            // Month by month and the technique trend (#296 E5), with their own filters.
            HistoryFilters(bikes, filter) { filter = it }
            HistorySection(months)
            TechniqueTrendSection(all, filter)
            // Lean left and right and the other curve figures week by week (#296), unless turned off.
            if (store.data.settings.showRidingTrends) {
                RowGroup {
                    NavRow(
                        AppIcons.Chart, stringResource(Res.string.trends_open), stringResource(Res.string.trends_open_text),
                        onClick = { rides.open(Dest.Trends) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** "This year you went out 5 times and rode 320 km." and, when last year had outings, how it compares. */
@Composable
private fun StatsHeadline(s: PeriodStats, period: Period, year: Int) {
    val km = distanceText(s.km)
    val headline = when (period) {
        Period.THIS_YEAR -> pluralStringResource(Res.plurals.stats_headline_this_year, s.outings, s.outings, km)
        Period.LAST_YEAR -> pluralStringResource(Res.plurals.stats_headline_year, s.outings, s.outings, km, "${year - 1}")
        Period.ALL -> pluralStringResource(Res.plurals.stats_headline_always, s.outings, s.outings, km)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(headline, style = MaterialTheme.typography.titleLarge)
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
            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A few facts, each with a line that says what it means. */
@Composable
private fun StatsFacts(s: PeriodStats, rides: RideScreenState) {
    RowGroup {
        s.longest?.let { o ->
            NavRow(
                AppIcons.Route,
                title(o.ride),
                stringResource(Res.string.stats_longest_sub, distanceText(o.km), dateText(o.day)),
                onClick = { rides.open(Dest.Outing(o.ride.id, o.day)) },
            )
        }
        // With a single outing the usual length is the same ride again.
        if (s.outings >= 2) {
            s.typicalKm?.let { km ->
                GroupDivider()
                NavRow(AppIcons.Chart, stringResource(Res.string.stats_typical, distanceText(km)), stringResource(Res.string.stats_typical_sub), onClick = null)
            }
        }
        s.ridingSeconds?.takeIf { it > 0 }?.let { seconds ->
            GroupDivider()
            NavRow(
                AppIcons.History,
                stringResource(Res.string.stats_time, durationText(seconds.toDouble())),
                if (s.recordedOutings == s.outings) stringResource(Res.string.stats_time_sub_all)
                else pluralStringResource(Res.plurals.stats_time_sub_some, s.recordedOutings, s.recordedOutings),
                onClick = null,
            )
        }
        s.topBike?.let { b ->
            GroupDivider()
            NavRow(
                AppIcons.Moto,
                stringResource(Res.string.stats_bike, b.name),
                pluralStringResource(Res.plurals.stats_bike_sub, s.outings, b.outings, s.outings),
                onClick = null,
            )
        }
    }
}

/** A bar per month (or year): the riding season at a glance. */
@Composable
private fun Bars(bars: List<Pair<String, Double>>) {
    val max = bars.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    val color = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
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

/** The ride log (#21): every "I rode it", newest first, grouped by month. */
@Composable
fun LogPage(store: ProfileStore, rides: RideScreenState) {
    val groups = remember(store.data) { RideStats.log(store.data) }
    val all = remember(store.data) { RideStats.outings(store.data) }
    SubPage(stringResource(Res.string.log_title), onBack = { rides.back() }) {
        if (all.isEmpty()) {
            EmptyState(stringResource(Res.string.log_empty_title), stringResource(Res.string.log_empty))
            return@SubPage
        }
        Text(
            pluralStringResource(Res.plurals.log_total, all.size, all.size, distanceText(all.sumOf { it.km })),
            style = MaterialTheme.typography.titleMedium,
        )
        groups.forEach { (key, outings) ->
            SectionLabel("${monthLong(key % 100).replaceFirstChar { it.uppercase() }} ${key / 100}")
            RowGroup {
                outings.forEachIndexed { i, o ->
                    if (i > 0) GroupDivider()
                    val (d, m, _) = civilDate(o.day)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable { rides.open(Dest.Outing(o.ride.id, o.day)) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(Modifier.width(40.dp.scaledByText()), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$d", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                            Text(monthShort(m), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(title(o.ride), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(distanceText(o.km), o.bike, o.note).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (o.track != null) {
                            Icon(
                                if (o.track.lean?.status == io.github.nanunic9379.rideplan.log.LeanStatus.OK) AppIcons.Chart else AppIcons.Route,
                                contentDescription = stringResource(Res.string.log_recorded),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Icon(AppIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Saved places (#170) on a page of their own; "My position" needs the phone's navigation. */
@Composable
fun PlacesPage(store: ProfileStore, rides: RideScreenState, navigation: io.github.nanunic9379.rideplan.nav.NavigationPlatform?,
    searchPlaces: (suspend (String) -> List<io.github.nanunic9379.rideplan.ride.PlaceResult>)? = null,
) {
    SubPage(stringResource(Res.string.places_title), onBack = { rides.back() }) {
        SavedPlacesSection(store, locate = navigation?.let { nav -> { nav.currentPosition() } }, searchPlaces = searchPlaces)
    }
}

/** Private zones (#6) on a page of their own. */
@Composable
fun ZonesPage(store: ProfileStore, rides: RideScreenState) {
    SubPage(stringResource(Res.string.zones_title), onBack = { rides.back() }) {
        PrivateZonesSection(store)
    }
}

@Composable
internal fun bikeTypeText(t: BikeType): String = stringResource(
    when (t) {
        BikeType.NAKED -> Res.string.bike_naked
        BikeType.TOURING -> Res.string.bike_touring
        BikeType.ADVENTURE -> Res.string.bike_adventure
        BikeType.SPORT -> Res.string.bike_sport
        BikeType.CUSTOM -> Res.string.bike_custom
        BikeType.SCOOTER -> Res.string.bike_scooter
    },
)

@Composable
internal fun engineText(e: Engine): String = stringResource(
    when (e) {
        Engine.UP_TO_150 -> Res.string.engine_small
        Engine.OVER_150 -> Res.string.engine_big
        Engine.ELECTRIC -> Res.string.engine_electric
    },
)

@Composable
internal fun engineLayoutText(l: EngineLayout): String = stringResource(
    when (l) {
        EngineLayout.INLINE -> Res.string.bike_layout_inline
        EngineLayout.V -> Res.string.bike_layout_v
        EngineLayout.BOXER -> Res.string.bike_layout_boxer
        EngineLayout.UNKNOWN -> Res.string.bike_unknown
    },
)

/** "V2", "Boxer 2", "4 in line", "1 cyl": short, for the garage line; null when not known. */
@Composable
internal fun cylindersText(bike: Bike): String? {
    val n = bike.cylinders?.takeIf { it > 0 && bike.engine != Engine.ELECTRIC } ?: return null
    return stringResource(
        when (bike.layout.takeIf { n >= 2 } ?: EngineLayout.UNKNOWN) {
            EngineLayout.INLINE -> Res.string.bike_inline_short
            EngineLayout.V -> Res.string.bike_v_short
            EngineLayout.BOXER -> Res.string.bike_boxer_short
            EngineLayout.UNKNOWN -> Res.string.bike_cylinders_short
        },
        n,
    )
}

/** The garage (#21): each bike with its type and what a full tank gives. */
@Composable
fun GaragePage(store: ProfileStore, rides: RideScreenState) {
    val data = store.data
    SubPage(stringResource(Res.string.garage_title), onBack = { rides.back() }) {
        if (data.bikes.isEmpty()) EmptyState(stringResource(Res.string.garage_empty_title), stringResource(Res.string.garage_empty))
        data.bikes.forEach { b -> BikeCard(b, isDefault = b.id == data.defaultBike?.id, now = store.time()) { rides.open(Dest.BikePage(b.id)) } }
        Button(
            onClick = { rides.open(Dest.BikePage(null)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) {
            Icon(AppIcons.Add, contentDescription = null)
            Text(stringResource(Res.string.garage_add), Modifier.padding(start = 8.dp))
        }
        Text(stringResource(Res.string.garage_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BikeCard(bike: Bike, isDefault: Boolean, now: Long, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isDefault) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RowIcon(AppIcons.Moto)
                Column(Modifier.weight(1f)) {
                    Text(bike.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(bikeTypeText(bike.type), engineText(bike.engine), cylindersText(bike)).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                }
                if (isDefault) Text(stringResource(Res.string.bike_default_tag), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                else Icon(AppIcons.Chevron, contentDescription = null)
            }
            val rules = bike.maintenance.ifEmpty { defaultMaintenanceRules(bike.finalDrive, bike.cooling) }
            val dueCount = rules.count { it.isDue(bike.odometerKm, now) }
            if (dueCount > 0) Text(stringResource(Res.string.maintenance_due_count, dueCount), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                bike.rangeKm?.let { r ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(AppIcons.Fuel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(Res.string.bike_range_short, distanceText(r.toDouble())), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(if (bike.avoidsMotorways) AppIcons.Block else AppIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(if (bike.avoidsMotorways) Res.string.bike_no_motorways else Res.string.bike_no_limits),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

/** One bike (#21): a few big choices, the 150 cc rule said clearly, range from tank × use. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BikePage(store: ProfileStore, rides: RideScreenState, id: String?) {
    val data = store.data
    val old = data.bikes.firstOrNull { it.id == id }
    var name by remember(id) { mutableStateOf(old?.name.orEmpty()) }
    var type by remember(id) { mutableStateOf(old?.type ?: BikeType.NAKED) }
    var engine by remember(id) { mutableStateOf(old?.engine ?: Engine.OVER_150) }
    val fuel = LocalFuelUnits.current
    val units = LocalUnits.current
    var finalDrive by remember(id) { mutableStateOf(old?.finalDrive ?: FinalDrive.UNKNOWN) }
    var cooling by remember(id) { mutableStateOf(old?.cooling ?: Cooling.UNKNOWN) }
    var cylinders by remember(id) { mutableStateOf(old?.cylinders) }
    var layout by remember(id) { mutableStateOf(old?.layout ?: EngineLayout.UNKNOWN) }
    var tyres by remember(id) { mutableStateOf(old?.tyres.orEmpty()) }
    var odometer by remember(id) { mutableStateOf(old?.odometerKm?.takeIf { it > 0 }?.let { units.of(it.toDouble()).roundToInt().toString() }.orEmpty()) }
    val initialRules = remember(id) {
        val defaults = defaultMaintenanceRules(old?.finalDrive ?: FinalDrive.UNKNOWN, old?.cooling ?: Cooling.UNKNOWN)
        val saved = old?.maintenance.orEmpty().associateBy { it.task }
        defaults.map { saved[it.task] ?: it }
    }
    var maintenanceRules by remember(id) { mutableStateOf(initialRules) }
    // Shown and typed in the units of the settings (#15), stored in litres and km. An unchanged
    // field keeps the stored value, so opening and saving never drifts through the conversion.
    val tank0 = remember(id) { old?.tankLitres?.let { decimalText(fuel.tankFromLitres(it)) }.orEmpty() }
    val use0 = remember(id) { old?.kmPerLitre?.let { decimalText(fuel.economyFromKmPerLitre(it)) }.orEmpty() }
    val electric0 = remember(id) { old?.electricRangeKm?.let { decimalText(units.of(it)) }.orEmpty() }
    var tank by remember(id) { mutableStateOf(tank0) }
    var use by remember(id) { mutableStateOf(use0) }
    var electric by remember(id) { mutableStateOf(electric0) }
    var isDefault by remember(id) { mutableStateOf(old == null && data.bikes.isEmpty() || old != null && data.defaultBike?.id == old.id) }
    var confirmDelete by remember { mutableStateOf(false) }
    val draft = Bike(
        id = old?.id ?: "",
        name = name.trim(),
        type = type,
        engine = engine,
        finalDrive = finalDrive,
        cooling = cooling,
        cylinders = cylinders.takeIf { engine != Engine.ELECTRIC },
        layout = if (engine != Engine.ELECTRIC && (cylinders ?: 0) >= 2) layout else EngineLayout.UNKNOWN,
        odometerKm = odometer.toIntOrNull()?.takeIf { it > 0 }?.let { units.toKm(it.toDouble()).roundToInt() } ?: 0,
        maintenance = maintenanceRules.filter { it.task.appliesTo(finalDrive, cooling) },
        maintenanceLog = old?.maintenanceLog.orEmpty(),
        tyres = tyres.trim(),
        tankLitres = if (tank == tank0) old?.tankLitres else parseDecimal(tank)?.let(fuel::tankToLitres),
        kmPerLitre = if (use == use0) old?.kmPerLitre else parseDecimal(use)?.let(fuel::economyToKmPerLitre),
        electricRangeKm = if (electric == electric0) old?.electricRangeKm else parseDecimal(electric)?.let(units::toKm),
    )
    SubPage(old?.name ?: stringResource(Res.string.bike_new), onBack = { rides.back() }) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            label = { Text(stringResource(Res.string.bike_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SectionLabel(stringResource(Res.string.bike_type))
        ChoiceBar(BikeType.entries.map { bikeTypeText(it) }, BikeType.entries.indexOf(type)) { type = BikeType.entries[it] }
        SectionLabel(stringResource(Res.string.bike_engine))
        ChoiceBar(Engine.entries.map { engineText(it) }, Engine.entries.indexOf(engine)) { index ->
            engine = Engine.entries[index]
            if (engine == Engine.ELECTRIC) {
                finalDrive = FinalDrive.ELECTRIC
                cooling = Cooling.ELECTRIC
            } else if (finalDrive == FinalDrive.ELECTRIC) {
                finalDrive = FinalDrive.UNKNOWN
                cooling = Cooling.UNKNOWN
            }
        }
        if (engine != Engine.ELECTRIC) {
            SectionLabel(stringResource(Res.string.bike_cylinders))
            val unknown = stringResource(Res.string.bike_unknown)
            ChoiceBar(CylinderChoices.map { it?.toString() ?: unknown }, CylinderChoices.indexOf(cylinders)) { i ->
                cylinders = CylinderChoices[i]
                if ((cylinders ?: 0) < 2) layout = EngineLayout.UNKNOWN
            }
            if ((cylinders ?: 0) >= 2) {
                SectionLabel(stringResource(Res.string.bike_layout))
                ChoiceBar(EngineLayout.entries.map { engineLayoutText(it) }, EngineLayout.entries.indexOf(layout)) { layout = EngineLayout.entries[it] }
            }
        }
        if (engine == Engine.UP_TO_150) {
            NoteCard(
                AppIcons.Block,
                stringResource(Res.string.bike_small_rule),
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
                title = stringResource(Res.string.bike_no_motorways),
            )
        }
        // Tyres (#296): what the rider writes, and when they went on from the maintenance log.
        SectionLabel(stringResource(Res.string.bike_tyres))
        OutlinedTextField(
            value = tyres,
            onValueChange = { tyres = it.take(TYRES_MAX_LENGTH) },
            label = { Text(stringResource(Res.string.bike_tyres_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val fitting = draft.tyreFitting()
        Text(
            if (fitting != null) tyreFittingText(fitting, withKm = true) else stringResource(Res.string.bike_tyres_source),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SectionLabel(stringResource(Res.string.maintenance_title))
        Text(stringResource(Res.string.maintenance_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FieldLabel(stringResource(Res.string.maintenance_drive))
        val drives = if (engine == Engine.ELECTRIC) listOf(FinalDrive.ELECTRIC) else listOf(FinalDrive.CHAIN, FinalDrive.SHAFT, FinalDrive.BELT, FinalDrive.UNKNOWN)
        ChoiceBar(
            drives.map { stringResource(when (it) { FinalDrive.CHAIN -> Res.string.maintenance_chain; FinalDrive.SHAFT -> Res.string.maintenance_shaft; FinalDrive.BELT -> Res.string.maintenance_belt; else -> Res.string.maintenance_unknown }) },
            drives.indexOf(finalDrive),
        ) { i ->
            val drive = drives[i]
            finalDrive = drive
            maintenanceRules = defaultMaintenanceRules(drive, cooling).map { n -> maintenanceRules.firstOrNull { it.task == n.task } ?: n }
        }
        FieldLabel(stringResource(Res.string.maintenance_cooling))
        val systems = if (engine == Engine.ELECTRIC) listOf(Cooling.ELECTRIC) else listOf(Cooling.AIR, Cooling.LIQUID, Cooling.UNKNOWN)
        ChoiceBar(
            systems.map { stringResource(when (it) { Cooling.AIR -> Res.string.maintenance_air; Cooling.LIQUID -> Res.string.maintenance_liquid; else -> Res.string.maintenance_unknown }) },
            systems.indexOf(cooling),
        ) { i ->
            val system = systems[i]
            cooling = system
            maintenanceRules = defaultMaintenanceRules(finalDrive, system).map { n -> maintenanceRules.firstOrNull { it.task == n.task } ?: n }
        }
        OutlinedTextField(
            value = odometer,
            onValueChange = { odometer = it.filter(Char::isDigit).take(8) },
            label = { Text(stringResource(Res.string.maintenance_odometer)) },
            suffix = { Text(units.symbol) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        var lastDone by remember(id) { mutableStateOf<DoneUndo?>(null) }
        val now = store.time()
        val applicableRules = maintenanceRules.filter { it.task.appliesTo(finalDrive, cooling) }
        // Why "Done" cannot be pressed yet (#300): it records the service at the current odometer.
        when {
            old == null -> Res.string.maintenance_done_needs_bike
            draft.odometerKm <= 0 -> Res.string.maintenance_done_needs_odometer
            else -> null
        }?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        applicableRules.forEach { rule ->
            val due = rule.isDue(draft.odometerKm, now)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(maintenanceTaskName(rule.task), style = MaterialTheme.typography.titleSmall)
                        if (due) Text(stringResource(Res.string.maintenance_due), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                        // The feedback of "Done": the last time it was recorded.
                        rule.lastKm?.let { km ->
                            Text(
                                stringResource(Res.string.maintenance_last, "${units.of(km.toDouble()).roundToInt()} ${units.symbol}"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        // Undo for a mis-tap on "Done": puts the rule, the odometer and the log back.
                        lastDone?.takeIf { it.rule.task == rule.task && old != null && it.bikeId == old.id }?.let { undo ->
                            TextButton(
                                onClick = {
                                    store.update { data ->
                                        data.copy(bikes = data.bikes.map { b -> if (b.id != undo.bikeId) b else b.copy(
                                            odometerKm = undo.odometerKm,
                                            maintenance = if (undo.hadRule) b.maintenance.map { r -> if (r.task == undo.rule.task) undo.rule else r }
                                            else b.maintenance.filterNot { it.task == undo.rule.task },
                                            maintenanceLog = if (b.maintenanceLog.lastOrNull()?.task == undo.rule.task) b.maintenanceLog.dropLast(1) else b.maintenanceLog,
                                        ) })
                                    }
                                    maintenanceRules = maintenanceRules.map { if (it.task == undo.rule.task) undo.rule else it }
                                    lastDone = null
                                },
                                modifier = Modifier.heightIn(min = Touch.Min),
                            ) { Text(stringResource(Res.string.snack_undo)) }
                        }
                    }
                    // Tonal, not outlined: still readable while disabled (no odometer yet), and
                    // with the corners of the other buttons.
                    FilledTonalButton(
                        onClick = {
                            // Records only this service and the odometer: other edits in the form stay unsaved
                            // until "Save", as everywhere else.
                            if (draft.odometerKm > 0 && old != null) store.update { data ->
                                val before = data.bikes.firstOrNull { it.id == old.id }
                                if (before != null) lastDone = DoneUndo(old.id, rule, before.odometerKm, before.maintenance.any { it.task == rule.task })
                                val done = rule.copy(lastKm = draft.odometerKm, lastAt = now)
                                data.copy(bikes = data.bikes.map { b -> if (b.id != old.id) b else b.copy(
                                    odometerKm = draft.odometerKm,
                                    maintenance = if (b.maintenance.any { it.task == rule.task }) {
                                        b.maintenance.map { r -> if (r.task == rule.task) r.copy(lastKm = done.lastKm, lastAt = done.lastAt) else r }
                                    } else b.maintenance + done,
                                    maintenanceLog = b.maintenanceLog + io.github.nanunic9379.rideplan.profile.MaintenanceRecord(ProfileData.newId(), rule.task, draft.odometerKm, now),
                                ) })
                            }
                            maintenanceRules = maintenanceRules.map { if (it.task == rule.task) it.copy(lastKm = draft.odometerKm, lastAt = now) else it }
                        },
                        enabled = old != null && draft.odometerKm > 0,
                        shape = Radius.Control,
                        modifier = Modifier.heightIn(min = Touch.Min),
                    ) { Text(stringResource(Res.string.maintenance_done)) }
                }
                // Interval in km (or rounded miles) and in months side by side, under their task.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    var kmText by remember(id, rule.task, units) { mutableStateOf(rule.everyKm?.let { intervalShown(it, units).toString() }.orEmpty()) }
                    OutlinedTextField(
                        value = kmText,
                        onValueChange = { input ->
                            kmText = input.filter(Char::isDigit).take(6)
                            val km = kmText.toIntOrNull()?.takeIf { n -> n > 0 }?.let { units.toKm(it.toDouble()).roundToInt() }
                            maintenanceRules = maintenanceRules.map { if (it.task == rule.task) it.copy(everyKm = km) else it }
                        },
                        label = { Text(stringResource(Res.string.maintenance_km_interval)) }, suffix = { Text(units.symbol) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                    )
                    if (rule.everyMonths != null || rule.task in setOf(MaintenanceTask.ENGINE_OIL, MaintenanceTask.BRAKE_FLUID, MaintenanceTask.COOLANT, MaintenanceTask.GENERAL_SERVICE)) {
                        OutlinedTextField(
                            value = rule.everyMonths?.toString().orEmpty(),
                            onValueChange = { input -> maintenanceRules = maintenanceRules.map { if (it.task == rule.task) it.copy(everyMonths = input.toIntOrNull()?.takeIf { n -> n > 0 }) else it } },
                            label = { Text(stringResource(Res.string.maintenance_month_interval)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (!old?.maintenanceLog.isNullOrEmpty()) {
            SectionLabel(stringResource(Res.string.maintenance_log))
            old?.maintenanceLog?.takeLast(5)?.reversed()?.forEach { entry ->
                Text("${maintenanceTaskName(entry.task)} · ${units.of(entry.odometerKm.toDouble()).roundToInt()} ${units.symbol}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SectionLabel(stringResource(Res.string.bike_range))
        if (engine == Engine.ELECTRIC) {
            OutlinedTextField(
                value = electric,
                onValueChange = { electric = it.take(8) },
                label = { Text(stringResource(Res.string.bike_electric_range)) },
                suffix = { Text(units.symbol) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = tank,
                    onValueChange = { tank = it.take(6) },
                    label = { Text(stringResource(Res.string.bike_tank)) },
                    suffix = { Text(fuel.tankSymbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = use,
                    onValueChange = { use = it.take(6) },
                    label = { Text(stringResource(Res.string.bike_use)) },
                    suffix = { Text(fuel.economySymbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        draft.rangeKm?.let { r ->
            NoteCard(
                AppIcons.Fuel,
                stringResource(Res.string.bike_range_text, distanceText(r.toDouble())),
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        RowGroup {
            SwitchRow(null, stringResource(Res.string.bike_default), stringResource(Res.string.bike_default_text), isDefault) { isDefault = it }
        }
        Button(
            onClick = {
                val bike = draft.copy(id = old?.id ?: ProfileData.newId())
                store.update { it.saveBike(bike, isDefault) }
                rides.back()
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
            shape = Radius.Control,
        ) { Text(stringResource(Res.string.save)) }
        if (old != null) {
            OutlinedButton(
                onClick = { confirmDelete = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp).heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) {
                Icon(AppIcons.Delete, contentDescription = null)
                Text(stringResource(Res.string.bike_delete), Modifier.padding(start = 8.dp))
            }
        }
    }
    if (confirmDelete && old != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(AppIcons.Delete, contentDescription = null) },
            title = { Text(stringResource(Res.string.bike_delete_title, old.name)) },
            text = { Text(stringResource(Res.string.bike_delete_text), textAlign = TextAlign.Start) },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; store.update { it.deleteBike(old.id) }; rides.back() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    modifier = Modifier.heightIn(min = Touch.Min),
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.zones_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
            },
        )
    }
}

/** "Fitted on 12 Mar 2026 (1,200 km ago)"; the km only when asked and known. */
@Composable
internal fun tyreFittingText(fitting: TyreFitting, withKm: Boolean): String {
    val km = fitting.kmSince?.takeIf { withKm && it > 0 }
    return if (km != null) stringResource(Res.string.bike_tyres_fitted_km, dateText(fitting.at), distanceText(km.toDouble()))
    else stringResource(Res.string.bike_tyres_fitted, dateText(fitting.at))
}

/**
 * The tyres of the bike ridden on [day] (#296), on the outing page: by name, as outings keep
 * it. Nothing when the bike is gone, has no tyres written, or changed them after that day.
 */
@Composable
internal fun OutingTyres(bikes: List<Bike>, bikeName: String?, day: Long) {
    val name = bikeName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return
    val bike = bikes.firstOrNull { it.name.trim().lowercase() == name }?.takeIf { it.tyresValidOn(day) } ?: return
    // The km since fitting are counted to today's odometer, not to the day of the outing.
    val fitted = bike.tyreFitting(day)?.let { tyreFittingText(it, withKm = false) }
    Text(
        listOfNotNull("${stringResource(Res.string.bike_tyres)}: ${bike.tyres}", fitted).joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 7.5 → "7.5", 35.0 → "35": what was typed, read back. */
internal fun decimalText(v: Double): String = if (v == v.roundToInt().toDouble()) "${v.roundToInt()}" else "${(v * 100).roundToInt() / 100.0}"

@Composable
private fun maintenanceTaskName(task: MaintenanceTask): String = stringResource(when (task) {
    MaintenanceTask.CHAIN_LUBE -> Res.string.maintenance_chain_lube
    MaintenanceTask.CHAIN_TENSION -> Res.string.maintenance_chain_tension
    MaintenanceTask.SHAFT_OIL -> Res.string.maintenance_shaft_oil
    MaintenanceTask.BELT_CHECK -> Res.string.maintenance_belt_check
    MaintenanceTask.ENGINE_OIL -> Res.string.maintenance_engine_oil
    MaintenanceTask.TIRES -> Res.string.maintenance_tires
    MaintenanceTask.BRAKE_PADS -> Res.string.maintenance_brake_pads
    MaintenanceTask.BRAKE_FLUID -> Res.string.maintenance_brake_fluid
    MaintenanceTask.COOLANT -> Res.string.maintenance_coolant
    MaintenanceTask.GENERAL_SERVICE -> Res.string.maintenance_general
})


/** What "Done" overwrote, so the rider can take back a mis-tap (#300). */
private class DoneUndo(val bikeId: String, val rule: MaintenanceRule, val odometerKm: Int, val hadRule: Boolean)
