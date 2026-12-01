package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.tour_back
import io.github.nanunic9379.rideplan.resources.tour_crash_text
import io.github.nanunic9379.rideplan.resources.tour_crash_title
import io.github.nanunic9379.rideplan.resources.tour_done
import io.github.nanunic9379.rideplan.resources.tour_garage_text
import io.github.nanunic9379.rideplan.resources.tour_garage_title
import io.github.nanunic9379.rideplan.resources.tour_help_text
import io.github.nanunic9379.rideplan.resources.tour_help_title
import io.github.nanunic9379.rideplan.resources.tour_navigate_text
import io.github.nanunic9379.rideplan.resources.tour_navigate_title
import io.github.nanunic9379.rideplan.resources.tour_next
import io.github.nanunic9379.rideplan.resources.tour_offer_later
import io.github.nanunic9379.rideplan.resources.tour_offer_start
import io.github.nanunic9379.rideplan.resources.tour_offer_text
import io.github.nanunic9379.rideplan.resources.tour_offer_title
import io.github.nanunic9379.rideplan.resources.tour_offline_text
import io.github.nanunic9379.rideplan.resources.tour_offline_title
import io.github.nanunic9379.rideplan.resources.tour_plan_text
import io.github.nanunic9379.rideplan.resources.tour_plan_title
import io.github.nanunic9379.rideplan.resources.tour_progress
import io.github.nanunic9379.rideplan.resources.tour_share_text
import io.github.nanunic9379.rideplan.resources.tour_share_title
import io.github.nanunic9379.rideplan.resources.tour_skip
import io.github.nanunic9379.rideplan.resources.tour_stops_text
import io.github.nanunic9379.rideplan.resources.tour_stops_title
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The cards of the guided tour (#295), in order. [key] is the middle part of its strings
 * (`tour_<key>_title`, `tour_<key>_text`), checked in every language by a test. Only features
 * that exist in the app are listed; the tour shows cards, it never creates rides or stops.
 */
enum class TourStep(val key: String) {
    PLAN("plan"),
    STOPS("stops"),
    OFFLINE("offline"),
    NAVIGATE("navigate"),
    CRASH("crash"),
    GARAGE("garage"),
    SHARE("share"),
    HELP("help"),
}

/** When the guided tour is offered. */
object TourCatalog {
    /**
     * The offer shows once, right after the welcome ([pending]). It waits while the What's New
     * dialog is up (never both in one start) and never shows during navigation.
     */
    fun shouldOffer(pending: Boolean, whatsNewOpen: Boolean, navigating: Boolean, tourOpen: Boolean): Boolean =
        pending && !whatsNewOpen && !navigating && !tourOpen
}

private val TourStep.title: StringResource
    get() = when (this) {
        TourStep.PLAN -> Res.string.tour_plan_title
        TourStep.STOPS -> Res.string.tour_stops_title
        TourStep.OFFLINE -> Res.string.tour_offline_title
        TourStep.NAVIGATE -> Res.string.tour_navigate_title
        TourStep.CRASH -> Res.string.tour_crash_title
        TourStep.GARAGE -> Res.string.tour_garage_title
        TourStep.SHARE -> Res.string.tour_share_title
        TourStep.HELP -> Res.string.tour_help_title
    }

private val TourStep.text: StringResource
    get() = when (this) {
        TourStep.PLAN -> Res.string.tour_plan_text
        TourStep.STOPS -> Res.string.tour_stops_text
        TourStep.OFFLINE -> Res.string.tour_offline_text
        TourStep.NAVIGATE -> Res.string.tour_navigate_text
        TourStep.CRASH -> Res.string.tour_crash_text
        TourStep.GARAGE -> Res.string.tour_garage_text
        TourStep.SHARE -> Res.string.tour_share_text
        TourStep.HELP -> Res.string.tour_help_text
    }

private val TourStep.icon: ImageVector
    get() = when (this) {
        TourStep.PLAN -> AppIcons.Map
        TourStep.STOPS -> AppIcons.Pin
        TourStep.OFFLINE -> AppIcons.Download
        TourStep.NAVIGATE -> AppIcons.Route
        TourStep.CRASH -> AppIcons.Warning
        TourStep.GARAGE -> AppIcons.Moto
        TourStep.SHARE -> AppIcons.Share
        TourStep.HELP -> AppIcons.Info
    }

/** The first-launch question: start the tour or leave it for later. Not blocking. */
@Composable
fun TourOfferDialog(onStart: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(Res.string.tour_offer_title)) },
        text = { Text(stringResource(Res.string.tour_offer_text)) },
        confirmButton = {
            TextButton(onClick = onStart, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.tour_offer_start)) }
        },
        dismissButton = {
            TextButton(onClick = onLater, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.tour_offer_later)) }
        },
    )
}

/**
 * The tour: one card at a time with Back, Next and Skip. No animation, so it follows "reduce
 * motion" by design; each new card is announced as a live region for TalkBack.
 */
@Composable
fun TourDialog(onClose: () -> Unit) {
    val steps = TourStep.entries
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index]
    val last = index == steps.lastIndex
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.tour_progress, index + 1, steps.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClose, modifier = Modifier.defaultMinSize(minHeight = Touch.Min, minWidth = Touch.Min)) {
                        Text(stringResource(Res.string.tour_skip))
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(88.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(step.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(44.dp))
                    }
                    Text(
                        stringResource(step.title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(step.text),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = { index-- },
                        enabled = index > 0,
                        modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                        shape = Radius.Control,
                    ) { Text(stringResource(Res.string.tour_back)) }
                    Button(
                        onClick = { if (last) onClose() else index++ },
                        modifier = Modifier.weight(1f).heightIn(min = Touch.Glove),
                        shape = Radius.Control,
                    ) { Text(stringResource(if (last) Res.string.tour_done else Res.string.tour_next)) }
                }
            }
        }
    }
}
