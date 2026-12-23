package io.github.nanunic9379.rideplan.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import io.github.nanunic9379.rideplan.personal.StoreUpdateActions
import io.github.nanunic9379.rideplan.personal.UpdateActions
import kotlinx.coroutines.CoroutineScope

/** F-Droid version: F-Droid handles updates, the app checks nothing. */
@Suppress("UnusedReceiverParameter", "UNUSED_PARAMETER")
@Composable
fun BoxScope.UpdateOverlay(
    checkAtStart: Boolean,
    backgroundChecksEnabled: Boolean = false,
    onBackgroundCheckPermissionDenied: () -> Unit = {},
) = Unit

/** No update card on Info & updates: the store shows new versions. */
@Suppress("UNUSED_PARAMETER")
fun updateActions(context: Context, scope: CoroutineScope): UpdateActions? = null

/** F-Droid only offers Stable versions (#183). */
@Suppress("UNUSED_PARAMETER")
fun currentUpdateChannel(context: Context): UpdateChannel = UpdateChannel.STABLE

/**
 * "Open F-Droid": the store page of RidePlan in whichever F-Droid client is installed (market and
 * fdroid links are handled by F-Droid, Droid-ify and Neo Store), else the F-Droid web page.
 */
fun storeUpdateActions(context: Context): StoreUpdateActions = StoreUpdateActions {
    val id = context.packageName
    val candidates = listOf("market://details?id=$id", "https://f-droid.org/packages/$id/")
    for (url in candidates) {
        val opened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (opened) break
    }
}
