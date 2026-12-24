package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.detail_done_times
import io.github.nanunic9379.rideplan.resources.ride_details_created_by
import io.github.nanunic9379.rideplan.resources.ride_details_note_own
import io.github.nanunic9379.rideplan.resources.ride_details_note_received
import io.github.nanunic9379.rideplan.resources.ride_details_received_from
import io.github.nanunic9379.rideplan.resources.ride_details_times
import io.github.nanunic9379.rideplan.resources.ride_details_title
import io.github.nanunic9379.rideplan.resources.ride_details_unknown
import io.github.nanunic9379.rideplan.resources.ride_details_unverified
import io.github.nanunic9379.rideplan.resources.ride_details_you
import io.github.nanunic9379.rideplan.ride.RideCredit
import io.github.nanunic9379.rideplan.ride.RideDetails
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The public key that goes with a shared ride (#847): only while Nostr is switched on and has a key. */
fun io.github.nanunic9379.rideplan.personal.PlatformActions?.shareKey(): String? =
    this?.nostr?.takeIf { it.data.enabled }?.data?.signer?.pubkey

/** The key kept on this phone even while Nostr is off, to recognise this rider on a stored ride (#847); never sent. */
fun io.github.nanunic9379.rideplan.personal.PlatformActions?.storedShareKey(): String? =
    this?.nostr?.data?.signer?.pubkey

/**
 * The permanent Details card of the ride page (#847): who created the ride, who sent it last, and,
 * once it was ridden, how many times. Times opens the list of outings with [onTimes]; the per-rider
 * times view is #848.
 */
@Composable
fun RideDetailsCard(details: RideDetails, onTimes: (() -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(Res.string.ride_details_title))
        RowGroup {
            NavRow(AppIcons.Person, stringResource(Res.string.ride_details_created_by), subtitle = unverified(details.createdBy), trailing = creditText(details.createdBy), onClick = null)
            details.receivedFrom?.let {
                GroupDivider()
                NavRow(AppIcons.Inbox, stringResource(Res.string.ride_details_received_from), subtitle = unverified(it), trailing = creditText(it), onClick = null)
            }
            if (details.timesRidden > 0) {
                GroupDivider()
                NavRow(
                    AppIcons.History,
                    stringResource(Res.string.ride_details_times),
                    trailing = pluralStringResource(Res.plurals.detail_done_times, details.timesRidden, details.timesRidden),
                    onClick = onTimes,
                )
            }
        }
        Text(
            stringResource(if (details.receivedFrom == null) Res.string.ride_details_note_own else Res.string.ride_details_note_received),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** A name somebody else wrote is not checked by anything: say so under the row. */
@Composable
private fun unverified(credit: RideCredit): String? =
    if (credit is RideCredit.Rider) stringResource(Res.string.ride_details_unverified) else null

/** "You", "Unknown", or "Marco · npub1x7k…q4f": the nickname and the short key, whichever there are. */
@Composable
private fun creditText(credit: RideCredit): String = when (credit) {
    RideCredit.You -> stringResource(Res.string.ride_details_you)
    RideCredit.Unknown -> stringResource(Res.string.ride_details_unknown)
    is RideCredit.Rider -> listOfNotNull(credit.ref.nickname.ifEmpty { null }, credit.ref.fingerprint).joinToString(" · ")
        .ifEmpty { stringResource(Res.string.ride_details_unknown) }
}
