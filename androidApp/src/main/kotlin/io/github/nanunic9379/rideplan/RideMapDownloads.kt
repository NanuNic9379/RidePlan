package io.github.nanunic9379.rideplan

import android.content.Context
import io.github.nanunic9379.rideplan.route.BackgroundData
import io.github.nanunic9379.rideplan.route.MapTiles
import io.github.nanunic9379.rideplan.route.RideMap
import io.github.nanunic9379.rideplan.route.RideMapInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.offline.DownloadProgress
import org.maplibre.compose.offline.DownloadStatus
import org.maplibre.compose.offline.OfflinePack
import org.maplibre.compose.offline.OfflinePackDefinition
import org.maplibre.compose.offline.OfflineStorage
import org.maplibre.compose.offline.OfflineStorageState
import org.maplibre.compose.offline.offlineStorage
import org.maplibre.compose.resource.MapRequestInterceptor
import org.maplibre.compose.resource.MapResourceError
import org.maplibre.compose.resource.MapResourceLoad
import org.maplibre.compose.resource.MapResourceLoadRequest
import org.maplibre.compose.resource.MapResourceProvider
import org.maplibre.compose.util.ExperimentalMaplibreComposeApi
import kotlinx.io.files.Path
import org.maplibre.spatialk.geojson.MultiPolygon
import org.maplibre.spatialk.geojson.Position
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * How the map talks to OpenFreeMap (#1). Set up once per process, before the first map.
 *
 * - Every tile address the map asks for tells which weekly tile version OpenFreeMap serves:
 *   the newest one seen is remembered, so a saved map made with an older one shows as out of date.
 * - While a ride map downloads, OpenFreeMap requests go through [load]: at most
 *   [MapTiles.OPENFREEMAP_MAX_PARALLEL] at a time, as their offline rules ask, with a
 *   RidePlan User-Agent. The rest of the time MapLibre's own network stack does the work.
 */
@OptIn(ExperimentalTime::class, ExperimentalMaplibreComposeApi::class)
object RideMapNetwork {
    private const val HOST = "https://tiles.openfreemap.org/"
    private const val KEY_VERSION = "tiles_version"

    @Volatile private var configured = false
    @Volatile var downloading = false
        private set
    private val gate = Semaphore(MapTiles.OPENFREEMAP_MAX_PARALLEL)
    private var userAgent = "RidePlan"
    private var prefs: android.content.SharedPreferences? = null

    /** The newest OpenFreeMap tile version the map has asked for. */
    val latest = MutableStateFlow<String?>(null)

    /** Tile version of the running download, as seen in its tile addresses. */
    @Volatile var downloadVersion: String? = null
        private set

    fun configure(context: Context) {
        if (configured) return
        synchronized(this) {
            if (configured) return
            configured = true
            prefs = context.applicationContext.getSharedPreferences("map", Context.MODE_PRIVATE)
            latest.value = prefs?.getString(KEY_VERSION, null)
            userAgent = "RidePlan/${BuildConfig.VERSION_NAME} (+https://github.com/NanuNic9379/RidePlan)"
            // The old place held only the browsing cache: free its space.
            for (name in listOf("maplibre-cache.db", "maplibre-cache.db-journal", "maplibre-cache.db-wal", "maplibre-cache.db-shm")) {
                java.io.File(context.cacheDir, name).delete()
            }
            // Throws if a map already started: then the app simply works without these extras.
            runCatching {
                DefaultMapRuntime.configure {
                    // Saved maps are not a cache: in the files folder, where Android does not
                    // clear them when space runs low.
                    cacheFile = Path(context.filesDir.path, "maplibre.db")
                    requestInterceptor = MapRequestInterceptor(rewriteUrl = { request -> seen(request.url); request.url })
                    resourceProvider = MapResourceProvider(
                        accepts = { request -> downloading && request.url.startsWith(HOST) },
                        load = ::load,
                    )
                }
            }
        }
    }

    fun start() {
        downloadVersion = null
        downloading = true
    }

    fun stop() {
        downloading = false
    }

    /** "Delete all data": the remembered version goes with the "map" preferences. */
    fun forget() {
        latest.value = null
    }

    private fun seen(url: String) {
        if (!url.startsWith(HOST)) return
        val version = RideMap.tilesVersion(url) ?: return
        if (downloading) downloadVersion = version
        // Versions are dated names: the newest sorts last.
        val known = latest.value
        if (known == null || version > known) {
            latest.value = version
            prefs?.edit()?.putString(KEY_VERSION, version)?.apply()
        }
    }

    private suspend fun load(request: MapResourceLoadRequest): MapResourceLoad {
        // A download asks for every letter range of every font, Chinese and Japanese included:
        // about 50 MB, more than the map itself. Ranges past the European, Middle Eastern and
        // Indian scripts are left out; they come already expired, so with signal the map
        // still fetches them when it needs them.
        if (request.usage == MapResourceLoadRequest.Usage.Offline && glyphStart(request.url)?.let { it >= RideMap.GLYPHS_KEPT } == true) {
            return MapResourceLoad.NoContent(null, Instant.fromEpochMilliseconds(System.currentTimeMillis()))
        }
        return gate.withPermit { withContext(Dispatchers.IO) { fetch(request.url, request.priorEtag, request.range) } }
    }

    private fun glyphStart(url: String): Int? = if (url.startsWith(HOST)) RideMap.glyphRangeStart(url) else null

    /** One request, with every outcome mapped to a [MapResourceLoad]; never throws (#129). */
    internal fun fetch(url: String, priorEtag: String?, range: LongRange?): MapResourceLoad {
        seen(url)
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            return MapResourceLoad.Failed(MapResourceError.Other, e.message ?: "bad address")
        }
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", userAgent)
            priorEtag?.let { connection.setRequestProperty("If-None-Match", it) }
            range?.let { connection.setRequestProperty("Range", "bytes=${it.first}-${it.last}") }
            val code = connection.responseCode
            val expires = expiresOf(connection)
            val modified = connection.lastModified.takeIf { it > 0 }?.let { Instant.fromEpochMilliseconds(it) }
            when {
                code == HttpURLConnection.HTTP_NOT_MODIFIED -> MapResourceLoad.NotModified(modified, expires)
                code == HttpURLConnection.HTTP_NO_CONTENT -> MapResourceLoad.NoContent(modified, expires)
                code in 200..299 -> MapResourceLoad.Bytes(
                    connection.inputStream.use { it.readBytes() },
                    connection.getHeaderField("ETag"),
                    false,
                    modified,
                    expires,
                )
                code == HttpURLConnection.HTTP_NOT_FOUND -> MapResourceLoad.Failed(MapResourceError.NotFound, "HTTP $code")
                code == 429 -> MapResourceLoad.Failed(
                    MapResourceError.RateLimit,
                    "HTTP $code",
                    retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull()
                        ?.let { Instant.fromEpochMilliseconds(System.currentTimeMillis() + it * 1000) },
                )
                code >= 500 -> MapResourceLoad.Failed(MapResourceError.Server, "HTTP $code")
                else -> MapResourceLoad.Failed(MapResourceError.Other, "HTTP $code")
            }
        } catch (e: IOException) {
            MapResourceLoad.Failed(MapResourceError.Connection, e.message ?: "connection")
        } finally {
            connection.disconnect()
        }
    }

    private fun expiresOf(connection: HttpURLConnection): Instant? {
        val maxAge = connection.getHeaderField("Cache-Control")
            ?.let { Regex("""max-age=(\d+)""").find(it)?.groupValues?.get(1)?.toLongOrNull() }
        val millis = when {
            maxAge != null -> System.currentTimeMillis() + maxAge * 1000
            connection.expiration > 0 -> connection.expiration
            else -> return null
        }
        return Instant.fromEpochMilliseconds(millis)
    }
}

/**
 * The map along the road while navigating (#521): MapLibre offline packs in its own database, one
 * per stretch of the road, so the map shows without signal. They are temporary: removed when the
 * navigation ends, and at the next start of the app if it was killed. One download at a time.
 */
class RideMapDownloads(context: Context, private val scope: CoroutineScope) {
    private val density = context.resources.displayMetrics.density
    private var job: Job? = null
    private var clearJob: Job? = null

    /** The complete temporary packs of this run, by [RideMap.rideKey] of their stretch. */
    private val complete = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** The stretches whose map is over the limits of one download: not tried again, the map comes from the network. */
    private val tooBig = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        RideMapNetwork.configure(context)
    }

    /**
     * At the start of the app nothing navigates: whatever a killed navigation left, and the maps
     * saved by earlier versions, go (see [BackgroundData.removableMap]).
     */
    fun sweepLeftovers() {
        scope.launch {
            val storage = storage() ?: return@launch
            packs(storage).filter { info(it)?.let { i -> BackgroundData.removableMap(i, atStart = true) } == true }
                .forEach { runCatching { storage.delete(it) } }
        }
    }

    /**
     * Downloads the map of one stretch and waits for it. True when it is complete, or too big to have; false when the
     * signal went (what arrived stays, and the next try goes on from there) or it was cancelled.
     */
    suspend fun fetch(ride: String, name: String?, plan: RideMap.Plan): Boolean {
        keepTemporary()
        if (ride in complete || ride in tooBig) return true
        if (job?.isActive == true) return false
        val started = start(ride, name, plan)
        started.join()
        return ride in complete || ride in tooBig
    }

    private fun start(ride: String, name: String?, plan: RideMap.Plan): Job {
        val estimate = plan.estimate
        val launched = scope.launch {
            val storage = storage() ?: return@launch
            val mine = packs(storage).filter { info(it)?.ride == ride && info(it)?.companion != true }
            // The same unfinished map resumes.
            var pack = mine.firstOrNull { p -> info(p)?.let { !it.complete && it.maxZoom == estimate.maxZoom } == true }
            var done = false
            try {
                if (pack == null) {
                    val info = RideMapInfo(
                        ride = ride,
                        name = name,
                        maxZoom = estimate.maxZoom,
                        tiles = estimate.tiles,
                        bytes = estimate.bytes,
                        savedAt = System.currentTimeMillis(),
                        temporary = true,
                    )
                    pack = storage.create(definition(plan), info.encode())
                }
                val running = pack
                RideMapNetwork.start()
                storage.resume(running)
                var end: DownloadProgress? = null
                running.downloadProgress.transformWhile { progress ->
                    emit(progress)
                    val stop = when (progress) {
                        is DownloadProgress.Healthy -> progress.status == DownloadStatus.Complete ||
                            RideMap.overLimit(progress.completedTileCount, progress.completedResourceBytes)
                        is DownloadProgress.Error, is DownloadProgress.TileLimitExceeded -> true
                        else -> false
                    }
                    if (stop) end = progress
                    !stop
                }.collect { }
                val last = end
                when {
                    last is DownloadProgress.Healthy && last.status == DownloadStatus.Complete -> {
                        val info = info(running) ?: RideMapInfo(ride, name, estimate.maxZoom, 0, 0, temporary = true)
                        running.setMetadata(
                            info.copy(
                                tiles = last.completedTileCount,
                                bytes = last.completedResourceBytes,
                                version = RideMapNetwork.downloadVersion ?: RideMapNetwork.latest.value,
                                complete = true,
                            ).encode(),
                        )
                        saveCompanion(storage, ride, name, plan)
                        complete += ride
                        done = true
                    }
                    last is DownloadProgress.Healthy || last is DownloadProgress.TileLimitExceeded -> {
                        // Bigger than one OpenFreeMap download allows: remove it, the map comes from the network.
                        tooBig += ride
                        storage.pause(running)
                        storage.delete(running)
                        pack = null
                    }
                    else -> storage.pause(running)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                RideMapNetwork.stop()
                withContext(NonCancellable) {
                    val left = pack
                    // Cancelled or failed: pause; what arrived stays for the next try, or goes with the rest.
                    if (!done && left != null) runCatching { storage.pause(left) }
                }
            }
        }
        job = launched
        return launched
    }

    /**
     * The other map style of a ride (#100): a pack with only the lowest zoom, so just its style
     * file is fetched, the tiles being already saved. Without it the dark map would not load
     * offline. Failures are ignored: the main map is already complete.
     */
    private suspend fun saveCompanion(storage: OfflineStorage, ride: String, name: String?, plan: RideMap.Plan) {
        runCatching {
            kotlinx.coroutines.withTimeoutOrNull(COMPANION_TIMEOUT_MS) {
                val info = RideMapInfo(
                    ride = ride, name = name, maxZoom = RideMap.MIN_ZOOM, tiles = 0, bytes = 0,
                    savedAt = System.currentTimeMillis(), temporary = true, companion = true,
                )
                val extra = storage.create(definition(plan, MapDefaults.DARK_STYLE, RideMap.MIN_ZOOM), info.encode())
                storage.resume(extra)
                extra.downloadProgress.first { it is DownloadProgress.Error || (it is DownloadProgress.Healthy && it.status == DownloadStatus.Complete) }
                extra.setMetadata(info.copy(complete = true).encode())
            } ?: Unit
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    /** A new navigation starts: maps waiting to be removed are kept (#300). */
    fun keepTemporary() {
        clearJob?.cancel()
        clearJob = null
    }

    /**
     * The navigation ended: stop the running download and remove the temporary packs. The finished
     * packs go a while later: they hold the tiles the map shows right after navigation, and
     * deleting them at once left it white for ~10 s while the tiles came back over the network (#300).
     */
    fun clearTemporary() {
        val running = job
        running?.cancel()
        clearJob?.cancel()
        clearJob = scope.launch {
            running?.join()
            kotlinx.coroutines.delay(TEMPORARY_GRACE_MS)
            val storage = storage() ?: return@launch
            for (pack in packs(storage)) {
                if (info(pack)?.let { BackgroundData.removableMap(it, atStart = false) } == true) runCatching { storage.delete(pack) }
            }
            complete.clear()
        }
    }

    /** "Delete all data": every map made by RidePlan. */
    fun wipe() {
        job?.cancel()
        RideMapNetwork.forget()
        complete.clear()
        scope.launch {
            val storage = storage() ?: return@launch
            for (pack in packs(storage)) if (info(pack) != null) runCatching { storage.delete(pack) }
        }
    }

    private suspend fun storage(): OfflineStorage? = runCatching {
        DefaultMapRuntime.instance.offlineStorage.also { s -> s.state.first { it is OfflineStorageState.Ready || it is OfflineStorageState.Failed } }
    }.getOrNull()

    private fun packs(storage: OfflineStorage): Set<OfflinePack> =
        (storage.state.value as? OfflineStorageState.Ready)?.packs.orEmpty()

    private fun info(pack: OfflinePack): RideMapInfo? = RideMapInfo.decode(pack.metadata.value)

    /** The rows of tiles as one shape: MapLibre takes exactly those tiles and the ones above. */
    private fun definition(plan: RideMap.Plan, style: String = MapDefaults.STYLE, maxZoom: Int = plan.estimate.maxZoom): OfflinePackDefinition = OfflinePackDefinition.Shape(
        styleUrl = style,
        shape = MultiPolygon(
            plan.areas.map { a ->
                listOf(
                    listOf(
                        Position(a.west, a.south),
                        Position(a.east, a.south),
                        Position(a.east, a.north),
                        Position(a.west, a.north),
                        Position(a.west, a.south),
                    ),
                )
            },
        ),
        pixelRatio = density,
        minZoom = RideMap.MIN_ZOOM.toDouble(),
        maxZoom = maxZoom.toDouble(),
    )

    private companion object {
        const val TEMPORARY_GRACE_MS = 120_000L
        const val COMPANION_TIMEOUT_MS = 60_000L
    }
}
