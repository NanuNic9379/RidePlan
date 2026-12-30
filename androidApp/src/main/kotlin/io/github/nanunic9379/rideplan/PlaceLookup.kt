package io.github.nanunic9379.rideplan

import android.content.Context
import android.location.Geocoder
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PlaceResult
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

/** Runs the geocoder's blocking calls, which ignore cancellation: two at a time, apart from the caller. */
internal object PlaceLookup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(2))

    /** The result of [block]. The time limit covers the wait for a free slot too: a hung call blocks nobody for good. */
    suspend fun <T> run(timeoutMs: Long = 10_000, block: () -> T): T {
        val lookup = scope.async { runCatching(block) }
        val result = withTimeoutOrNull(timeoutMs) { lookup.await() }
        if (result == null) {
            lookup.cancel()
            throw IOException("Place search timed out")
        }
        return result.getOrThrow()
    }
}

/** A top-level function, so a call that hangs keeps no Activity. */
internal fun geocode(context: Context, query: String): List<PlaceResult> {
    @Suppress("DEPRECATION")
    return Geocoder(context, Locale.getDefault()).getFromLocationName(query, 5)
        .orEmpty()
        .mapNotNull { address ->
            val label = address.getAddressLine(0) ?: address.featureName ?: return@mapNotNull null
            PlaceResult(label, LatLon(address.latitude, address.longitude))
        }
        .distinctBy { it.point }
}
