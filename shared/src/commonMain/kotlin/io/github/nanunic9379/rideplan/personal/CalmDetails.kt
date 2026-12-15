package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.nanunic9379.rideplan.ui.Touch

/** The one-tap switch of a calm page (#522): [text] shows or hides the details kept below the essentials. */
@Composable
internal fun DetailsToggle(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(text) }
}
