package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.nav.ColdHintCard
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.cold_at_note
import io.github.nanunic9379.rideplan.resources.cold_at_title
import io.github.nanunic9379.rideplan.resources.dark_at_15
import io.github.nanunic9379.rideplan.resources.dark_at_30
import io.github.nanunic9379.rideplan.resources.dark_at_sunset
import io.github.nanunic9379.rideplan.resources.dark_at_title
import io.github.nanunic9379.rideplan.resources.nav_cold_ice_title
import io.github.nanunic9379.rideplan.resources.nav_cold_line
import io.github.nanunic9379.rideplan.ride.ColdStatus
import io.github.nanunic9379.rideplan.ride.DayPlan
import io.github.nanunic9379.rideplan.ride.DaySegments
import io.github.nanunic9379.rideplan.ride.DayVerdicts
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideWeather
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.StopWeather
import io.github.nanunic9379.rideplan.ride.WarnThresholds
import io.github.nanunic9379.rideplan.ui.ChoiceGrid
import org.jetbrains.compose.resources.stringResource

/** The cases of the warnings card the screenshots show (#231). */
enum class WarnPreviewCase { MAIN, OFFLINE_KEPT, OFFLINE_NONE, TOO_FAR, NO_TIMES, MULTI_DAY, CLEAR }

private const val DAY = 86_400_000L
private const val MIN = 60_000L

// Saturday 2 January 2027, on a phone one hour ahead of UTC.
private const val FIRST_DATE = 20_820
private const val OFFSET = 60

private val bologna = LatLon(44.4949, 11.3426)
private val futa = LatLon(44.1219, 11.2886)
private val firenzuola = LatLon(44.1226, 11.3797)

private fun stop(name: String, p: LatLon, overnight: Boolean = false) = Stop(name, p, Stop.Kind.STOP, overnight = overnight, plan = null)

private fun exampleWarnings(case: WarnPreviewCase): SheetWarnings {
    val midnight = RideWeather.midnightOf(FIRST_DATE, OFFSET)
    val th = WarnThresholds()
    if (case == WarnPreviewCase.MULTI_DAY) {
        val ride = Ride(
            "Tuscany in 3 days", emptyList(),
            listOf(
                stop("Bologna", bologna), stop("Passo della Futa", futa), stop("Firenze", LatLon(43.7696, 11.2558), true),
                stop("Siena", LatLon(43.3188, 11.3308), true), stop("Roma", LatLon(41.9028, 12.4964)),
            ),
            Ride.Source.PLANNED,
        )
        val plans = listOf(
            DayPlan(1, 570, 990, mapOf(0 to 570, 1 to 700, 2 to 990), listOf(0), LatLon(43.7696, 11.2558), 2, 0),
            DayPlan(2, 570, 1040, mapOf(3 to 1440 + 1040), listOf(2), LatLon(43.3188, 11.3308), 3, 2),
            DayPlan(3, 540, 970, mapOf(4 to 2880 + 970), listOf(3), LatLon(41.9028, 12.4964), 4, 3),
        )
        val forecast = listOf(weather(1, 0.0, midnight + 700 * MIN), weather(3, 3.0, midnight + (1440 + 1040) * MIN), weather(4, 4.0, midnight + (2880 + 970) * MIN))
        return SheetWarnings(
            true, true, ColdStatus.CHECKED, DayVerdicts.of(plans, ride.stops, midnight, FIRST_DATE, OFFSET, forecast, th),
            ride, th, forecast, OFFSET, midnight, null, null, null,
        )
    }
    val ride = Ride(
        "Futa Pass loop", emptyList(),
        listOf(stop("Bologna", bologna), stop("Passo della Futa", futa), stop("Firenzuola", firenzuola), stop("Bologna", bologna)),
        Ride.Source.PLANNED,
    )
    val times = if (case == WarnPreviewCase.NO_TIMES) mapOf<Int, Int?>(0 to null, 1 to null, 2 to null, 3 to null) else mapOf(0 to 810, 1 to 910, 2 to 960, 3 to 1045)
    val plan = DayPlan(
        1, times[0], times[3], times, if (case == WarnPreviewCase.NO_TIMES) emptyList() else listOf(0), bologna, 3, 0,
    )
    val clear = case == WarnPreviewCase.CLEAR
    val forecast = if (case == WarnPreviewCase.OFFLINE_NONE || case == WarnPreviewCase.TOO_FAR || clear) emptyList() else listOf(
        weather(0, 5.0, midnight + 810 * MIN), weather(1, 0.0, midnight + 910 * MIN),
        weather(2, 2.0, midnight + 960 * MIN), weather(3, 3.0, midnight + 1045 * MIN),
    )
    val status = when (case) {
        WarnPreviewCase.OFFLINE_KEPT -> ColdStatus.KEPT
        WarnPreviewCase.OFFLINE_NONE -> ColdStatus.UNAVAILABLE
        WarnPreviewCase.TOO_FAR -> ColdStatus.TOO_FAR
        else -> ColdStatus.CHECKED
    }
    return SheetWarnings(
        true, true, status,
        DayVerdicts.of(listOf(plan), ride.stops, midnight, FIRST_DATE, OFFSET, if (status == ColdStatus.CHECKED || status == ColdStatus.KEPT) forecast else emptyList(), th),
        ride, th, forecast, OFFSET, midnight,
        RideWeather.DEFAULT_START_MINUTES.takeIf { case == WarnPreviewCase.NO_TIMES },
        (FIRST_DATE + 30).let { io.github.nanunic9379.rideplan.ride.ColdStatus.checkableFrom(it) }.takeIf { case == WarnPreviewCase.TOO_FAR },
        180L.takeIf { case == WarnPreviewCase.OFFLINE_KEPT },
    )
}

private fun weather(stop: Int, temp: Double, at: Long) = StopWeather(stop = stop, at = at, tempC = temp)

private val noActions = WarnActions({}, {}, {}, {})

/** The ride sheet's warnings card in one of its cases. */
@Composable
fun RideWarningsPreview(case: WarnPreviewCase = WarnPreviewCase.MAIN) {
    Column(Modifier.fillMaxWidth().padding(12.dp).verticalScroll(rememberScrollState())) {
        SheetWarningsCard(exampleWarnings(case), noActions)
    }
}

/** "Along the route": the daylight strip, the temperature line and the segments. */
@Composable
fun RideTimelinePreview() {
    val m = exampleWarnings(WarnPreviewCase.MAIN)
    val v = m.verdicts.first()
    val segments = DaySegments.of(
        v.plan, m.ride.stops, m.firstMidnight, v.sunsetMillis, listOf(58.0, 31.0, 53.0), 142.0, m.forecast, 0,
    )
    Surface(color = MaterialTheme.colorScheme.surface) {
        TimelineContent(m, v, segments, Modifier.verticalScroll(rememberScrollState()))
    }
}

/** "Make this ride work": the options for the late arrival and the cold. */
@Composable
fun RideFixPreview() {
    val m = exampleWarnings(WarnPreviewCase.MAIN)
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        FixContent(m, m.verdicts.first(), { _, _ -> }, {}, {}, Modifier.verticalScroll(rememberScrollState()))
    }
}

/** The cold hint on the Ride Display (always dark): the card and the "+1" of a second warning waiting. */
@Composable
fun ColdHintPreview() {
    Column(Modifier.fillMaxWidth().background(Color.Black).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                ColdHintCard(
                    stringResource(Res.string.nav_cold_ice_title),
                    stringResource(Res.string.nav_cold_line, "0 °C", "Passo della Futa", "12 km"),
                )
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.heightIn(min = 56.dp),
            ) {
                Row(Modifier.padding(horizontal = 14.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("+1", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** The thresholds of the warnings in Settings: presets, with today's behaviour selected. */
@Composable
fun WarningThresholdsPreview() {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.dark_at_title), style = MaterialTheme.typography.titleSmall)
        ChoiceGrid(listOf(stringResource(Res.string.dark_at_sunset), stringResource(Res.string.dark_at_15), stringResource(Res.string.dark_at_30)), 0) { _: Int -> }
        Text(stringResource(Res.string.cold_at_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        ChoiceGrid(WarnThresholds.COLD_PRESETS.map { "$it\u00A0°C" }, 1) { _: Int -> }
        Text(
            stringResource(Res.string.cold_at_note, "1\u00A0°C"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Make this ride work" with the shorter variant (#768): distance, arrival, margin and what it fixes. */
@Composable
fun RideFixShorterPreview() {
    val base = exampleWarnings(WarnPreviewCase.MAIN)
    val variant = io.github.nanunic9379.rideplan.ride.Variant(
        "a1", "Short", 1, 3, listOf(Stop("Sasso Marconi", LatLon(44.3084, 11.3156), Stop.Kind.VIA)),
    )
    // The ride leaves at 13:30 and takes 3 h 55 for 142 km, as the card above says.
    val stops = base.ride.stops.mapIndexed { i, s -> if (i == 0) s.copy(plan = io.github.nanunic9379.rideplan.ride.StopPlan(time = 810)) else s }
    val ride = base.ride.copy(stops = stops, variants = listOf(variant))
    val basis = io.github.nanunic9379.rideplan.ride.ShorterVariant.Basis(142.0, 235 * 60.0, null)
    val verdictsOf = { r: Ride, t: io.github.nanunic9379.rideplan.ride.Timetable ->
        DayVerdicts.of(DayPlan.of(r, t), r.stops, base.firstMidnight, FIRST_DATE, OFFSET, emptyList(), base.thresholds)
    }
    val table = io.github.nanunic9379.rideplan.ride.Timetable.of(ride, basis.km, basis.seconds, null)
    val v = DayVerdicts.of(DayPlan.of(ride, table), ride.stops, base.firstMidnight, FIRST_DATE, OFFSET, base.forecast, base.thresholds).first()
    val offer = io.github.nanunic9379.rideplan.ride.ShorterVariant.offer(ride, v, basis, 1.0, verdictsOf)
    val m = SheetWarnings(
        base.sunsetOn, base.coldOn, base.status, listOf(v), ride, base.thresholds, base.forecast, base.offsetMinutes,
        base.firstMidnight, base.assumedStartMinutes, base.checkableFromDay, base.forecastAgeMinutes,
        shorter = listOfNotNull(offer?.let { v.day to it }).toMap(),
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        FixContent(m, v, { _, _ -> }, {}, {}, Modifier.verticalScroll(rememberScrollState()))
    }
}
