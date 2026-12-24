package io.github.nanunic9379.rideplan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.SwitchRow
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.layers_fuel
import io.github.nanunic9379.rideplan.resources.layers_ask_location
import io.github.nanunic9379.rideplan.resources.layers_offline_notice
import io.github.nanunic9379.rideplan.resources.layers_photo_hint
import io.github.nanunic9379.rideplan.resources.layers_title
import io.github.nanunic9379.rideplan.resources.layers_viewpoints
import io.github.nanunic9379.rideplan.resources.layers_lez
import io.github.nanunic9379.rideplan.resources.layers_lez_sub
import io.github.nanunic9379.rideplan.resources.layers_ztl
import io.github.nanunic9379.rideplan.resources.offroad_toggle
import io.github.nanunic9379.rideplan.resources.photo_spots_title
import io.github.nanunic9379.rideplan.resources.photo_spots_layer_help
import io.github.nanunic9379.rideplan.resources.photographer_spots_title
import io.github.nanunic9379.rideplan.resources.photographer_spots_layer_help
import io.github.nanunic9379.rideplan.resources.places_title
import io.github.nanunic9379.rideplan.resources.speed_cameras
import io.github.nanunic9379.rideplan.route.OffroadColors
import io.github.nanunic9379.rideplan.route.OffroadLegend
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * The round "Map layers" button of the Explore map (#500): one of the two controls on the right
 * of the map, the only door to every layer switch.
 */
@Composable
fun MapLayersButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier.size(Touch.Glove),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Icon(AppIcons.Layers, contentDescription = stringResource(Res.string.layers_title))
    }
}

/**
 * Every layer of the Explore map in one sheet (#500), each with its own switch: saved places,
 * photo spots, fuel and chargers, viewpoints, speed cameras, restricted zones and unpaved roads.
 * The switches write the same settings as the settings pages. The unpaved roads layer, drawn
 * only while it is on, shows its legend right under its switch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapLayersSheet(
    settings: AppSettings,
    onSettings: ((AppSettings) -> AppSettings) -> Unit,
    offroad: Boolean,
    onOffroad: (Boolean) -> Unit,
    offroadColors: OffroadColors,
    zoom: () -> Double,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Row(Modifier.padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.layers_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(Touch.Glove)) {
                    Icon(AppIcons.Close, contentDescription = stringResource(Res.string.close))
                }
            }
            SwitchRow(AppIcons.Pin, stringResource(Res.string.places_title), null, settings.quickPlaces) { v ->
                onSettings { it.copy(quickPlaces = v) }
            }
            SwitchRow(AppIcons.PhotographerMarker, stringResource(Res.string.photographer_spots_title), stringResource(Res.string.photographer_spots_layer_help), settings.photographerSpots, preserveIconColors = true) { v ->
                onSettings { it.copy(photographerSpots = v) }
            }
            SwitchRow(AppIcons.PhotoSpotMarker, stringResource(Res.string.photo_spots_title), stringResource(Res.string.photo_spots_layer_help), settings.photoSpots, preserveIconColors = true) { v ->
                onSettings { it.copy(photoSpots = v) }
            }
            SwitchRow(AppIcons.FuelMarker, stringResource(Res.string.layers_fuel), null, settings.fuelStationsOnMap, preserveIconColors = true) { v ->
                onSettings { it.copy(fuelStationsOnMap = v) }
            }
            SwitchRow(AppIcons.ViewpointMarker, stringResource(Res.string.layers_viewpoints), null, settings.viewpointsOnMap, preserveIconColors = true) { v ->
                onSettings { it.copy(viewpointsOnMap = v) }
            }
            SwitchRow(AppIcons.SpeedCameraMarker, stringResource(Res.string.speed_cameras), null, settings.speedCameras, preserveIconColors = true) { v ->
                onSettings { it.copy(speedCameras = v) }
            }
            SwitchRow(AppIcons.Block, stringResource(Res.string.layers_ztl), null, settings.ztlOnMap) { v ->
                onSettings { it.copy(ztlOnMap = v) }
            }
            // Low-emission zones (#287): their own layer, information only, so a rider can have either one without the other.
            SwitchRow(AppIcons.Block, stringResource(Res.string.layers_lez), stringResource(Res.string.layers_lez_sub), settings.lezOnMap) { v ->
                onSettings { it.copy(lezOnMap = v) }
            }
            if (settings.ztlOnMap || settings.lezOnMap) {
                // The key to the outlines stays with their switches, never colour alone.
                Box(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 8.dp)) {
                    io.github.nanunic9379.rideplan.ride.ZtlLegend(showLez = settings.lezOnMap)
                }
            }
            SwitchRow(AppIcons.PhotoSpotMarker, stringResource(Res.string.layers_photo_hint), null, settings.photoLayerHint, preserveIconColors = true) { v ->
                onSettings { it.copy(photoLayerHint = v) }
            }
            SwitchRow(AppIcons.Wifi, stringResource(Res.string.layers_offline_notice), null, settings.offlineMapNotice) { v ->
                onSettings { it.copy(offlineMapNotice = v) }
            }
            SwitchRow(AppIcons.MyLocation, stringResource(Res.string.layers_ask_location), null, settings.askToTurnOnLocation) { v ->
                onSettings { it.copy(askToTurnOnLocation = v) }
            }
            SwitchRow(AppIcons.Landscape, stringResource(Res.string.offroad_toggle), null, offroad, onChange = onOffroad)
            if (offroad) {
                // The key to the dashed lines stays with their switch.
                Box(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 8.dp)) {
                    OffroadLegend(offroadColors, zoom)
                }
            }
        }
    }
}
