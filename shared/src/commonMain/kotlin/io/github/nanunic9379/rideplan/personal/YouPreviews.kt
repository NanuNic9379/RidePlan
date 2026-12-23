package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// The You tab's "Privacy and data" section without a store or a phone: for the screenshot tests.

/** The section with 12 groups, 6 places and 2 zones; [sharing] adds the 52 minutes left. */
@Composable
fun YouPrivacyPreview(sharing: Boolean) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PrivacySection(GroupsRow(12, if (sharing) 52 * 60_000L else null), places = 6, zones = 2, onOpen = {})
    }
}
