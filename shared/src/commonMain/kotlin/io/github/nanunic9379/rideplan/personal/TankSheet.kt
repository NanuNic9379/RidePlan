package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.FuelUnits
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.parseDecimal
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.save
import io.github.nanunic9379.rideplan.resources.tank_sheet_cancel
import io.github.nanunic9379.rideplan.resources.tank_sheet_gallons
import io.github.nanunic9379.rideplan.resources.tank_sheet_litres
import io.github.nanunic9379.rideplan.resources.tank_sheet_text
import io.github.nanunic9379.rideplan.resources.tank_sheet_title
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/** The litres of a tank typed in the rider's fuel unit (#920): a positive number ([parseDecimal]), or null when it cannot be one. */
internal fun tankLitresFrom(text: String, fuel: FuelUnits): Double? =
    parseDecimal(text)?.let(fuel::tankToLitres)

/** The data with the tank size of the default bike set to [litres]; the bike's fill-ups are kept as they are. */
fun ProfileData.withTankLitres(litres: Double): ProfileData {
    val bike = defaultBike ?: return this
    return copy(bikes = bikes.map { if (it.id == bike.id) it.copy(tankLitres = litres) else it })
}

/**
 * The small sheet the fuel widget opens when the tank size is missing (#920): one field, in the rider's fuel unit, saved to
 * the default bike. [initial] is what the bike holds now, in litres, or null.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TankSheet(initial: Double?, onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    val fuel = LocalFuelUnits.current
    var text by remember { mutableStateOf(initial?.let { decimalText(fuel.tankFromLitres(it)) }.orEmpty()) }
    val litres = tankLitresFrom(text, fuel)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.tank_sheet_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(Res.string.tank_sheet_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(6) },
                label = { Text(stringResource(if (fuel == FuelUnits.US) Res.string.tank_sheet_gallons else Res.string.tank_sheet_litres)) },
                suffix = { Text(fuel.tankSymbol) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = Touch.Min)) { Text(stringResource(Res.string.tank_sheet_cancel)) }
                Button(onClick = { litres?.let(onSave) }, enabled = litres != null, modifier = Modifier.weight(1f).heightIn(min = Touch.Min)) {
                    Text(stringResource(Res.string.save))
                }
            }
        }
    }
}
