package io.github.nanunic9379.rideplan.route

import androidx.compose.runtime.Composable
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.area_alps
import io.github.nanunic9379.rideplan.resources.area_it
import io.github.nanunic9379.rideplan.resources.area_switzerland
import io.github.nanunic9379.rideplan.resources.area_tr
import io.github.nanunic9379.rideplan.resources.area_balkans
import io.github.nanunic9379.rideplan.resources.area_iberia
import io.github.nanunic9379.rideplan.resources.area_france_north
import io.github.nanunic9379.rideplan.resources.area_france_south
import io.github.nanunic9379.rideplan.resources.area_benelux
import io.github.nanunic9379.rideplan.resources.area_uk_ireland
import io.github.nanunic9379.rideplan.resources.area_germany_nw
import io.github.nanunic9379.rideplan.resources.area_germany_east
import io.github.nanunic9379.rideplan.resources.area_germany_south
import io.github.nanunic9379.rideplan.resources.area_czechia_slovakia
import io.github.nanunic9379.rideplan.resources.area_austria_hungary
import io.github.nanunic9379.rideplan.resources.area_poland
import io.github.nanunic9379.rideplan.resources.area_nordics
import io.github.nanunic9379.rideplan.resources.area_norway
import io.github.nanunic9379.rideplan.resources.area_iceland
import io.github.nanunic9379.rideplan.resources.area_baltics
import io.github.nanunic9379.rideplan.resources.area_russia_central
import io.github.nanunic9379.rideplan.resources.area_russia_northwest
import io.github.nanunic9379.rideplan.resources.area_russia_south
import io.github.nanunic9379.rideplan.resources.area_romania
import io.github.nanunic9379.rideplan.resources.area_ukraine_belarus
import io.github.nanunic9379.rideplan.resources.area_caucasus
import io.github.nanunic9379.rideplan.resources.area_cyprus
import io.github.nanunic9379.rideplan.resources.area_malta
import io.github.nanunic9379.rideplan.resources.mapdata_cells
import io.github.nanunic9379.rideplan.resources.mapdata_cells_area
import org.jetbrains.compose.resources.stringResource

/**
 * The name of an area of road data (#14) in the app language; areas added later than this app
 * version keep the (English) name from the index.
 */
@Composable
internal fun areaName(name: String): String = when (name.lowercase()) {
    "italy", "it" -> stringResource(Res.string.area_it)
    "alps" -> stringResource(Res.string.area_alps)
    else -> name
}

/**
 * The name of the area with id [id] in the app language (#664); areas without a translation here
 * (and areas added later than this app version) keep [fallback], the name from the index.
 */
@Composable
internal fun areaDisplayName(id: String, fallback: String): String = when (id) {
    "it" -> stringResource(Res.string.area_it)
    "alps" -> stringResource(Res.string.area_alps)
    "switzerland" -> stringResource(Res.string.area_switzerland)
    "tr" -> stringResource(Res.string.area_tr)
    "balkans" -> stringResource(Res.string.area_balkans)
    "iberia" -> stringResource(Res.string.area_iberia)
    "france-north" -> stringResource(Res.string.area_france_north)
    "france-south" -> stringResource(Res.string.area_france_south)
    "benelux" -> stringResource(Res.string.area_benelux)
    "uk-ireland" -> stringResource(Res.string.area_uk_ireland)
    "germany-nw" -> stringResource(Res.string.area_germany_nw)
    "germany-east" -> stringResource(Res.string.area_germany_east)
    "germany-south" -> stringResource(Res.string.area_germany_south)
    "czechia-slovakia" -> stringResource(Res.string.area_czechia_slovakia)
    "austria-hungary" -> stringResource(Res.string.area_austria_hungary)
    "poland" -> stringResource(Res.string.area_poland)
    "nordics" -> stringResource(Res.string.area_nordics)
    "norway" -> stringResource(Res.string.area_norway)
    "iceland" -> stringResource(Res.string.area_iceland)
    "baltics" -> stringResource(Res.string.area_baltics)
    "russia-northwest" -> stringResource(Res.string.area_russia_northwest)
    "russia-central" -> stringResource(Res.string.area_russia_central)
    "russia-south" -> stringResource(Res.string.area_russia_south)
    "romania" -> stringResource(Res.string.area_romania)
    "ukraine-belarus" -> stringResource(Res.string.area_ukraine_belarus)
    "caucasus" -> stringResource(Res.string.area_caucasus)
    "cyprus" -> stringResource(Res.string.area_cyprus)
    "malta" -> stringResource(Res.string.area_malta)
    else -> fallback
}

/** The road-data item in "Data on the phone" (#21): with the area name only when there are several (#14). */
@Composable
fun cellsLabel(area: String?): String =
    if (area == null) stringResource(Res.string.mapdata_cells) else stringResource(Res.string.mapdata_cells_area, areaName(area))
