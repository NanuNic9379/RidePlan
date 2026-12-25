package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.ztl_group_title
import io.github.nanunic9379.rideplan.resources.ztl_warning_off
import org.jetbrains.compose.resources.stringResource

/** The Restricted zones (ZTL) group of the Maps and data settings (design "Settings"): a switch for each part. */
@Composable
fun ZtlSettingsPreview() {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        SettingGroup(stringResource(Res.string.ztl_group_title)) {
            SettingRow(SettingEntries.ZtlMap, checked = true)
            SettingDivider()
            SettingRow(SettingEntries.ZtlPlanning, checked = true)
            SettingDivider()
            SettingRow(SettingEntries.ZtlAvoid, checked = false)
            SettingDivider()
            SettingRow(SettingEntries.Ztl, value = distanceText(0.5))
            SettingDivider()
            SettingRow(SettingEntries.ZtlLez, checked = true)
            SettingDivider()
            SettingRow(SettingEntries.ZtlTrust, onClick = {})
        }
    }
}
