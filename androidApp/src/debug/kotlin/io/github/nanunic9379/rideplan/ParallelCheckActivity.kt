package io.github.nanunic9379.rideplan

import android.app.Activity
import android.os.Bundle
import android.util.Log
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.CellsDownload
import io.github.nanunic9379.rideplan.route.PackProgress
import io.github.nanunic9379.rideplan.route.RouteOptions
import java.io.File
import kotlin.concurrent.thread

/**
 * Debug builds only (#898): checks parallel pack downloads on a device. Modes (extra "mode"):
 * full (wipe, download), stop (wipe, stop at 35%), retry (download what is missing), route (offline
 * routing), state (only print the files). Extra "parallel" is the number of packs at a time.
 * Everything goes to logcat under [TAG].
 */
class ParallelCheckActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("mode") ?: "full"
        val parallel = intent.getIntExtra("parallel", PackProgress.PACK_PARALLEL)
        val app = applicationContext
        thread(name = "parallel-check") {
            try {
                run(app, mode, parallel)
            } catch (e: Throwable) {
                Log.i(TAG, "DONE $mode FAIL ${e.javaClass.simpleName}: ${e.message.orEmpty().take(200)}")
            }
            Log.i(TAG, "FINISHED $mode")
            runOnUiThread { finish() }
        }
    }

    private fun say(m: String) { Log.i(TAG, m) }

    private fun state(app: android.content.Context, label: String) {
        val root = File(app.noBackupFilesDir, "routing/cells")
        val installed = File(root, "installed.txt").takeIf { it.isFile }?.readLines().orEmpty().filter { it.isNotBlank() }
        val staging = File(root, "staging")
        val parts = root.walkTopDown().filter { it.name.endsWith(".part") }.count()
        val lists = File(root, "packlists").listFiles().orEmpty().map { it.nameWithoutExtension }.sorted()
        val tiles = File(root, "tiles").walkTopDown().count { it.isFile }
        Log.i(TAG, "STATE $label installed=${installed.size} ${installed.sorted()} packlists=${lists.size} tiles=$tiles stagingExists=${staging.exists()} stagingFiles=${staging.walkTopDown().count { it.isFile }} partFiles=$parts")
    }

    private fun run(app: android.content.Context, mode: String, parallel: Int) {
        val service = RouteService(app)
        val points = listOf(LECCO, BOLOGNA)
        if (mode == "state") return state(app, "now")
        if (mode == "route") {
            val data = service.localData(points) ?: return say("DONE route FAIL no local data")
            val ride = Ride(name = "P", track = points, stops = points.map { Stop(null, it) }, source = Ride.Source.PLANNED)
            val r = service.route(ride, data, RouteOptions())
            return say("DONE route OK km=%.1f minutes=%.0f points=%d".format(r.km, r.seconds / 60, r.shape.size))
        }
        if (mode == "full" || mode == "stop") service.wipe()
        val published = service.publishedAreas(points) ?: return say("DONE $mode FAIL no published area")
        val plan = service.plan(published, points) as? CellsDownload ?: return say("DONE $mode FAIL plan is not cells")
        Log.i(TAG, "PLAN packs=${plan.packs.size} missingBytes=${plan.bytes} ids=${plan.packs.map { it.id }} parallel=$parallel")
        if (plan.packs.isEmpty()) return say("DONE $mode OK nothing missing")
        val t0 = System.currentTimeMillis()
        var last = -1L
        var maxSeen = 0L
        var drops = 0
        var calls = 0
        val stopAt = if (mode == "stop") plan.bytes * 35 / 100 else Long.MAX_VALUE
        var stopped = false
        val progress = { done: Long ->
            calls++
            if (done < maxSeen) drops++
            maxSeen = maxOf(maxSeen, done)
            if (done != last) Log.i(TAG, "P ${System.currentTimeMillis() - t0}ms $done/${plan.bytes} ${done * 100 / plan.bytes}%")
            last = done
            if (done >= stopAt) stopped = true
        }
        try {
            service.download(plan, { !stopped }, progress, null, parallel)
            Log.i(TAG, "DOWNLOAD returned normally in ${System.currentTimeMillis() - t0}ms calls=$calls drops=$drops last=$last of ${plan.bytes}")
        } catch (e: Throwable) {
            Log.i(TAG, "DOWNLOAD threw ${e.javaClass.simpleName} after ${System.currentTimeMillis() - t0}ms calls=$calls drops=$drops last=$last stopped=$stopped")
        }
        state(app, "after-$mode")
        Log.i(TAG, "DONE $mode OK")
    }

    private companion object {
        const val TAG = "ParallelCheck"
        val LECCO = LatLon(45.8566, 9.3977)
        val BOLOGNA = LatLon(44.4949, 11.3426)
    }
}
