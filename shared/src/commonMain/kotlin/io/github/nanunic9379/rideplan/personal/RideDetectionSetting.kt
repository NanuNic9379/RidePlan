package io.github.nanunic9379.rideplan.personal

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.auto_ride_body
import io.github.nanunic9379.rideplan.resources.auto_ride_consent_text
import io.github.nanunic9379.rideplan.resources.auto_ride_consent_title
import io.github.nanunic9379.rideplan.resources.auto_ride_fact_local
import io.github.nanunic9379.rideplan.resources.auto_ride_fact_notification
import io.github.nanunic9379.rideplan.resources.auto_ride_fact_stays
import io.github.nanunic9379.rideplan.resources.auto_ride_keep_route
import io.github.nanunic9379.rideplan.resources.auto_ride_keep_route_text
import io.github.nanunic9379.rideplan.resources.auto_ride_recognise
import io.github.nanunic9379.rideplan.resources.auto_ride_recognise_text
import io.github.nanunic9379.rideplan.resources.auto_ride_shortcut
import io.github.nanunic9379.rideplan.resources.auto_ride_start
import io.github.nanunic9379.rideplan.resources.auto_ride_status_navigation
import io.github.nanunic9379.rideplan.resources.auto_ride_status_off
import io.github.nanunic9379.rideplan.resources.auto_ride_status_recording
import io.github.nanunic9379.rideplan.profile.OdometerConsent
import io.github.nanunic9379.rideplan.resources.auto_ride_status_waiting
import io.github.nanunic9379.rideplan.resources.auto_ride_title
import io.github.nanunic9379.rideplan.resources.nav_not_now
import io.github.nanunic9379.rideplan.resources.odometer_count
import io.github.nanunic9379.rideplan.resources.odometer_count_text
import org.jetbrains.compose.resources.stringResource

/**
 * "Automatic ride detection" (#391) as a setting row (#499): the switch on the row, the
 * explanation, the facts and the home-screen shortcut in its sheet,
 * and the consent the first time it is turned on. Lives in Settings, Riding (#517), apart from the
 * crash detection of Emergency, which has its own switch.
 */
@Composable
fun RideDetectionSetting(
    detection: RideDetectionActions,
    icon: ImageVector? = null,
    keepRoute: Boolean = false,
    onKeepRoute: (Boolean) -> Unit = {},
    recogniseRides: Boolean = true,
    onRecogniseRides: (Boolean) -> Unit = {},
) {
    var consentOpen by remember { mutableStateOf(false) }
    var pinAfterConsent by remember { mutableStateOf(false) }
    val status = when (detection.status) {
        RideDetectionStatus.OFF -> stringResource(Res.string.auto_ride_status_off)
        RideDetectionStatus.WAITING -> stringResource(Res.string.auto_ride_status_waiting)
        RideDetectionStatus.RECORDING -> stringResource(Res.string.auto_ride_status_recording)
        RideDetectionStatus.NAVIGATION -> stringResource(Res.string.auto_ride_status_navigation)
    }
    val facts = buildList {
        if (detection.active) add(status)
        add(stringResource(Res.string.auto_ride_fact_stays))
        add(stringResource(Res.string.auto_ride_fact_local))
        add(stringResource(Res.string.auto_ride_fact_notification))
    }
    // A setting (#391): once on it stays on in the background, also after a restart.
    SettingRow(
        SettingEntries.AutoRide,
        icon = icon,
        checked = detection.active,
        onChecked = { on -> if (on) consentOpen = true else detection.stop() },
        facts = facts,
        options = {
            // Off by default (#505): the rides it records keep their figures, not the road driven.
            SettingRow(
                stringResource(Res.string.auto_ride_keep_route),
                checked = keepRoute,
                onChecked = onKeepRoute,
                explanation = stringResource(Res.string.auto_ride_keep_route_text),
            )
            SettingDivider()
            // A recorded ride on a road you already have counts as another time done of it (#577).
            SettingRow(
                stringResource(Res.string.auto_ride_recognise),
                checked = recogniseRides,
                onChecked = onRecogniseRides,
                explanation = stringResource(Res.string.auto_ride_recognise_text),
            )
            SettingDivider()
            SettingRow(
                stringResource(Res.string.auto_ride_shortcut),
                // Already allowed and running: just pin it; otherwise ask first (#398).
                onClick = { if (detection.active) detection.addShortcut() else { pinAfterConsent = true; consentOpen = true } },
            )
        },
    )
    if (consentOpen) {
        AlertDialog(
            onDismissRequest = { consentOpen = false; pinAfterConsent = false },
            title = { Text(stringResource(Res.string.auto_ride_consent_title)) },
            text = { Text(stringResource(Res.string.auto_ride_consent_text)) },
            confirmButton = {
                TextButton(onClick = {
                    consentOpen = false
                    detection.start()
                    if (pinAfterConsent) detection.addShortcut()
                    pinAfterConsent = false
                }) { Text(stringResource(Res.string.auto_ride_start)) }
            },
            dismissButton = {
                TextButton(onClick = { consentOpen = false; pinAfterConsent = false }) {
                    Text(stringResource(Res.string.nav_not_now))
                }
            },
        )
    }
}

/**
 * "Count km on the odometer" (#610): the default bike's odometer counts the rides detected in the
 * background, whether or not "Automatic ride detection" saves them. Its own switch, with the same
 * consent the first time the background detection is allowed.
 */
@Composable
fun OdometerCountSetting(
    detection: RideDetectionActions,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
) {
    var consentOpen by remember { mutableStateOf(false) }
    SettingRow(
        stringResource(Res.string.odometer_count),
        icon = icon,
        checked = on,
        onChecked = { v -> if (OdometerConsent.needsAsking(v, detection.consented)) consentOpen = true else turn(detection, v, onChange) },
        explanation = stringResource(Res.string.odometer_count_text),
    )
    if (consentOpen) {
        OdometerConsentDialog(
            onConfirm = { consentOpen = false; turn(detection, true, onChange) },
            onDismiss = { consentOpen = false },
        )
    }
}

/** The consent of the always-on background detection, asked before the odometer count is turned on (#610). */
@Composable
fun OdometerConsentDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.auto_ride_consent_title)) },
        text = { Text(stringResource(Res.string.auto_ride_consent_text)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(Res.string.auto_ride_start)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.nav_not_now)) } },
    )
}

private fun turn(detection: RideDetectionActions, on: Boolean, onChange: (Boolean) -> Unit) {
    onChange(on)
    detection.odometerChanged(on)
}
