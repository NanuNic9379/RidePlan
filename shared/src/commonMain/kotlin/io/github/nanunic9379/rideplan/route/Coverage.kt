package io.github.nanunic9379.rideplan.route

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.route_missing_between
import io.github.nanunic9379.rideplan.resources.route_missing_countries
import io.github.nanunic9379.rideplan.resources.route_missing_country
import io.github.nanunic9379.rideplan.resources.route_needs_space
import io.github.nanunic9379.rideplan.resources.route_not_covered
import io.github.nanunic9379.rideplan.resources.route_no_way_between
import io.github.nanunic9379.rideplan.resources.route_not_covered_stops
import io.github.nanunic9379.rideplan.resources.route_outside_stop_n
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.StopTag
import io.github.nanunic9379.rideplan.ride.countryNames
import io.github.nanunic9379.rideplan.ride.stopTagText
import io.github.nanunic9379.rideplan.ride.stopTags
import org.jetbrains.compose.resources.stringResource

/** A stop outside the published road data (#14), with the sign it has on the map. */
data class OutsideStop(val tag: StopTag, val name: String?)

/**
 * Coverage check (#14): which stops of the ride fall outside the published grid cells.
 * Empty when every stop is covered or when the published cells are unknown (no network,
 * old whole-region data), so the generic message is shown.
 */
fun outsideStops(stops: List<Stop>, published: RoutingCells?): List<OutsideStop> {
    if (published == null || published.packs.none { it.level == 1 }) return emptyList()
    return published.outside(stops.map { it.point }).map { OutsideStop(stopTags(stops)[it], stops[it].name?.trim()?.ifEmpty { null }) }
}

/**
 * Same check over several areas (#14): the stops outside the area the ride mostly belongs to
 * (see [RoutingAreas.outside]). Empty when no area is known.
 */
fun outsideStops(stops: List<Stop>, published: List<PublishedArea>): List<OutsideStop> =
    RoutingAreas.outside(published, stops.map { it.point }).map { OutsideStop(stopTags(stops)[it], stops[it].name?.trim()?.ifEmpty { null }) }

/**
 * The rider's text for [RouteState.NotCovered]: the countries with no road data when they are known
 * ("Turkey is not covered yet", #270), otherwise the stops that have none, so it is clear what to
 * move (a stop across the border, a typo in an imported link), not just "no data".
 */
@Composable
internal fun NotCoveredText(state: RouteState.NotCovered) {
    val missing = state.missing
    val text = if (missing != null) {
        val names = missing.countries.map { code -> countryNames[code]?.let { stringResource(it) } ?: code }.joinToString(", ")
        when (missing.kind) {
            MissingCoverage.Kind.ONE_COUNTRY -> stringResource(Res.string.route_missing_country, names)
            MissingCoverage.Kind.COUNTRIES -> stringResource(Res.string.route_missing_countries, names)
            MissingCoverage.Kind.BETWEEN -> stringResource(Res.string.route_missing_between, names)
            MissingCoverage.Kind.NO_WAY -> stringResource(Res.string.route_no_way_between)
        }
    } else if (state.outside.isEmpty()) {
        stringResource(Res.string.route_not_covered)
    } else {
        val names = state.outside.map { it.name ?: it.tag.number?.let { n -> stringResource(Res.string.route_outside_stop_n, n) } ?: stopTagText(it.tag) }
        stringResource(Res.string.route_not_covered_stops, names.joinToString(", "))
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Space used on the phone after a download: about 2.5 times the download itself. */
@Composable
internal fun spaceNote(download: DataDownload): String = stringResource(Res.string.route_needs_space, formatBytes(download.tileBytes))

/** Space the phone must keep free besides the data itself, as the download checks it. */
internal const val FREE_MARGIN_BYTES = 200_000_000L

/** What a download needs free on the phone: the data once unpacked, and a margin. */
internal fun neededSpace(download: DataDownload): Long = download.tileBytes + FREE_MARGIN_BYTES

/** True when the free space is known and too small for the download (#664). */
internal fun lacksSpace(download: DataDownload, freeBytes: Long?): Boolean = freeBytes != null && freeBytes < neededSpace(download)
