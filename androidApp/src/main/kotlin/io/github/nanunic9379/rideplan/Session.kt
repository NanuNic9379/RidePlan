package io.github.nanunic9379.rideplan

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.routeFirst
import io.github.nanunic9379.rideplan.route.DataPoints
import io.github.nanunic9379.rideplan.route.LazyPieces
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.route.AreasDownload
import io.github.nanunic9379.rideplan.route.ArrivalMarks
import io.github.nanunic9379.rideplan.route.AutoData
import io.github.nanunic9379.rideplan.route.PackProgress
import io.github.nanunic9379.rideplan.route.AutoDataLedger
import io.github.nanunic9379.rideplan.route.BackgroundData
import io.github.nanunic9379.rideplan.route.CellsDownload
import io.github.nanunic9379.rideplan.route.DataDownload
import io.github.nanunic9379.rideplan.route.PublishedArea
import io.github.nanunic9379.rideplan.route.RegionDownload
import io.github.nanunic9379.rideplan.route.RideMap
import io.github.nanunic9379.rideplan.route.RoadDataStatus
import io.github.nanunic9379.rideplan.route.RouteError
import io.github.nanunic9379.rideplan.route.RouteException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What is on screen and the route work in progress. It outlives the activity, so a theme,
 * language or font change that recreates the activity does not close the open ride.
 */
class Session(app: Application) : AndroidViewModel(app) {
    val rides = RideScreenState()
    val router = RouteServices.shared(app)
    var routeJob: Job? = null
    /** Created by the first activity, then shared by the next ones. */
    var store: ProfileStore? = null
    /**
     * Road-condition reports (#732): their own app file, written to a temporary file and renamed.
     * Old finished reports are cleaned up when the app starts. The author is the local profile id, never an account.
     */
    val roadConditions: io.github.nanunic9379.rideplan.route.RoadConditionReporter by lazy {
        val dir = app.filesDir
        val file = java.io.File(dir, "road_conditions.json")
        val conditions = io.github.nanunic9379.rideplan.route.RoadConditionStore(
            read = { file.takeIf { it.exists() }?.readText() },
            write = { text ->
                io.github.nanunic9379.rideplan.profile.DurableFile(file, keepBackup = true).write(text)
            },
            // A file that cannot be read is kept aside, not lost.
            backup = { text -> java.io.File(dir, "road_conditions.corrupt.json").writeText(text) },
            now = System::currentTimeMillis,
        ).also { it.prune() }
        io.github.nanunic9379.rideplan.route.RoadConditionReporter(
            conditions,
            authorId = { store?.data?.profile?.id },
            now = System::currentTimeMillis,
            newId = { io.github.nanunic9379.rideplan.profile.ProfileData.newId() },
            zones = { store?.data?.privateZones.orEmpty() },
        )
    }
    /**
     * The opening animation is on screen (ui/OpeningIntro.kt): decided once, on the cold start,
     * and kept here so a rotation in the middle neither restarts it nor shows it again.
     */
    var openingIntro by androidx.compose.runtime.mutableStateOf(false)
    /** The automatic cleanup of unused map data already ran in this run of the app (#266). */
    var mapCleanupDone = false
    /**
     * Live positions of ride groups (#199, #200): here so that sharing goes on when the activity
     * is recreated in the middle of a navigation. Closed with the app.
     */
    val liveShare by lazy { io.github.nanunic9379.rideplan.live.LiveShareHub(
        // Same proxy rule as the followed-rides check, read when each connection opens: live sharing never goes direct past the Nostr proxy setting.
        OkHttpRelayTransport(proxy = { FollowedRidesWorker.proxyOf(FollowedRidesWorker.socialStore(app).data) }),
        viewModelScope,
        pictureStore = groupPictures,
    ) }
    /** Pictures received from group members, one file per group, in the app's private files (#892): never in the backup. */
    val groupPictures by lazy {
        val dir = java.io.File(app.filesDir, "group-pictures")
        fun nameOf(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        fun fileOf(id: String) = java.io.File(dir, nameOf(id) + ".json")
        io.github.nanunic9379.rideplan.live.GroupPictureStore(
            read = { id -> fileOf(id).takeIf { it.exists() }?.readText() },
            write = { id, text ->
                if (text == null) io.github.nanunic9379.rideplan.profile.DurableFile(fileOf(id)).delete()
                else { dir.mkdirs(); io.github.nanunic9379.rideplan.profile.DurableFile(fileOf(id)).write(text) }
            },
            // Groups the rider left: their file, with its .new and .bak copies, goes.
            prune = { held ->
                val keep = held.mapTo(HashSet()) { nameOf(it) }
                dir.listFiles()?.map { it.name.substringBefore(".json") }?.distinct()?.filter { it !in keep }?.forEach {
                    io.github.nanunic9379.rideplan.profile.DurableFile(java.io.File(dir, "$it.json")).delete()
                }
            },
        )
    }
    /** Bluetooth between nearby bikes (#201): one radio for the app, used only while the rider's switch is on. */
    val nearbyRadio by lazy { AndroidNearbyRadio(app) }
    /** Fuel prices and toll rates downloaded at most once a day (#436). */
    val prices by lazy { PriceDownloads(app, { store?.data?.settings }, ::metered) }
    /** Per-station petrol prices of the tiles a ride crosses (#743), under the same rules. */
    val stationPrices by lazy { StationPriceDownloads(app, { store?.data?.settings }, ::metered) }
    /** Elevation tiles for gain and highest point (#84), fetched in the background during navigation. */
    val elevation by lazy { ElevationDownloads(app, { store?.data?.settings }, ::metered) }
    /** The watch of [watchAutoData] already runs. */
    private var autoDataWatched = false

    /** Mobile data, or any network the phone counts as metered. */
    fun metered(): Boolean =
        getApplication<Application>().getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false

    /** The phone is charging: with an unmetered network, the next stretch of the ride is fetched in full (#955). */
    private fun charging(): Boolean {
        val battery = getApplication<Application>().registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val status = battery?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
        return status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL
    }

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
     * Automatic road data (#418, #521), once per run of the app. When the ride on screen is closed,
     * the packs fetched by themselves for it go (nothing else keeps road data: saved rides do not).
     * While navigating, the road data and the map along the road are fetched in the background,
     * the stretch nearest to the rider first and the rest in order ([startNavigationData]); when
     * the navigation ends they go, and so after a crash at the next start. The cleanup runs even
     * with "Get road data automatically" off: it only touches what was fetched by itself earlier.
     * [position]: where the rider is now, without asking for it.
     */
    fun watchAutoData(position: () -> LatLon?) {
        if (autoDataWatched) return
        autoDataWatched = true
        // Whatever a killed navigation left: the maps now, the road data with the first cleanup below.
        rideMaps.sweepLeftovers()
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
        viewModelScope.launch { watchSavedRides() }
        // Arrived at the finish of a saved ride: its background road data goes now, not on its day (#418).
        viewModelScope.launch {
            snapshotFlow { rides.arrivedRideId }.collect { id ->
                if (id == null) return@collect
                rides.arrivedRideId = null
                // Remembered for the day, so the next app start does not fetch it again.
                store?.data?.rides?.firstOrNull { it.id == id }?.let { ride ->
                    saveArrivals(arrivals().pruned(store?.data?.rides.orEmpty(), today()).arrived(ride, today()))
                }
                cleanAutoData { it.arrived(id) }
            }
        }
        viewModelScope.launch {
            var wasNavigating = false
            snapshotFlow { rides.navigating }.distinctUntilChanged().collect { navigating ->
                if (navigating) rides.ride?.let { startNavigationData(it, position) }
                else if (wasNavigating) endNavigationData()
                wasNavigating = navigating
            }
        }
    }

    /**
     * Saved rides (#418): when one is saved, imported or changed, its road data is fetched in the
     * background ([RoadDataWorker]) and held for it until its day has passed. At the first look the
     * rides still to come are checked too, since the data may have been lost or be stale.
     */
    private suspend fun watchSavedRides() {
        var known: Map<String, Pair<Any, Int?>>? = null
        snapshotFlow { store?.data?.rides.orEmpty().associate { it.id to (it.stops to it.date) } }
            .distinctUntilChanged()
            .collect { now ->
                val before = known
                known = now
                // Before the first look, so that data damaged by a sudden power-off is fetched again with the rest (#1031).
                if (before == null) {
                    val damaged = withContext(Dispatchers.IO) { runCatching { router.removeDamaged() }.getOrDefault(emptyList()) }
                    if (damaged.isNotEmpty()) android.util.Log.w("RoadData", "damaged, removed: ${damaged.joinToString { it.area + " " + it.pack }}")
                }
                val today = today()
                val arrivals = arrivals()
                val saved = store?.data?.rides.orEmpty().associateBy { it.id }
                val changed = now.filter { (id, v) ->
                    val due = if (before == null) saved[id]?.let(AutoData::lastDay)?.let { it >= today } != false else before[id] != v
                    due && saved[id]?.let { arrivals.skips(it, today) } != true
                }
                if (store?.data?.settings?.autoRoadData != false) {
                    changed.keys.forEach { RoadDataWorker.enqueue(getApplication(), it) }
                }
                // Rides deleted or past their day let go of their road data.
                if (before != null) cleanAutoData { it }
            }
    }

    private fun arrivalPrefs() = getApplication<Application>().getSharedPreferences("road_data_arrivals", android.content.Context.MODE_PRIVATE)

    private fun arrivals(): ArrivalMarks = ArrivalMarks.decode(arrivalPrefs().getString("marks", null))

    private fun saveArrivals(marks: ArrivalMarks) = arrivalPrefs().edit().putString("marks", marks.encode()).apply()

    /** Today on the phone's calendar, days since 1970-01-01 (the unit of a ride's day). */
    private fun today(): Int = java.time.LocalDate.now().toEpochDay().toInt()

    private suspend fun cleanAutoData(release: (AutoDataLedger) -> AutoDataLedger) {
        val open = rides.ride?.let(::ridePoints).orEmpty()
        // A saved ride keeps its road data until its day has passed (#418): the others let go.
        val live = AutoData.savedHolders(store?.data?.rides.orEmpty(), today())
        val freed = withContext(Dispatchers.IO) {
            runCatching { router.releaseAndClean({ release(it).releaseSavedExcept(live) }, open) }.getOrDefault(0L)
        }
        if (BuildConfig.DEBUG && freed > 0) android.util.Log.i("AutoData", "removed $freed bytes")
    }

    /** The points that tell which road data a ride needs: a drawn track as it is, otherwise the stops. */
    private fun ridePoints(ride: Ride): List<List<LatLon>> =
        if (ride.route == null) AutoData.corridors(AutoData.planPoints(ride), AutoData.planFuel(ride))
        else AutoData.corridors(ride.stops.map { it.point }, DataPoints.fuelIn(ride.stops))

    /** Fetching along the road while navigating; null when it is not running. */
    private var navigationData: Job? = null

    /** The rider allows background fetching on mobile data (#521). */
    private fun onMobile(): Boolean = store?.data?.settings?.backgroundOnMobile != false

    /**
     * Navigation started (#521): the road data and the map of each stretch of the road are fetched
     * in the background, nearest first, never in the way of the navigation. Where the signal goes
     * before a stretch arrives, rerouting there follows the planned line (no data, no new route).
     */
    private fun startNavigationData(ride: Ride, position: () -> LatLon?) {
        navigationData?.cancel()
        navigationData = null
        if (ride.straightLines || ride.track.size < 2) return
        val stretches = BackgroundData.stretches(ride.track)
        rideMaps.keepTemporary()
        navigationData = viewModelScope.launch(Dispatchers.IO) {
            val settings = store?.data?.settings
            // One piece at a time (#955): the details are wanted only up to a window ahead of the rider.
            val lazy = settings?.lazyPieces != false && settings?.routeFirst != false
            val ends = LazyPieces.pieceEnds(LazyPieces.stopKms(ride.track, ride.stops.map { it.point }), stretches.lastOrNull()?.toKm ?: 0.0)
            val window: ((Double) -> Double)? = if (lazy) { progress -> LazyPieces.windowEndKm(progress, ends, prefetch = !metered() && charging()) } else null
            val free: (suspend (Double) -> Unit)? = if (lazy && settings?.freeRiddenPieces != false) { progress -> freeRidden(ride, progress) } else null
            if (settings?.autoRoadData != false) launch { along(stretches, position, roadData(ride), window, free) }
            launch { along(stretches, position, map(ride)) }
        }
    }

    /**
     * The navigation details of the cells more than [LazyPieces.BEHIND_KM] behind the rider go (#955),
     * except what another saved ride or the return leg still needs. Never the packs the rider downloaded.
     */
    private suspend fun freeRidden(ride: Ride, progressKm: Double) {
        val others = store?.data?.rides.orEmpty().filter { it.id != rides.savedId }.flatMap { ridePoints(it.toRide()) }
        withContext(Dispatchers.IO) { runCatching { router.freeRidden(ride.track, progressKm, ended = false, keepRoutes = others) } }
    }

    /** Navigation ended: what was fetched for it goes (the maps after a short while, see [RideMapDownloads.clearTemporary]). */
    private fun endNavigationData() {
        val running = navigationData
        navigationData = null
        rideMaps.clearTemporary()
        viewModelScope.launch {
            running?.cancelAndJoin()
            cleanAutoData { it.release(AutoData.NAVIGATION) }
        }
    }

    /**
     * Calls [fetch] for the next stretch until none is left (see [BackgroundData.next]): true = the
     * stretch is done (or there is nothing to get there), false = try again later, e.g. no signal.
     */
    private suspend fun along(
        stretches: List<BackgroundData.Stretch>,
        position: () -> LatLon?,
        fetch: suspend (BackgroundData.Stretch) -> Boolean,
        window: ((Double) -> Double)? = null,
        free: (suspend (Double) -> Unit)? = null,
    ) {
        val done = HashSet<Int>()
        var progress = 0.0
        var failures = 0
        var freedAt = 0.0
        while (true) {
            progress = BackgroundData.progressKm(stretches, position(), progress)
            // Details of the cells left behind go from time to time, not at every look (#955).
            if (free != null && progress - freedAt >= FREE_EVERY_KM) {
                freedAt = progress
                free(progress)
            }
            if (BackgroundData.finished(stretches, done, progress)) return
            val stretch = BackgroundData.next(stretches, done, progress, metered(), onMobile(), window?.invoke(progress))
            if (stretch == null) {
                delay(BackgroundData.IDLE_MS)
                continue
            }
            val ok = try {
                fetch(stretch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A full phone: nothing more can be fetched. Anything else (no signal): later.
                if ((e as? RouteException)?.error == RouteError.NO_SPACE) return
                false
            }
            if (ok) {
                done += stretch.index
                failures = 0
            } else {
                delay(BackgroundData.retryMs(++failures))
            }
        }
    }

    /**
     * The road data of a stretch, within the rider's network rules ([autoDecision], [onMobile]).
     * With "download navigation details later" (#898) the data to route comes first, then the
     * local roads (level 2) along the stretch, the stretch nearest to the rider first.
     */
    private fun roadData(ride: Ride): suspend (BackgroundData.Stretch) -> Boolean {
        var published: List<PublishedArea>? = null
        val whole = AutoData.sample(ride.track)
        fun width() = PackProgress.width(store?.data?.settings?.parallelDownloads != false)
        // The details of the whole route (#898): bytes to fetch at the start and fetched so far, for the card of the saved ride.
        val boardId = rides.savedId
        var detailsTotal: Long? = null
        var detailsDone = 0L
        // Packs gone from the server (NotFound): counted as done, so the card can still reach "ready".
        val detailsSkipped = HashSet<String>()
        return { stretch ->
            withContext(Dispatchers.IO) {
                val defer = store?.data?.settings?.routeFirst != false
                val points = AutoData.sample(stretch.points, STRETCH_POINTS)
                suspend fun routeData(): Boolean {
                    if (router.localData(points, strict = false, deferDetails = defer) != null) return true
                    // Where the cells are published: read once, online; no signal throws and tries again later.
                    val areas = published ?: router.publishedAreas(whole)?.also { published = it } ?: return true
                    val plan = router.plan(areas, points, defer) ?: return true
                    if ((plan is CellsDownload && plan.packs.isEmpty()) || (plan is AreasDownload && plan.ready)) return true
                    if (plan is RegionDownload || autoDecision(plan) != AutoData.Decision.AUTO) return false
                    when (plan) {
                        is CellsDownload -> router.download(plan, isActive = { isActive }, progress = {}, holder = AutoData.NAVIGATION, parallel = width())
                        is AreasDownload -> router.download(plan, isActive = { isActive }, progress = {}, holder = AutoData.NAVIGATION, parallel = width())
                        is RegionDownload -> Unit
                    }
                    return true
                }
                if (!routeData()) return@withContext false
                if (!defer) return@withContext true
                // The local roads along the stretch, for rerouting after a wrong turn; none to fetch in the old data format.
                // The card of the saved ride says how far they are (#898): the total is counted over the whole route, once.
                val total = detailsTotal ?: router.detailsAlong(ride.track).sumOf { it.bytes }.also { detailsTotal = it }
                if (total > 0 && detailsDone < total) boardId?.let { RoadDataBoard.set(it, RoadDataStatus.Details(detailsDone, total)) }
                // On a metered network they wait when the rider wants Wi-Fi for them.
                if (!AutoData.detailsAllowed(store?.data?.settings?.deferDetailsWifiOnly != false, metered())) return@withContext false
                for (plan in router.detailsAlong(stretch.points)) {
                    if (autoDecision(plan) != AutoData.Decision.AUTO) return@withContext false
                    // A build replaced since the phone got it has no Release any more: skip it, the update brings the new one.
                    try {
                        val before = detailsDone
                        var last = -1
                        router.download(plan, isActive = { isActive }, progress = { done ->
                            val status = RoadDataStatus.Details(before + done, total)
                            if (status.percent != last) {
                                last = status.percent
                                boardId?.let { RoadDataBoard.set(it, status) }
                            }
                        }, holder = AutoData.NAVIGATION, parallel = width())
                        detailsDone = before + plan.bytes
                    } catch (e: RouteException) {
                        if (e.cause !is RouteService.NotFound) throw e
                        if (detailsSkipped.addAll(plan.packs.map { it.id })) detailsDone += plan.bytes
                    }
                }
                if (total > 0 && router.detailsAlong(ride.track).all { p -> p.packs.all { it.id in detailsSkipped } }) boardId?.let { RoadDataBoard.set(it, RoadDataStatus.DetailsReady(total)) }
                true
            }
        }
    }

    /** The map tiles of a stretch: a temporary pack, used by the map as soon as it is there. */
    private fun map(ride: Ride): suspend (BackgroundData.Stretch) -> Boolean = { stretch ->
        val offer = withContext(Dispatchers.Default) { RideMap.offer(stretch.points) }
        val plan = when (offer) {
            is RideMap.Offer.Full -> offer.plan
            is RideMap.Offer.Reduced -> offer.plan
            else -> null
        }
        // Nothing to fetch for a stretch that fits no download: the map comes from the network.
        plan == null || rideMaps.fetch(RideMap.rideKey(stretch.points), ride.name, plan)
    }

    /** Maps along the road while navigating (#521): temporary, removed when it ends. */
    val rideMaps by lazy { RideMapDownloads(app, viewModelScope) }

    private companion object {
        /** At most this many points of a stretch are used to find its road data cells. */
        const val STRETCH_POINTS = 12

        /** The ridden cells are looked at again after this many km of progress. */
        const val FREE_EVERY_KM = 10.0
    }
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
