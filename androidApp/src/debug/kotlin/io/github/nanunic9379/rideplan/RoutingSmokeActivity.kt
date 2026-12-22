package io.github.nanunic9379.rideplan

import android.app.Activity
import android.os.Bundle
import android.util.Log
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.AreasDownload
import io.github.nanunic9379.rideplan.route.CellsDownload
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlin.concurrent.thread

/**
 * Debug builds only (#189): the routing engine checked end to end with real data. Started by CI
 * with `adb shell am start -n io.github.nanunic9379.rideplan/.RoutingSmokeActivity`, it downloads
 * the smallest published area (Malta) the way the app does, routes Valletta to Mdina and logs one
 * line under the tag [TAG]: `RESULT OK km=... minutes=... maneuver=...` or `RESULT FAIL reason`.
 * The release source set has no such activity.
 */
class RoutingSmokeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = applicationContext
        thread(name = "routing-smoke") {
            // The network can need a moment after boot: retry network errors with backoff.
            var line = ""
            for (attempt in 1..5) {
                line = try {
                    check(app)
                } catch (e: Throwable) {
                    "RESULT FAIL ${e.javaClass.simpleName}: ${e.message.orEmpty().take(200)}"
                }
                if (!line.contains("NETWORK") && !line.contains("UnknownHost")) break
                Log.i(TAG, "attempt $attempt: $line")
                Thread.sleep(attempt * 5_000L)
            }
            Log.i(TAG, line)
            runOnUiThread { finish() }
        }
    }

    private fun check(app: android.content.Context): String {
        val service = RouteService(app)
        service.wipe()
        val points = listOf(VALLETTA, MDINA)
        val published = service.publishedAreas(points) ?: return "RESULT FAIL no published area covers Malta"
        val plan = service.plan(published, points) ?: return "RESULT FAIL no download plan for Malta"
        Log.i(TAG, "plan ${plan.bytes} bytes")
        when (plan) {
            is CellsDownload -> service.download(plan, { true }, {})
            is AreasDownload -> service.download(plan, { true }, {})
            else -> return "RESULT FAIL unexpected plan ${plan.javaClass.simpleName}"
        }
        val data = service.localData(points) ?: return "RESULT FAIL data not found after the download"
        val ride = Ride(
            name = "Smoke",
            track = points,
            stops = points.map { Stop(null, it) },
            source = Ride.Source.PLANNED,
        )
        val result = service.route(ride, data, RouteOptions())
        val minutes = result.seconds / 60
        val first = result.maneuvers.firstOrNull()?.instruction.orEmpty()
        // Valletta to Mdina is about 11 km by road, 15 to 30 minutes.
        val sane = result.km in 7.0..25.0 && minutes in 8.0..60.0 && result.shape.size > 10 && first.isNotBlank()
        val summary = "km=%.1f minutes=%.1f points=%d maneuver=%s".format(result.km, minutes, result.shape.size, first)
        return if (sane) "RESULT OK $summary" else "RESULT FAIL not sane: $summary"
    }

    private companion object {
        const val TAG = "RoutingSmoke"
        val VALLETTA = LatLon(35.8989, 14.5146)
        val MDINA = LatLon(35.8856, 14.4025)
    }
}
