package io.github.nanunic9379.rideplan

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.route.AreasDownload
import io.github.nanunic9379.rideplan.route.AutoData
import io.github.nanunic9379.rideplan.route.AutoDataLedger
import io.github.nanunic9379.rideplan.route.DataDownload
import io.github.nanunic9379.rideplan.route.CellsDownload
import io.github.nanunic9379.rideplan.route.ReadyOfflineActions
import io.github.nanunic9379.rideplan.route.RegionDownload
import io.github.nanunic9379.rideplan.route.RoutingRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What is on screen and the route work in progress. It outlives the activity, so a theme,
 * language or font change that recreates the activity does not close the open ride.
 */
class Session(app: Application) : AndroidViewModel(app) {
    val rides = RideScreenState()
    val router = RouteService(app)
    var routeJob: Job? = null
    /** Created by the first activity, then shared by the next ones. */
    var store: ProfileStore? = null
    /** The automatic cleanup of unused map data already ran in this run of the app (#266). */
    var mapCleanupDone = false
    /**
     * Live positions of ride groups (#199, #200): here so that sharing goes on when the activity
     * is recreated in the middle of a navigation. Closed with the app.
     */
    val liveShare by lazy { io.github.nanunic9379.rideplan.live.LiveShareHub(OkHttpRelayTransport(), viewModelScope) }
    /** Bluetooth between nearby bikes (#201): one radio for the app, used only while the rider's switch is on. */
    val nearbyRadio by lazy { AndroidNearbyRadio(app) }
    /** Fuel prices and toll rates downloaded at most once a day (#436). */
    val prices by lazy { PriceDownloads(app, { store?.data?.settings }, ::metered) }
    /** The watch of [watchAutoData] already runs. */
    private var autoDataWatched = false

    /** Mobile data, or any network the phone counts as metered. */
    fun metered(): Boolean =
        getApplication<Application>().getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false

    /**
     * Road data a ride needs (#418): fetched by itself, or offered with a button as before, by the
     * rider's settings and the network. Whole regions (before #45) are always offered.
     */
    fun autoDecision(data: DataDownload): AutoData.Decision {
        if (data is RegionDownload) return AutoData.Decision.ASK
        val settings = store?.data?.settings ?: return AutoData.Decision.ASK
        return AutoData.decide(settings.autoRoadData, metered(), settings.autoOnMobile, data.bytes)
    }

    /**
     * Automatic road data (#418), once per run of the app: when the ride on screen is closed, the
     * packs fetched by themselves for it go, except those a saved ride still to ride or the home
     * area needs; the same when a saved ride is deleted or ridden; when a navigation starts, the
     * road data along the ride is fetched if missing, so re-routing works without signal. The
     * cleanup runs even with "Get road data automatically" off: it only touches what was fetched
     * by itself earlier.
     */
    fun watchAutoData() {
        if (autoDataWatched) return
        autoDataWatched = true
        viewModelScope.launch {
            var first = true
            snapshotFlow { rides.ride == null }.distinctUntilChanged().collect { closed ->
                // At app start nothing is open: holders left by an earlier run (killed app) go too.
                if (closed) {
                    if (first) cleanAutoData { it.releaseAll() } else cleanAutoData { it.release(AutoData.OPEN_RIDE) }
                }
                first = false
            }
        }
        viewModelScope.launch {
            // A saved ride deleted, or ridden: its data may go now, not only when a ride closes.
            snapshotFlow { store?.data?.rides?.map { it.id to it.ridden.isEmpty() }?.toSet() }
                .distinctUntilChanged().drop(1).collect {
                    // Never in the middle of a navigation: the ride on screen keeps its data anyway,
                    // and the cleanup closes the routing engine.
                    if (!rides.navigating) cleanAutoData { it }
                }
        }
        viewModelScope.launch {
            snapshotFlow { rides.navigating }.distinctUntilChanged().collect { navigating ->
                if (navigating) rides.ride?.let { prefetch(it) }
            }
        }
    }

    private suspend fun cleanAutoData(release: (AutoDataLedger) -> AutoDataLedger) {
        val data = store?.data ?: return
        val open = rides.ride?.let(::ridePoints)
        val routes = AutoData.keptRoutes(data.rides, open, System.currentTimeMillis())
        val home = AutoData.home(data.rides.mapNotNull { r -> r.stops.firstOrNull()?.let { LatLon(it.lat, it.lon) } })
        val freed = withContext(Dispatchers.IO) { runCatching { router.releaseAndClean(release, routes, home) }.getOrDefault(0L) }
        if (BuildConfig.DEBUG && freed > 0) android.util.Log.i("AutoData", "removed $freed bytes")
    }

    /** The points that tell which road data a ride needs: a drawn track as it is, otherwise the stops. */
    private fun ridePoints(ride: Ride): List<LatLon> =
        if (ride.route == null && ride.track.size >= 2) AutoData.sample(ride.track) else ride.stops.map { it.point }

    /** Silent, never in the way of the navigation: any failure only leaves the data missing. */
    private suspend fun prefetch(ride: Ride) {
        val points = ridePoints(ride)
        if (points.isEmpty()) return
        withContext(Dispatchers.IO) {
            runCatching {
                if (router.localData(points, strict = false) != null) return@runCatching
                val published = router.publishedAreas(points) ?: return@runCatching
                val plan = router.plan(published, points) ?: return@runCatching
                if (autoDecision(plan) != AutoData.Decision.AUTO) return@runCatching
                when (plan) {
                    is CellsDownload -> router.download(plan, isActive = { isActive }, progress = {}, holder = AutoData.OPEN_RIDE)
                    is AreasDownload -> router.download(plan, isActive = { isActive }, progress = {}, holder = AutoData.OPEN_RIDE)
                    is RegionDownload -> Unit
                }
            }
        }
    }

    /** Maps saved for rides, for use without signal (#1). */
    val rideMaps by lazy { RideMapDownloads(app, viewModelScope).also { it.actions.ready = readyOffline(it) } }

    /** "Ready without signal" (#67): the road data of the ride, then its map, behind one button. */
    private fun readyOffline(maps: RideMapDownloads) = ReadyOfflineActions(
        rideMap = maps.actions,
        scope = viewModelScope,
        hasRoadData = { points -> withContext(Dispatchers.IO) { router.localData(points, strict = false) != null } },
        planRoadData = { points ->
            withContext(Dispatchers.IO) {
                // Only on the rider's button: the road data already fetched for this ride is theirs now (#418).
                runCatching { router.adopt(points) }
                val published = router.publishedAreas(points)
                if (published != null) router.plan(published, points)
                else RoutingRegion.bestFor(router.published(), points)?.let(::RegionDownload)
            }
        },
        downloadRoadData = { data, progress ->
            withContext(Dispatchers.IO) {
                when (data) {
                    is RegionDownload -> router.download(data.region, isActive = { isActive }, progress)
                    is CellsDownload -> router.download(data, isActive = { isActive }, progress)
                    is AreasDownload -> router.download(data, isActive = { isActive }, progress)
                }
            }
        },
        mustAskForMobile = { maps.mustAskForMobile() },
    )
}

/** The last viewed map area (Explore): a small preference file, never in the backup. */
class MapViewPrefs(context: Context) : MapViewMemory {
    private val prefs = context.getSharedPreferences("map", Context.MODE_PRIVATE)

    override fun load(): MapView? {
        if (!prefs.contains("lat")) return null
        return MapView(
            prefs.getFloat("lat", 0f).toDouble(),
            prefs.getFloat("lon", 0f).toDouble(),
            prefs.getFloat("zoom", 0f).toDouble(),
        )
    }

    override fun save(view: MapView) {
        prefs.edit().putFloat("lat", view.lat.toFloat()).putFloat("lon", view.lon.toFloat()).putFloat("zoom", view.zoom.toFloat()).apply()
    }
}
