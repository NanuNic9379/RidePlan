package io.github.nanunic9379.rideplan

import android.app.ActivityManager
import android.content.Context
import com.valhalla.valhalla.Valhalla
import com.valhalla.valhalla.ValhallaException
import com.valhalla.valhalla.config.ValhallaConfigFactory
import com.valhalla.valhalla.config.ValhallaConfigManager
import com.valhalla.valhalla.files.ValhallaFile
import io.github.nanunic9379.rideplan.personal.MapDataItem
import io.github.nanunic9379.rideplan.profile.civilDate
import io.github.nanunic9379.rideplan.profile.DurableFile
import io.github.nanunic9379.rideplan.ride.DayTowns
import io.github.nanunic9379.rideplan.ride.Town
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.DataPoints
import io.github.nanunic9379.rideplan.route.MapRetention
import io.github.nanunic9379.rideplan.route.PackProgress
import io.github.nanunic9379.rideplan.route.ParallelRun
import io.github.nanunic9379.rideplan.route.RouteError
import io.github.nanunic9379.rideplan.route.RouteException
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.SpeedLimits
import io.github.nanunic9379.rideplan.route.RoadSurfaces
import io.github.nanunic9379.rideplan.route.RoadTolls
import io.github.nanunic9379.rideplan.route.AreasDownload
import io.github.nanunic9379.rideplan.route.AutoData
import io.github.nanunic9379.rideplan.route.AutoDataLedger
import io.github.nanunic9379.rideplan.route.PackRef
import io.github.nanunic9379.rideplan.route.CellsDownload
import io.github.nanunic9379.rideplan.route.LazyPieces
import io.github.nanunic9379.rideplan.route.AcrossRoute
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.BorderGates
import io.github.nanunic9379.rideplan.route.CrossArea
import io.github.nanunic9379.rideplan.route.AreaLeg
import io.github.nanunic9379.rideplan.route.DataDownload
import io.github.nanunic9379.rideplan.route.FuelData
import io.github.nanunic9379.rideplan.route.FuelFile
import io.github.nanunic9379.rideplan.route.FuelMap
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.LocalArea
import io.github.nanunic9379.rideplan.route.EnginePool
import io.github.nanunic9379.rideplan.route.LegKey
import io.github.nanunic9379.rideplan.route.RoadCache
import io.github.nanunic9379.rideplan.route.WalkKey
import io.github.nanunic9379.rideplan.route.JunctionRoad
import io.github.nanunic9379.rideplan.route.LongRoute
import io.github.nanunic9379.rideplan.route.RoadSoFar
import io.github.nanunic9379.rideplan.route.StopLegs
import io.github.nanunic9379.rideplan.route.StopWindows
import io.github.nanunic9379.rideplan.route.PublishedArea
import io.github.nanunic9379.rideplan.route.RoadNotes
import io.github.nanunic9379.rideplan.route.OfflinePlaces
import io.github.nanunic9379.rideplan.route.PlaceIndex
import io.github.nanunic9379.rideplan.route.PlaceIndexFile
import io.github.nanunic9379.rideplan.route.RoutingArea
import io.github.nanunic9379.rideplan.route.RoutingAreas
import io.github.nanunic9379.rideplan.route.RoutingIndex
import io.github.nanunic9379.rideplan.route.RoutingMemory
import io.github.nanunic9379.rideplan.route.StorageFull
import io.github.nanunic9379.rideplan.route.RoutingPack
import io.github.nanunic9379.rideplan.route.RoutingCells
import io.github.nanunic9379.rideplan.route.RoutingData
import io.github.nanunic9379.rideplan.route.RoutingRegion
import io.github.nanunic9379.rideplan.route.RegionDownload
import io.github.nanunic9379.rideplan.route.ValhallaDataVersion
import io.github.nanunic9379.rideplan.route.ValhallaRoadAttributes
import io.github.nanunic9379.rideplan.route.RoadAttributes
import io.github.nanunic9379.rideplan.route.FastestRoute
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.route.ValhallaRoute
import io.github.nanunic9379.rideplan.route.TrackBans
import io.github.nanunic9379.rideplan.route.ValhallaTrackCheck
import io.github.nanunic9379.rideplan.route.ValhallaMotorroads
import io.github.nanunic9379.rideplan.route.BanStretch
import io.github.nanunic9379.rideplan.route.RouteStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlin.coroutines.cancellation.CancellationException

/**
 * On-phone routing (#3). Every function blocks: call it off the main thread.
 *
 * Network: only the index of the areas (routing-index-data branch, [RoutingIndex]), their lists of
 * published data and the chosen files, from the Release of each area's latest build (#14, #653).
 * Grid-cell data (#45): the cells around the ride all go into the tile directory of their area,
 * which Valhalla reads directly. Each area (#14) has its own directory, so a ride in the Alps
 * does not wipe the cells of Italy; Italy stays where it was before #14 (routing/cells), so
 * nothing is downloaded again. Whole regions downloaded before #45 remain usable.
 * The ride's stops never leave the phone.
 */
class RouteService(context: Context) {
    private val app = context.applicationContext
    /** Excluded from backup: hundreds of MB that can be downloaded again. */
    private val dir = File(app.noBackupFilesDir, "routing").apply { mkdirs() }

    /** The other areas (#14): routing/areas/<area id>/, laid out like Italy's directory. */
    private val areasDir = File(dir, "areas")

    /** The cities and towns of the world for search (#90), whatever the areas on the phone, and the SHA-256 it was checked with. */
    private val worldPlaces = File(dir, PlaceIndex.WORLD_FILE)
    private val worldSha = File(dir, PlaceIndex.WORLD_FILE + ".sha256")

    /** Copy of the last index read, so the choice of the area also works offline. */
    private val indexCopy = File(dir, "areas.json")

    /**
     * Grid-cell data (#45) of one area: tile directory, copy of the build manifest, packs already
     * extracted, fuel stations of each installed cell (#7, <pack id>.tsv).
     */
    private inner class AreaFiles(val id: String, val root: File = rootOf(id)) {
        val tiles = File(root, "tiles")
        val manifest = File(root, "manifest.json")
        val installed = File(root, "installed.txt")
        val fuel = File(root, "fuel")
        /** Seasonal closures and speed cameras of this area (#13), from its Release. */
        val notes = File(root, RoadNotes.FILE)
        /** Towns, passes, peaks and named places of this area for search (#90), from its Release. */
        val places = File(root, PlaceIndex.FILE)
        /** The tiles of each pack (<pack id>.txt), so one pack can be removed alone (#418). */
        val packLists = File(root, "packs")

        fun cells(): RoutingCells? = runCatching { RoutingCells.parse(manifest.readText()) }.getOrNull()

        /**
         * The packs whose files are all there. One cut short, as after the phone switched off while it was being
         * written (#1031), is not: a ride that needs it fetches it again instead of finding no road.
         */
        fun installedPacks(): Set<String> = listedPacks() - damaged()

        /** The files are looked at once: what is written after the app started is whole. */
        private fun damaged(): Set<String> = damagedPacks.computeIfAbsent(root.path) {
            val packs = cells()?.packs.orEmpty().associateBy { it.id }
            listedPacks().filterTo(HashSet()) { p -> packs[p]?.let { PackDisk.isShort(File(packLists, "$p.txt"), tiles, it.tileBytes) } == true }
                .also { if (it.isNotEmpty()) android.util.Log.w("RoadData", "damaged in $id: $it") }
        }

        /** Every pack in the list, the damaged ones too. */
        fun listedPacks(): Set<String> =
            runCatching { installed.readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet() }.getOrDefault(emptySet())
    }

    /** By folder of an area, the packs found damaged and not fetched again yet ([AreaFiles.installedPacks]). */
    private val damagedPacks = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    private fun rootOf(area: String) = if (area == RoutingAreas.ITALY) File(dir, "cells") else File(areasDir, area)

    init {
        AreaSwap.recoverAll(dir)
        AreaSwap.recoverAll(areasDir)
    }

    /** The folder where a new build of [area] is gathered while the one in use still serves ([AreaSwap]). */
    private fun nextOf(area: AreaFiles) = AreaFiles(area.id, AreaSwap.next(area.root))

    private fun files(area: String): AreaFiles {
        // No id can lead outside the routing directory.
        require(RoutingAreas.AREA_ID.matches(area)) { "Invalid area" }
        return AreaFiles(area)
    }

    /** Italy first, then every valid directory under routing/areas. */
    private fun areaIds(): List<String> = listOf(RoutingAreas.ITALY) +
        areasDir.listFiles { f -> f.isDirectory }.orEmpty().map { it.name }
            .filter { RoutingAreas.AREA_ID.matches(it) && it != RoutingAreas.ITALY }.sorted()

    /** Road notes read from each area's file, by file and modification time. */
    private val notesCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, RoadNotes>>()

    /** Areas whose place index was already looked for in this run of the app (#90). */
    private val placesTried = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** When the world file (#90) and the missing area indexes may be looked for again. */
    @Volatile private var worldNextTry = 0L
    @Volatile private var placesNextTry = 0L

    /** Areas whose road notes were already fetched in this run of the app. */
    private val notesTried = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private val usage = MapUsage(app)

    /** The packs fetched by themselves and who still needs them (#418). */
    private val ledgerFile = File(dir, "auto.json")

    /** Guards the ledger and each area's installed.txt between a download and a cleanup. */
    private val packLock = Any()
    /** One download of an area at a time (#906): they share its staging folder, tile lists and installed.txt. */
    private val areaLocks = AreaLocks<String>()

    /** Packs a download is installing right now: no cleanup touches them (#418). */
    private val installing = java.util.concurrent.ConcurrentHashMap.newKeySet<PackRef>()

    /** Bytes of the packs being unpacked now, by all downloads: counted against the free space (#898). */
    private val reservedBytes = java.util.concurrent.atomic.AtomicLong(0)

    private fun ledger(): AutoDataLedger = AutoDataLedger.decode(runCatching { ledgerFile.readText() }.getOrNull())

    private fun changeLedger(change: (AutoDataLedger) -> AutoDataLedger) = synchronized(packLock) {
        val next = change(ledger())
        if (next.packs.isEmpty()) ledgerFile.delete() else DurableFile(ledgerFile).write(next.encode())
    }

    /** Marks the road data behind [data] as used now (#266). */
    private fun markUsed(data: RoutingData) {
        when (data) {
            is RoutingData.Region -> usage.touch(data.region.id)
            is RoutingData.Cells -> usage.touch(cellsItemId(data.area))
            is RoutingData.Across -> data.parts.forEach { markUsed(it.data) }
        }
    }

    /** Last use of a region: the latest of its routing and the file's own date (download, update). */
    private fun regionUsed(id: String): Long? =
        maxOf(usage.lastUsed(id) ?: 0L, File(dir, "$id.tar").lastModified()).takeIf { it > 0 }

    private fun cellsUsed(area: String): Long? {
        val f = files(area)
        return maxOf(usage.lastUsed(cellsItemId(area)) ?: 0L, f.manifest.lastModified(), f.installed.lastModified()).takeIf { it > 0 }
    }

    /** The engine's tile cache for this phone's memory (#111), see [RoutingMemory]. */
    private val tileCacheBytes: Int by lazy {
        val manager = app.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { manager?.getMemoryInfo(it) }
        RoutingMemory.cacheBytes(if (manager != null) memory.totalMem else 0L, manager?.isLowRamDevice == true)
    }

    /** The engines in use, one for each area of the ride: none is closed while a road is being calculated (#989). */
    private val engines by lazy { EnginePool<Valhalla>(tileCacheBytes) { it.close() } }

    /** Writes the engines' configuration: one for all of them, as its first use takes most of the time of opening an engine. */
    private val configs by lazy { ValhallaConfigManager(app, ValhallaFile(app, "valhalla.json", dir)) }

    /**
     * Gets ready what every engine needs (#989), before a road is asked for or while its data is being fetched:
     * the library, more than 100 MB, and the writer of the configuration.
     */
    fun prepareEngine() {
        runCatching {
            System.loadLibrary("valhalla-wrapper")
            synchronized(this) { if (engines.ids.isEmpty()) configs.writeConfig(ValhallaConfigFactory.usingTilesDir(dir.absolutePath)) }
        }
    }

    /**
     * Opens the engines for the stops chosen so far ([points]), so that the road does not wait for them (#989). With no
     * stop yet, or no road data there, only [prepareEngine] is done. Gives way to a calculation.
     */
    fun warmUp(points: List<LatLon>, deferDetails: Boolean, fuel: Set<Int> = emptySet(), cancelled: () -> Boolean) {
        prepareEngine()
        runCatching {
            if (points.isEmpty()) return
            val data = localData(points, strict = false, deferDetails = deferDetails, fuel = fuel) ?: return
            val each = if (data is RoutingData.Across) data.parts.map { it.data } else listOf(data)
            gate.run(RoutePriority.PLANNING, cancelled) {
                synchronized(this) {
                    engines.prepare(dataIds(data))
                    each.forEach { checkpoint(RoutePriority.PLANNING, cancelled); engineFor(it) }
                }
            }
        }
    }

    private fun dataIds(data: RoutingData): Set<String> =
        if (data is RoutingData.Across) data.parts.mapTo(LinkedHashSet()) { it.data.dataId } else setOf(data.dataId)

    /** The areas with cells on the phone. */
    fun localAreas(compatibleOnly: Boolean = false): List<LocalArea> = areaIds().mapNotNull { id ->
        val f = files(id)
        f.cells()?.let { cells ->
            LocalArea(id, cells, f.installedPacks()).takeIf {
                !compatibleOnly || ValhallaDataVersion.compatible(cells.valhalla, BuildConfig.VALHALLA_VERSION)
            }
        }
    }

    /** The areas as last read from the index; only Italy before the first reading. */
    fun areas(): List<RoutingArea> {
        // Read at every look of a ride otherwise (every leg of a long ride asks): parsed again only when the file changed.
        val stamp = indexCopy.lastModified() to indexCopy.length()
        areasCache?.let { (seen, parsed) -> if (seen == stamp) return parsed }
        val parsed = runCatching { RoutingAreas.parse(indexCopy.readText()) }.getOrNull() ?: return RoutingAreas.FALLBACK
        areasCache = stamp to parsed
        return parsed
    }

    @Volatile private var areasCache: Pair<Pair<Long, Long>, List<RoutingArea>>? = null

    /** Where rides changed area before, kept for the next time (#989). */
    /** The places of junctions.json were chosen before they were moved onto the road (#1044). */
    private val junctions = JunctionMemory(File(dir, "junctions-road.json")).also { File(dir, "junctions.json").delete() }

    /** Junctions between areas that were moved to land (#913), by the place first chosen: a reroute starts from them. */
    private val junctionHints = java.util.concurrent.ConcurrentHashMap<LatLon, LatLon>()

    /**
     * Reads the index again (#653, see [RoutingIndex]); when it cannot (offline, not published yet,
     * a format this version cannot read) the last copy, then the old frozen index, or Italy only.
     */
    private fun refreshAreas(): List<RoutingArea> {
        val result = RoutingIndex.read(
            current = { readIndex(RoutingIndex.CURRENT_URL) },
            cached = { indexCopy.takeIf { it.isFile }?.readText() },
            legacy = { readIndex(BuildConfig.ROUTING_RELEASES_URL + RoutingIndex.LEGACY_RELEASE + "/areas.json") },
        )
        result.save?.let { runCatching { indexCopy.writeText(it) } }
        return result.areas
    }

    private fun readIndex(url: String): String = get(url).use { RouteStream.readCapped(it, MAX_INDEX_BYTES) }.decodeToString()

    /** Fuel stops next to a road calculated since the app started (#1023): it reaches them without the local roads around. */
    @Volatile private var onRoad: Set<LatLon> = emptySet()

    /** The ride has the calculated [road]: the ones of [stations] next to it are not a reason to fetch more data. */
    fun nextToRoad(stations: List<LatLon>, road: List<LatLon>) {
        val new = stations.filter { p -> p !in onRoad && DataPoints.nextTo(p, road) }
        if (new.isNotEmpty()) onRoad = (onRoad.toList() + new).takeLast(MAX_ON_ROAD).toSet()
    }

    /**
     * Road data already on the phone that routes the ride, with no network. [strict]: only an
     * area whose outline holds every stop (see [RoutingAreas.local]); otherwise any area whose
     * cells cover them. A ride across areas uses each area's cells for its own legs
     * ([CrossArea.local]): when re-routing on the move the first leg is the area of the current
     * position. Then the whole regions from before #45. [around]: when an area on the way misses cells, a longer way round it too (#1024), last.
     */
    fun localData(points: List<LatLon>, strict: Boolean = true, deferDetails: Boolean = false, fuel: Set<Int> = emptySet(), around: Boolean = false): RoutingData? {
        val areas = areas()
        val local = localAreas(compatibleOnly = true)
        // Without counting the fuel stops along the road first (#1023), then as plain stops: data fetched for them before is good too.
        val ways = listOf(fuel, emptySet()).distinct()
        for (along in ways) {
            RoutingAreas.local(areas, local, points, strict = true, deferDetails = deferDetails, fuel = along, onRoad = onRoad, mainRoads = strict)?.let { a -> a.cells?.let { return RoutingData.Cells(it, a.id) } }
            CrossArea.local(areas, local, points, deferDetails, along, onRoad, mainRoads = strict)?.let { return it }
        }
        if (!strict) for (along in ways) {
            RoutingAreas.local(areas, local, points, strict = false, deferDetails = deferDetails, fuel = along, onRoad = onRoad)?.let { a -> a.cells?.let { return RoutingData.Cells(it, a.id) } }
        }
        RoutingRegion.bestFor(installed().filter { ValhallaDataVersion.compatible(it.valhalla, BuildConfig.VALHALLA_VERSION) }, points)
            ?.let { return RoutingData.Region(it) }
        if (around) for (along in ways) CrossArea.local(areas, local, points, deferDetails, along, onRoad, around = true)?.let { return it }
        return null
    }

    /**
     * The published builds of the areas that may hold the ride (#14), best first. Null if no area
     * has published cells (then whole regions are used, as before #45). Without network but with
     * data on the phone that covers the stops: an empty list, so that data is used.
     */
    fun publishedAreas(points: List<LatLon>, fuel: Set<Int> = emptySet(), around: Boolean = false): List<PublishedArea>? {
        val areas = refreshAreas()
        val found = LinkedHashMap<String, PublishedArea>()
        val tried = HashSet<String>()
        // Areas with no usable build: the way across is worked out again without them (another chain of areas may do).
        val unavailable = HashSet<String>()
        var first = true
        for (round in 0 until MAX_READ_ROUNDS) {
            val batch = RoutingAreas.toRead(areas, points, MAX_AREAS_TRIED, unavailable, fuel).filter { tried.add(it.id) }
            if (batch.isEmpty()) {
                if (first) return emptyList()
                break
            }
            first = false
            for ((area, read) in batch.zip(readCells(batch))) {
                when (read) {
                    is CellsRead.Found -> found[area.id] = PublishedArea(area, read.cells)
                    is CellsRead.Missing -> unavailable += area.id
                    is CellsRead.Failed -> {
                        // An area in between is skipped (the way may go round it); one that holds a stop is needed.
                        if (points.any(area::covers)) {
                            if (localData(points, strict = false, fuel = fuel, around = around) != null) return emptyList()
                            throw RouteException(RouteError.NETWORK, read.error.javaClass.simpleName)
                        }
                        unavailable += area.id
                    }
                }
            }
            if (unavailable.isEmpty()) break
        }
        return found.values.toList().ifEmpty { null }
    }

    private sealed interface CellsRead {
        class Found(val cells: RoutingCells) : CellsRead
        data object Missing : CellsRead
        class Failed(val error: IOException) : CellsRead
    }

    /** The published cells of each area, [READ_PARALLEL] at a time, in the order of [areas]. */
    private fun readCells(areas: List<RoutingArea>): List<CellsRead> {
        fun read(area: RoutingArea): CellsRead = try {
            val cells = manifest(releaseUrl(area.release))
            if (ValhallaDataVersion.compatible(cells.valhalla, BuildConfig.VALHALLA_VERSION)) CellsRead.Found(cells) else CellsRead.Missing
        } catch (e: NotFound) {
            CellsRead.Missing
        } catch (e: IllegalArgumentException) {
            CellsRead.Missing // a format this version cannot read: as if the area were not there
        } catch (e: IOException) {
            CellsRead.Failed(e)
        }
        if (areas.size == 1) return listOf(read(areas[0]))
        val pool = java.util.concurrent.Executors.newFixedThreadPool(READ_PARALLEL)
        try {
            return pool.invokeAll(areas.map { a -> java.util.concurrent.Callable { read(a) } }).map { it.get() }
        } finally {
            pool.shutdownNow()
        }
    }

    /**
     * The build manifest of a Release: cells-v2.json (level 1 and level 2 packs apart, #898) when it
     * is published and readable, otherwise cells.json. Old builds have only cells.json.
     */
    private fun manifest(base: String): RoutingCells {
        fun read(name: String) = RoutingCells.parse(get(base + name).use { RouteStream.readCapped(it, MAX_INDEX_BYTES) }.decodeToString())
        return try {
            read(RoutingCells.SPLIT_MANIFEST)
        } catch (e: NotFound) {
            read("cells.json")
        } catch (e: IllegalArgumentException) {
            read("cells.json")
        }
    }

    /**
     * What to download for the ride among the published areas, one or several (#14); null if they do not cover it.
     * [deferDetails] (#898): only the data to compute the route; the local roads along it come later, see [detailsAlong].
     */
    fun plan(published: List<PublishedArea>, points: List<LatLon>, deferDetails: Boolean = false, fuel: Set<Int> = emptySet()): DataDownload? {
        val local = localAreas().map { area ->
            val cells = area.cells
            if (cells != null && !ValhallaDataVersion.compatible(cells.valhalla, BuildConfig.VALHALLA_VERSION)) {
                // Force replacement even when the stale manifest has the same build id.
                area.copy(cells = cells.copy(build = "incompatible-${cells.build}"))
            } else area
        }
        return RoutingAreas.download(published, local, points, deferDetails, fuel, onRoad, index = areas())
    }

    /** Throws NO_SPACE, with the bytes needed and free, when [needed] does not fit (#951). */
    private fun checkRoom(needed: Long) {
        if (needed <= 0) return
        val free = dir.usableSpace
        if (!StorageFull.hasRoom(free, needed)) throw RouteException(RouteError.NO_SPACE, StorageFull.noSpaceDetail(needed + StorageFull.HEADROOM_BYTES, free))
    }

    /**
     * The cells of every area a ride crosses, one area after the other; progress counts over all of
     * them. [holder]: fetched by itself for it (#418), see the other [download].
     */
    fun download(plan: AreasDownload, isActive: () -> Boolean, progress: (Long) -> Unit, holder: String? = null, parallel: Int = 1) {
        // Without what another download brought since this one was planned (#1033).
        checkRoom(plan.parts.sumOf { part -> missing(part).sumOf { it.tileBytes } })
        var done = 0L
        for (part in plan.parts) {
            if (part.packs.isEmpty()) continue
            val start = done
            download(part, isActive, { progress(start + it) }, holder, parallel)
            done += part.bytes
        }
    }

    /**
     * Downloads the missing packs, [parallel] at a time (see [PackProgress.width]), checks the SHA-256 of each and only then moves
     * its tiles into the shared directory. If interrupted, the completed packs are kept.
     * [holder]: the packs are fetched by themselves for it (#418): temporary, removed by
     * [releaseAndClean] once nothing needs them. Null: the rider asked, they stay (#266 aside).
     * Progress counts the bytes of all packs together and never goes back.
     */
    fun download(plan: CellsDownload, isActive: () -> Boolean, progress: (Long) -> Unit, holder: String? = null, parallel: Int = 1) =
        areaLocks.withLock(plan.area) { downloadLocked(plan, isActive, progress, holder, parallel) }

    /** The data of the area on the phone is not the one of [plan]: all the packs of the plan are fetched, and then it goes. */
    private fun replaces(plan: CellsDownload): Boolean = otherBuild(files(plan.area), plan)

    private fun otherBuild(area: AreaFiles, plan: CellsDownload): Boolean = area.cells().let {
        // Another manifest format of the same build is replaced too: the pack ids mean other contents (#898).
        it == null || it.build != plan.cells.build || it.format != plan.cells.format ||
            !ValhallaDataVersion.compatible(it.valhalla, BuildConfig.VALHALLA_VERSION) ||
            (plan.wipe && (it.valhalla != plan.cells.valhalla || it.osmDate != plan.cells.osmDate))
    }

    /** The packs of [plan] not on the phone now. */
    private fun missing(plan: CellsDownload): List<RoutingPack> {
        val area = files(plan.area)
        val here = when {
            !replaces(plan) -> area.installedPacks()
            // An earlier try at the new build stopped half way: it goes on from there.
            else -> nextOf(area).takeIf { !otherBuild(it, plan) }?.installedPacks() ?: return plan.packs
        }
        return plan.packs.filter { it.id !in here }
    }

    private fun downloadLocked(plan: CellsDownload, isActive: () -> Boolean, progress: (Long) -> Unit, holder: String?, parallel: Int) {
        val area = files(plan.area)
        require(RoutingAreas.RELEASE.matches(plan.release)) { "Invalid release" }
        val base = releaseUrl(plan.release)
        // The new build is gathered here while the old one still serves the rides; the area itself when there is none to keep.
        var to = area
        val mine = HashSet<PackRef>()
        try {
            // Stopped while it waited for another download: it claims nothing.
            if (!isActive()) throw CancellationException()
            // What is on the phone is looked at again under the lock (#1033): several rides ask for the same packs, one after
            // the other, and the first download may have brought them, or the new build, since this one was planned.
            val replace = replaces(plan)
            val usable = area.installedPacks().isNotEmpty() && area.cells()?.let { ValhallaDataVersion.compatible(it.valhalla, BuildConfig.VALHALLA_VERSION) } == true
            // Planned on a build that is no longer the one on the phone: planned again, never back to the old one.
            if (replace && usable && !plan.wipe) throw IOException("the road data changed")
            val next = nextOf(area)
            if (!replace) next.root.deleteRecursively()
            else if (usable || !otherBuild(next, plan)) {
                to = next
                if (otherBuild(next, plan)) {
                    next.root.deleteRecursively()
                    next.root.mkdirs()
                    damagedPacks[next.root.path] = emptySet()
                    DurableFile(next.manifest).write(plan.cells.toJson())
                }
                // Wanted now: see [dropAbandoned].
                else next.manifest.setLastModified(System.currentTimeMillis())
            }
            val beside = to !== area
            // In one step with the claim on them: no cleanup removes a pack found here before this ride holds it.
            val (packs, ready) = synchronized(packLock) {
                val packs = missing(plan)
                val ready = plan.packs - packs.toSet()
                packs.mapTo(mine) { PackRef(plan.area, it.id) }
                installing += mine
                val refs = ready.map { PackRef(plan.area, it.id) }
                if (refs.isNotEmpty() && !beside) changeLedger { if (holder == null) it.adopt(refs) else it.hold(holder, refs) }
                packs to ready
            }
            checkRoom(packs.sumOf { it.tileBytes })
            if (!beside) closeEngine()
            if (replace && !beside) {
                // Nothing there that this version can use. Only this area's.
                area.installed.delete()
                area.tiles.deleteRecursively()
                area.fuel.deleteRecursively()
                area.packLists.deleteRecursively()
                damagedPacks[area.root.path] = emptySet()
                changeLedger { it.forgetArea(plan.area) }
                area.root.mkdirs()
                DurableFile(area.manifest).write(plan.cells.toJson())
            }
            to.tiles.mkdirs()
            // Bytes of every pack so far, summed for the caller; the packs run at the same time.
            val tally = PackProgress(progress)
            // A fuel list shared by several packs counts once, as in the total of the plan.
            val counted = packs.mapNotNullTo(HashSet()) { it.fuel?.file }
            ready.forEach { p -> tally.finish(p.id, p.bytes + (p.fuel?.takeIf { counted.add(it.file) }?.bytes ?: 0L)) }
            // A block's fuel list serves all its cells (#653): fetched once per download, counted once.
            val fuelFiles = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.FutureTask<ByteArray?>>()
            fun fetchPack(pack: RoutingPack, active: () -> Boolean) {
                // One staging directory per pack: concurrent downloads never share files.
                val packStaging = File(File(to.root, "staging"), pack.id)
                packStaging.deleteRecursively()
                packStaging.mkdirs()
                val digest = MessageDigest.getInstance("SHA-256")
                get((pack.release?.let(::releaseUrl) ?: base) + pack.file).use { raw ->
                    val hashed = DigestInputStream(RouteStream.CountingStream(raw) { n -> synchronized(tally) { tally.update(pack.id, n) } }, digest)
                    // Do not close the zip stream: it would close the source before the hash is complete.
                    val zip = ZipInputStream(hashed)
                    var unpacked = 0L
                    while (true) {
                        if (!active()) throw CancellationException()
                        val entry = zip.nextEntry ?: break
                        if (entry.isDirectory) continue
                        // Only Valhalla tiles: no name can escape the directory.
                        if (!TILE.matches(entry.name)) throw RouteException(RouteError.CHECKSUM, entry.name.take(40))
                        val out = File(packStaging, entry.name)
                        out.parentFile?.mkdirs()
                        // On the storage before the pack counts as installed: the phone may switch off right after (#1031).
                        unpacked += PackDisk.write(out) { RouteStream.copyCapped(zip, it, alreadyWritten = unpacked) }
                    }
                    val buf = ByteArray(1 shl 16)
                    while (hashed.read(buf) >= 0) Unit
                }
                val sha = digest.digest().joinToString("") { "%02x".format(it) }
                if (sha != pack.sha256) throw RouteException(RouteError.CHECKSUM)
                val tiles = packStaging.walkTopDown().filter { it.isFile }.map { it.relativeTo(packStaging).invariantSeparatorsPath }.toList()
                // The tile list and the ledger entry come before the tiles move in: if the app is
                // killed in between, the next cleanup finds a pack fetched by itself that is not
                // installed and removes what was moved (#418), instead of leaving it forever.
                synchronized(packLock) {
                    to.packLists.mkdirs()
                    PackDisk.writeText(File(to.packLists, pack.id + ".txt"), tiles.joinToString("\n"))
                    // Listed but not in the ledger: the rider's own, fetched again because it was damaged. It stays theirs.
                    val own = pack.id in area.listedPacks() && ledger().packs.none { it.area == plan.area && it.id == pack.id }
                    if (holder != null && !own && !beside) changeLedger { it.fetched(plan.area, listOf(pack.id), holder) }
                }
                tiles.forEach { rel ->
                    val target = File(to.tiles, rel)
                    target.parentFile?.mkdirs()
                    target.delete()
                    if (!File(packStaging, rel).renameTo(target)) throw IOException("rename")
                }
                var fuelBytes = 0L
                pack.fuel?.let { fuel ->
                    // A shared list is fetched once, by the first pack that needs it, and counted once.
                    fuelBytes = downloadFuel(to, pack.release?.let(::releaseUrl) ?: base, pack, fuel, fuelFiles, active = active)
                }
                synchronized(packLock) {
                    if (pack.id !in to.listedPacks()) PackDisk.writeText(to.installed, pack.id + "\n", append = true)
                    damagedPacks.computeIfPresent(to.root.path) { _, ids -> ids - pack.id }
                    // Asked for by the rider: theirs now, even if an earlier automatic try left it listed.
                    if (holder == null && !beside) changeLedger { it.adopt(listOf(PackRef(plan.area, pack.id))) }
                }
                synchronized(tally) { tally.finish(pack.id, pack.bytes + fuelBytes) }
                packStaging.deleteRecursively()
            }
            // Space is checked again before each unpack: other downloads may have used it meanwhile,
            // and so may the packs being unpacked at the same time, which are reserved here. What is written is
            // the unpacked size (tileBytes), not the zip: counting the zip let a long ride start packs a full phone could not hold.
            fun fetch(pack: RoutingPack, active: () -> Boolean) {
                synchronized(reservedBytes) {
                    checkRoom(reservedBytes.get() + pack.tileBytes)
                    reservedBytes.addAndGet(pack.tileBytes)
                }
                try {
                    fetchPack(pack, active)
                } finally {
                    reservedBytes.addAndGet(-pack.tileBytes)
                }
            }
            val width = minOf(parallel, packs.size)
            if (width <= 1) {
                for (pack in packs) fetch(pack, isActive)
            } else {
                // The first failure stops the others and is the one reported; packs left unstarted mean a stop.
                val left = ParallelRun.run(packs, width, isActive, ::fetch)
                if (left > 0) throw CancellationException()
            }
            downloadRoadNotes(to, base, plan.cells)
            plan.cells.places?.let { downloadPlaces(to, base, it) }
            if (beside) putInPlace(area, to, plan, holder)
        } catch (e: IOException) {
            // A full phone (ENOSPC) while unpacking says so, not "network" (#111). The cause tells a
            // pack whose Release is gone (#898, [NotFound]) apart from no signal.
            throw RouteException(StorageFull.downloadError(e, dir.usableSpace), e.javaClass.simpleName, e)
        } finally {
            installing -= mine
            File(to.root, "staging").deleteRecursively()
            // A ride routed while the packs were arriving did not have all of their roads.
            closeEngine()
        }
    }

    /** The new build is all in [next]: it takes the place of the one in use, between one route calculation and the next. */
    @Synchronized
    private fun putInPlace(area: AreaFiles, next: AreaFiles, plan: CellsDownload, holder: String?) {
        closeEngine()
        synchronized(packLock) {
            File(next.root, "staging").deleteRecursively()
            // The closures and the places are never fatal to miss: the old ones do until the next try.
            for ((from, to) in listOf(area.notes to next.notes, area.places to next.places)) {
                if (from.isFile && !to.isFile) runCatching { from.copyTo(to) }.onFailure { to.delete() }
            }
            // First the ledger, as for a single pack: killed in between, the next cleanup puts it right.
            val asked = plan.packs.mapTo(HashSet()) { it.id } - plan.kept
            changeLedger { it.replaced(plan.area, before = area.listedPacks(), now = next.listedPacks(), asked = asked, holder = holder) }
            if (!AreaSwap.swap(area.root)) throw IOException("could not put the new road data in place")
            damagedPacks.remove(next.root.path)
            damagedPacks[area.root.path] = emptySet()
        }
    }

    /** [plan] with the other packs of its areas that a new build would leave behind ([CellsDownload.keeping]). */
    fun keepingOthers(plan: DataDownload): DataDownload = when (plan) {
        is CellsDownload -> files(plan.area).let { plan.keeping(it.listedPacks(), it.cells()?.format) }
        is AreasDownload -> plan.copy(parts = plan.parts.map { part -> keepingOthers(part) as CellsDownload })
        is RegionDownload -> plan
    }

    /** The bytes of [plan] still to fetch: an earlier try may have brought some of a new build already. */
    fun bytesLeft(plan: DataDownload): Long = when (plan) {
        is CellsDownload -> plan.copy(packs = missing(plan)).bytes
        is AreasDownload -> plan.parts.sumOf(::bytesLeft)
        is RegionDownload -> plan.bytes
    }

    /** What was gathered of a new build and then left there: after [NEXT_KEPT_MS] with no other try, its space is given back. */
    private fun dropAbandoned(): Long {
        var freed = 0L
        val limit = System.currentTimeMillis() - NEXT_KEPT_MS
        for (id in areaIds()) {
            val next = nextOf(files(id))
            if (!next.root.exists() || next.manifest.lastModified() > limit || installing.any { it.area == id }) continue
            freed += next.root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
            next.root.deleteRecursively()
        }
        return freed
    }

    /**
     * The fuel stations of one cell (#7), checked like the road packs. Never fatal: without the
     * list the ride still routes, and the ride sheet says the stations are unknown there.
     */
    private fun downloadFuel(
        area: AreaFiles, base: String, pack: RoutingPack, fuel: FuelFile,
        fetched: java.util.concurrent.ConcurrentMap<String, java.util.concurrent.FutureTask<ByteArray?>>,
        build: String? = null, active: () -> Boolean = { true },
    ): Long {
        var counted = 0L
        val fuelDir = area.fuel
        // A list fetched on its own [build] has its own part file: a download of the area may write the same cell.
        val part = File(fuelDir, pack.id + (if (build == null) "" else "." + java.util.UUID.randomUUID()) + ".tsv.part")
        try {
            fuelDir.mkdirs()
            // Several cells of a block read the same file: one download, made outside any lock by
            // the first cell, the others wait for it (null: it failed, not tried again).
            val mine = java.util.concurrent.FutureTask<ByteArray?> {
                val got = try {
                    get(base + fuel.file).use { RouteStream.readCapped(it, MAX_FUEL_BYTES) }
                } catch (e: IOException) {
                    null
                }
                got?.takeIf { RouteStream.sha256Hex(it) == fuel.sha256 }
            }
            val first = fetched.putIfAbsent(fuel.file, mine)
            val task = first ?: mine
            if (first == null) {
                counted = fuel.bytes
                mine.run()
            }
            var got: ByteArray? = null
            while (true) {
                // Waiters stay stoppable: a stopped download does not sit on someone else's fetch, and
                // then goes without the list (it never throws: the pack is verified and must be recorded).
                // The one that fetches runs the task itself and never checks.
                if (first != null && !active()) return counted
                try {
                    got = task.get(1, java.util.concurrent.TimeUnit.SECONDS)
                    break
                } catch (e: java.util.concurrent.TimeoutException) {
                    continue
                } catch (e: java.util.concurrent.ExecutionException) {
                    break
                }
            }
            val bytes = got ?: return counted
            val text = bytes.decodeToString()
            // A shared list holds the cells of its block: this cell's section, as a one-cell list.
            val own = if (fuel.shared) FuelData.section(text, pack.id) ?: return counted else text
            FuelData.parse(own)
            part.writeText(own)
            val target = File(fuelDir, pack.id + ".tsv")
            // The area moved to a new build meanwhile (its lists were wiped): this list is of the old cells.
            if (build != null && area.cells()?.build != build) return counted
            target.delete()
            part.renameTo(target)
        } catch (e: IOException) {
            // Only the station list is missing.
        } catch (e: IllegalArgumentException) {
            // Unknown list format: same as missing.
        } finally {
            part.delete()
        }
        return counted
    }

    /**
     * The fuel stations that may be near [line] (#7), from the lists of the cells of every area
     * on the phone (#14, #912): a ride across areas is covered by the cells of each one, a station
     * held by two areas counts once. A road can run through cells that were never downloaded (a
     * motorway is in the main-road tiles): the list of such a cell is fetched on its own, without
     * its road tiles, when the phone is online and [fetch] allows it (not on a metered network when
     * the rider wants Wi-Fi only); a short stretch with no list is then tolerated.
     * Null when too much of the line has no list: then nothing is said about fuel.
     */
    fun fuelNear(line: List<LatLon>, fetch: Boolean = true): List<FuelStation>? {
        FuelData.stationsAcross(fuelSources(), line)?.let { return it }
        if (!fetch) return null
        // Under the lock only the bookkeeping: the downloads run outside it, one per file, and a
        // second look at the same ride waits for the downloads already going instead of starting them again.
        val waits = synchronized(fuelTried) {
            val now = System.currentTimeMillis()
            val missing = FuelData.missingLists(fuelSources(), line)
            if (missing.isEmpty()) return null
            missing.groupBy { (area, pack) -> area + "/" + pack.fuel!!.file }.mapNotNull { (key, group) ->
                fuelInFlight[key] ?: run {
                    val due = group.filter { (area, pack) ->
                        val last = fuelTried[area + "/" + pack.id]
                        (last == null || now - last >= FUEL_RETRY_MS).also { if (it) fuelTried[area + "/" + pack.id] = now }
                    }
                    if (due.isEmpty()) return@run null
                    val task = java.util.concurrent.FutureTask<Unit> {
                        try { fetchFuel(due) } finally { fuelInFlight.remove(key) }
                    }
                    fuelInFlight[key] = task
                    fuelPool.execute(task)
                    task
                }
            }
        }
        if (waits.isEmpty()) return null
        waits.forEach { runCatching { it.get() } }
        return FuelData.stationsAcross(fuelSources(), line)
    }

    /** Cells whose list was asked for lately, so that an offline phone does not try again at every look. Also the lock that starts the fetches. */
    private val fuelTried = HashMap<String, Long>()

    /** The fuel files being fetched on their own now (area id/file), so that two looks share one download. */
    private val fuelInFlight = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.Future<Unit>>()

    /** Four fuel files at a time, on threads that never keep the app alive. */
    private val fuelPool = java.util.concurrent.Executors.newFixedThreadPool(FUEL_PARALLEL) { r ->
        Thread(r, "fuel-fetch").apply { isDaemon = true }
    }

    private fun fuelSources(): List<FuelData.Source> = localAreas().mapNotNull { local ->
        val cells = local.cells ?: return@mapNotNull null
        val fuelDir = files(local.id).fuel
        // A list fetched on its own belongs to a cell that is not installed: the file is what counts.
        FuelData.Source(cells, local.id) { id -> File(fuelDir, "$id.tsv").takeIf { it.isFile }?.readText() }
    }

    /** Fetches the lists of [wanted] (area id, cells of one file); a failure leaves that cell without a list. */
    private fun fetchFuel(wanted: List<Pair<String, RoutingPack>>) {
        val releases = areas().associate { it.id to it.release }
        // Cells of one block share one file: one download for all of them.
        val fetched = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.FutureTask<ByteArray?>>()
        for ((areaId, pack) in wanted) {
            // A download of the area is writing this cell: it brings the list itself.
            if (PackRef(areaId, pack.id) in installing) continue
            val area = files(areaId)
            val build = area.cells()?.build ?: continue
            val release = pack.release ?: releases[areaId] ?: continue
            if (!RoutingAreas.RELEASE.matches(release)) continue
            downloadFuel(area, releaseUrl(release), pack, pack.fuel!!, fetched, build)
        }
    }

    /**
     * The fuel stations of the installed cells that touch [area] (#403), for the clustered pins
     * on the map. Each cell is read once even when several areas hold it. Null when no list on
     * the phone covers the area: then the map shows only what the tiles carry.
     */
    fun fuelIn(area: FuelMap.Area): List<FuelStation>? {
        val seen = HashSet<String>()
        val out = ArrayList<FuelStation>()
        for (local in localAreas()) {
            val cells = local.cells ?: continue
            val fuelDir = files(local.id).fuel
            for (cell in FuelMap.cellsIn(cells, area)) {
                if (cell.id in seen || cell.id !in local.installed) continue
                val stations = cachedFuel(File(fuelDir, "${cell.id}.tsv")) ?: continue
                seen += cell.id
                out += stations
            }
        }
        return out.takeIf { seen.isNotEmpty() }
    }

    /** Parsed station lists by file, so moving the map does not read and parse them again. */
    private val fuelCache = object : LinkedHashMap<String, Pair<Long, List<FuelStation>>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, List<FuelStation>>>?) = size > FUEL_CACHE_CELLS
    }

    private fun cachedFuel(file: File): List<FuelStation>? {
        if (!file.isFile) return null
        val stamp = file.lastModified()
        synchronized(fuelCache) { fuelCache[file.path]?.takeIf { it.first == stamp }?.let { return it.second } }
        val stations = runCatching { FuelData.parse(file.readText()) }.getOrNull() ?: return null
        synchronized(fuelCache) { fuelCache[file.path] = stamp to stations }
        return stations
    }

    /**
     * Closures and speed cameras (#13) of one area, from its Release ([base]), checked with the
     * manifest's SHA-256: a manifest that lists none gets no road notes. Never
     * fatal: without it the ride routes the same and nothing is said about closures or cameras.
     */
    private fun downloadRoadNotes(area: AreaFiles, base: String, cells: RoutingCells?) {
        notesTried += area.id
        val part = File(area.root, RoadNotes.FILE + ".part")
        try {
            area.root.mkdirs()
            // No checksum in the manifest, no file: an unverified download is never installed.
            val listed = cells?.roadNotes ?: return
            val bytes = get(base + listed.file).use { RouteStream.readCapped(it, RoadNotes.MAX_BYTES) }
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            if (!listed.accepts(bytes.size.toLong(), sha)) return
            RoadNotes.parse(bytes.decodeToString())
            part.writeBytes(bytes)
            area.notes.delete()
            part.renameTo(area.notes)
        } catch (e: IOException) {
            // Not published for this area, or no network: the old file (if any) stays.
        } catch (e: IllegalArgumentException) {
            // Unknown format: same as missing.
        } catch (e: kotlinx.serialization.SerializationException) {
            // Not JSON.
        } finally {
            part.delete()
        }
    }

    /**
     * The closures and cameras of every area on the phone (#13), merged (areas overlap: each road
     * or camera once); null when no area has the file. With [fetch], each area's file is
     * downloaded once per app run when it is missing or older than that area's road data (cells
     * downloaded before #13).
     */
    fun roadNotes(fetch: Boolean): RoadNotes? {
        val releases = areas().associate { it.id to it.release }
        val all = localAreas().mapNotNull { local ->
            val area = files(local.id)
            val cells = local.cells
            val release = releases[local.id] ?: if (local.id == RoutingAreas.ITALY) RoutingAreas.ITALY_RELEASE else null
            if (fetch && cells != null && release != null && RoutingAreas.RELEASE.matches(release) && local.id !in notesTried &&
                (!area.notes.isFile || readNotes(area)?.osmDate != cells.osmDate)
            ) downloadRoadNotes(area, releaseUrl(release), cells)
            readNotes(area)
        }
        if (all.isEmpty()) return null
        if (all.size == 1) return all.single()
        return RoadNotes(
            osmDate = all.first().osmDate,
            closures = all.flatMap { it.closures }.distinctBy { it.id },
            cameras = all.flatMap { it.cameras }.distinctBy { it.id },
            ztl = all.mapNotNull { it.ztl }.takeIf { it.isNotEmpty() }?.flatten()?.distinctBy { it.id },
            averageSpeed = all.mapNotNull { it.averageSpeed }.takeIf { it.isNotEmpty() }?.flatten()?.distinctBy { it.id },
            lez = all.mapNotNull { it.lez }.takeIf { it.isNotEmpty() }?.flatten()?.distinctBy { it.id },
        )
    }

    /**
     * The place index of one area (#90), checked with the SHA-256 of the manifest. Never fatal:
     * without it the search says the area has no offline places and offers the online search.
     * False when the network gave no answer: worth another try.
     */
    private fun downloadPlaces(area: AreaFiles, base: String, listed: PlaceIndexFile): Boolean {
        val part = File(area.root, PlaceIndex.FILE + ".part")
        try {
            area.root.mkdirs()
            val bytes = get(base + listed.file).use { RouteStream.readCapped(it, PlaceIndex.MAX_BYTES) }
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            if (!listed.accepts(bytes.size.toLong(), sha)) return true
            val first = GZIPInputStream(bytes.inputStream()).bufferedReader().use { it.readLine() }
            if (!PlaceIndex.readable(first)) return true
            // A road data download may fetch the same list at the same time.
            synchronized(placesTried) {
                part.writeBytes(bytes)
                part.renameTo(area.places)
            }
        } catch (e: NotFound) {
            // Not published for this area: the old file (if any) stays.
        } catch (e: IOException) {
            return false
        } finally {
            part.delete()
        }
        return true
    }

    /**
     * The world place index (#90): downloaded when the phone has none or the published one changed
     * (world.json names its size and SHA-256), never fatal: without it, or
     * with a file that does not match, the old copy (if any) stays. False when the network gave no answer.
     */
    private fun downloadWorldPlaces(): Boolean {
        try {
            val listed = PlaceIndexFile.world(get(PlaceIndex.WORLD_URL + PlaceIndex.WORLD_MANIFEST).use { RouteStream.readCapped(it, MAX_INDEX_BYTES) }.decodeToString()) ?: return true
            if (worldPlaces.isFile && runCatching { worldSha.readText().trim() }.getOrNull() == listed.sha256) return true
            val bytes = get(PlaceIndex.WORLD_URL + listed.file).use { RouteStream.readCapped(it, PlaceIndex.WORLD_MAX_BYTES) }
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            if (!listed.accepts(bytes.size.toLong(), sha)) return true
            if (!PlaceIndex.readable(GZIPInputStream(bytes.inputStream()).bufferedReader().use { it.readLine() })) return true
            val part = File(dir, PlaceIndex.WORLD_FILE + ".part")
            try {
                part.writeBytes(bytes)
                if (part.renameTo(worldPlaces)) worldSha.writeText(sha)
            } finally {
                part.delete()
            }
        } catch (e: NotFound) {
            // Not published yet: the old copy (if any) stays.
        } catch (e: IOException) {
            return false
        }
        return true
    }

    /** A look for place lists is going on: never two at a time. */
    private val placesRefreshing = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Starts fetching, in the background, the place indexes the phone does not have and a newer world file (#90): once
     * per app run each, the world file again after 10 minutes; without an answer from the network, again after a few
     * seconds. Called when the planning opens and at every search, so nothing waits for it.
     */
    fun refreshPlaces() {
        val now = System.currentTimeMillis()
        val world = now >= worldNextTry
        val releases = areas().associate { it.id to it.release }
        val missing = if (now < placesNextTry) emptyList() else localAreas().mapNotNull { local ->
            val release = releases[local.id] ?: if (local.id == RoutingAreas.ITALY) RoutingAreas.ITALY_RELEASE else null
            if (files(local.id).places.isFile || local.id in placesTried || release == null || !RoutingAreas.RELEASE.matches(release)) null
            else local to releaseUrl(release)
        }
        if (!world && missing.isEmpty() || !placesRefreshing.compareAndSet(false, true)) return
        kotlin.concurrent.thread(isDaemon = true, name = "places") {
            try {
                if (world) worldNextTry = System.currentTimeMillis() + if (downloadWorldPlaces()) WORLD_RETRY_MS else NO_ANSWER_RETRY_MS
                for ((local, base) in missing) {
                    val answered = try {
                        // The local manifest may predate #90: the published one says where the index is.
                        val listed = local.cells?.places ?: manifest(base).places
                        listed == null || downloadPlaces(files(local.id), base, listed)
                    } catch (e: NotFound) {
                        true
                    } catch (e: IOException) {
                        false
                    } catch (e: IllegalArgumentException) {
                        true // a manifest this version cannot read
                    }
                    if (answered) placesTried += local.id else placesNextTry = System.currentTimeMillis() + NO_ANSWER_RETRY_MS
                }
            } catch (e: Exception) {
                // Never fatal: the lists on the phone stay.
            } finally {
                placesRefreshing.set(false)
            }
        }
    }

    /**
     * Places named like [query] in the place index of every area on the phone and then in the
     * world file (#90), offline, nearest to [near] first among equal matches. With [fetch] missing lists are
     * looked for meanwhile ([refreshPlaces]); they are waited for only on a phone with no world file yet, for a
     * moment when the areas know the place and longer when they do not. [isActive]: false when the rider typed on.
     */
    fun searchPlaces(query: String, near: LatLon?, fetch: Boolean, isActive: () -> Boolean = { true }): OfflinePlaces {
        if (fetch) refreshPlaces()
        val local = placesIn(localAreas().map { files(it.id).places }, query, near, isActive)
        if (fetch && !worldPlaces.isFile) {
            val until = System.currentTimeMillis() + if (local.any { it.isNotEmpty() }) SHORT_WAIT_MS else LONG_WAIT_MS
            while (placesRefreshing.get() && !worldPlaces.isFile && System.currentTimeMillis() < until) {
                if (!isActive()) throw CancellationException("search cancelled")
                Thread.sleep(100)
            }
        }
        val all = local + placesIn(listOf(worldPlaces), query, near, isActive)
        return OfflinePlaces(PlaceIndex.merge(all).map { it.toResult() }, indexed = all.isNotEmpty())
    }

    /** What each of [files] that is there and can be read has for [query]. */
    private fun placesIn(files: List<File>, query: String, near: LatLon?, isActive: () -> Boolean): List<List<PlaceIndex.Hit>> =
        files.filter { it.isFile }.mapNotNull { file ->
            try {
                GZIPInputStream(file.inputStream(), 1 shl 16).bufferedReader().useLines { lines ->
                    var n = 0
                    // The rider typed on: this search is no longer wanted.
                    PlaceIndex.search(lines.onEach { if (n++ % 4096 == 0 && !isActive()) throw CancellationException("search cancelled") }, query, near)
                }
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                null // a format this version cannot read: as if there were none
            }
        }

    /**
     * The town next to each of [points] (#612), offline from the place indexes already on the
     * phone; never downloads. Null where there is no index or no place near.
     */
    fun placesNear(points: List<LatLon>): List<String?> {
        val best = MutableList<Pair<Double, String>?>(points.size) { null }
        for (local in localAreas()) {
            val file = files(local.id).places
            if (!file.isFile) continue
            try {
                GZIPInputStream(file.inputStream(), 1 shl 16).bufferedReader().useLines { PlaceIndex.nearest(it, points, best) }
            } catch (e: IOException) {
                continue
            } catch (e: IllegalArgumentException) {
                continue
            }
        }
        return best.map { it?.second }
    }

    /**
     * The towns near the road of [ride] (#820), offline from the place indexes already on the
     * phone (the areas, then the world file); never downloads. Empty where there is no index.
     */
    fun townsAlong(ride: Ride): List<Town> {
        val files = localAreas().map { files(it.id).places }.filter { it.isFile } + listOf(worldPlaces).filter { it.isFile }
        val found = files.map { file ->
            try {
                GZIPInputStream(file.inputStream(), 1 shl 16).bufferedReader().useLines { DayTowns.scan(it, ride) }
            } catch (e: IOException) {
                emptyList()
            } catch (e: IllegalArgumentException) {
                emptyList()
            }
        }
        return DayTowns.combine(found)
    }

    private fun readNotes(area: AreaFiles): RoadNotes? {
        val file = area.notes
        if (!file.isFile) return null
        val stamp = file.lastModified()
        notesCache[area.id]?.let { (at, notes) -> if (at == stamp) return notes }
        return runCatching { RoadNotes.parse(file.readText()) }.getOrNull()?.also { notesCache[area.id] = stamp to it }
    }

    /** Whole regions already downloaded and verified (before #45). */
    fun installed(): List<RoutingRegion> =
        dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            runCatching { RoutingRegion.fromJson(f.readText()) }.getOrNull()?.takeIf {
                tar(it).isFile && ValhallaDataVersion.compatible(it.valhalla, BuildConfig.VALHALLA_VERSION)
            }
        }

    /** The list of published regions; empty if none is published yet. */
    fun published(): List<RoutingRegion> = try {
        RoutingRegion.parseManifest(get(BuildConfig.ROUTING_DATA_URL + "regions.json").use { RouteStream.readCapped(it, MAX_INDEX_BYTES) }.decodeToString())
            .filter { ValhallaDataVersion.compatible(it.valhalla, BuildConfig.VALHALLA_VERSION) }
    } catch (e: NotFound) {
        emptyList()
    } catch (e: IOException) {
        throw RouteException(RouteError.NETWORK, e.javaClass.simpleName)
    }

    /**
     * Downloads the region: decompresses while downloading (no double copy on the phone) and checks
     * the SHA-256 of the published file. If anything goes wrong nothing half-done is left.
     */
    fun download(region: RoutingRegion, isActive: () -> Boolean, progress: (Long) -> Unit) {
        checkRoom(region.tarBytes)
        val part = File(dir, region.id + ".tar.part")
        try {
            get(BuildConfig.ROUTING_DATA_URL + region.file).use { raw ->
                RouteStream.unpackVerified(raw, part, region.sha256, isActive, progress)
            }
            closeEngine()
            tar(region).delete()
            if (!part.renameTo(tar(region))) throw IOException("rename")
            File(dir, region.id + ".json").writeText(region.toJson())
        } catch (e: IOException) {
            // A full phone (ENOSPC) while unpacking says so, not "network" (#111).
            throw RouteException(StorageFull.downloadError(e, dir.usableSpace), e.javaClass.simpleName)
        } finally {
            part.delete()
        }
    }

    /** "Turn left onto SP3.": a turn no engine describes, as at a point ridden through where the area changes (#1038). */
    fun turnText(sign: TurnSign, street: String?): String {
        val turn = app.getString(
            when (sign) {
                TurnSign.SLIGHT_RIGHT -> R.string.turn_slight_right
                TurnSign.RIGHT -> R.string.turn_right
                TurnSign.SHARP_RIGHT -> R.string.turn_sharp_right
                TurnSign.SLIGHT_LEFT -> R.string.turn_slight_left
                TurnSign.LEFT -> R.string.turn_left
                TurnSign.SHARP_LEFT -> R.string.turn_sharp_left
                TurnSign.UTURN_LEFT, TurnSign.UTURN_RIGHT -> R.string.turn_back
                else -> R.string.turn_straight
            },
        )
        return if (street == null) "$turn." else app.getString(R.string.turn_onto, turn, street)
    }

    /**
     * Real road between the ride's stops, using the grid cells or a whole region.
     * [instructions]: also the turn instructions (#5), in the app language.
     * [startHeading]: direction of travel at the start, when re-routing on the move.
     */
    fun route(
        ride: Ride,
        data: RoutingData,
        options: RouteOptions,
        instructions: Boolean = true,
        startHeading: Double? = null,
        alternatives: Boolean = false,
        priority: RoutePriority = RoutePriority.PLANNING,
        cancelled: () -> Boolean = { false },
        /** Told the road found so far, each time another leg is ready (#989). */
        onRoad: ((List<List<LatLon>>) -> Unit)? = null,
        /** The road ridden so far, for a road computed again on the way: it knows where to change area (#1044). */
        like: List<LatLon> = emptyList(),
    ): ValhallaRoute.Result {
        // A planning computation steps aside for a waiting reroute and starts again after it:
        // same result, only later. The engine itself cannot be interrupted, so cancellation and
        // preemption are checked between its calls (legs, windows, alternatives, road walks).
        while (true) {
            try {
                return gate.run(priority, cancelled) {
                    synchronized(this) { engines.prepare(dataIds(data)); routeOnce(ride, data, options, instructions, startHeading, alternatives, priority, cancelled, soFar = onRoad?.let(::RoadSoFar), like = like) }
                }
            } catch (_: RoutePreempted) {
                Thread.yield()
            }
        }
    }

    /**
     * Debug builds only (#937): which engine call failed on a long ride, where, and with which
     * error code, coordinates rounded to 2 decimals (about 1 km).
     */
    private fun logLegFailure(data: RoutingData, stops: List<Stop>, message: String) {
        if (!BuildConfig.DEBUG) return
        val area = (data as? RoutingData.Cells)?.area ?: data.dataId
        val packs = (data as? RoutingData.Cells)?.let { runCatching { files(it.area).installedPacks().size }.getOrNull() }
        val points = stops.joinToString(" -> ") { java.lang.String.format(java.util.Locale.ROOT, "%.2f,%.2f", it.point.lat, it.point.lon) }
        android.util.Log.w("RouteLeg", "engine call failed: area=$area installedPacks=$packs stops=$points error=${message.take(120)}")
    }

    /** Debug builds only (#937): the trial leg about to be routed, junctions rounded to 2 decimals. */
    private fun logLeg(index: Int, leg: AreaLeg, data: RoutingData) {
        if (!BuildConfig.DEBUG) return
        fun p(l: LatLon?) = l?.let { java.lang.String.format(java.util.Locale.ROOT, "%.2f,%.2f", it.lat, it.lon) } ?: "-"
        android.util.Log.i("RouteLeg", "trial leg $index area=${leg.area} data=${data.dataId} before=${p(leg.before)} after=${p(leg.after)}")
    }

    /** Between two engine calls: stop for a cancelled job, step aside for a navigation reroute. */
    private fun checkpoint(priority: RoutePriority, cancelled: () -> Boolean) {
        if (cancelled()) throw CancellationException("route cancelled")
        if (priority == RoutePriority.PLANNING && gate.navigationIsWaiting) throw RoutePreempted()
    }

    private val gate = RouteGate()

    private fun routeOnce(
        ride: Ride,
        data: RoutingData,
        options: RouteOptions,
        instructions: Boolean,
        startHeading: Double?,
        alternatives: Boolean,
        priority: RoutePriority,
        cancelled: () -> Boolean,
        trial: Boolean = false,
        soFar: RoadSoFar? = null,
        like: List<LatLon> = emptyList(),
    ): ValhallaRoute.Result {
        checkpoint(priority, cancelled)
        if (data is RoutingData.Across) {
            // Each leg with its own area's engine; the hidden junctions are stops only for the engine.
            // A junction the engine cannot put on a road is moved (#913): see AcrossRoute. The search
            // uses cheap trial routings (the shape and the ferries); the legs are then finished.
            val legs = data.parts.map { it.leg }
            val hints = junctionHints.toMap()
            // With other local roads on the phone another place may be better: the packs count, not only the build.
            val ids = data.parts.map { part -> part.data.dataId + (part.data as? RoutingData.Cells)?.let { files(it.area).installedPacks().sorted() } }
            // What the roads avoid counts, not only the preferences, and the closures of the day: they can change where to pass.
            val asked = "$options ${ride.avoid.map { it.area }} ${ride.date.takeIf { options.byRideDate }}"
            val settled = junctions.settled(legs, ride.stops, ids, asked)
            val firstChoice = legs.mapIndexed { k, l -> l.after?.let { settled[k] ?: hints[it] ?: it } }
            val open = data.parts.map { engineFor(it.data) }
            fun inArea(leg: AreaLeg) = ride.copy(stops = leg.stops(ride.stops))
            // The areas at the same time, each with its engine (#989), every one from the junction itself: what the search asks first is then ready.
            together(legs.indices.sortedByDescending { straightKm(inArea(legs[it]).stops) }, priority, cancelled) { index ->
                val leg = legs[index].copy(before = firstChoice.getOrNull(index - 1), after = firstChoice[index])
                ahead(inArea(leg), data.parts[index].data, open[index], options, startHeading.takeIf { index == 0 }, priority, cancelled, soFar, index)
            }
            fun look(index: Int, leg: AreaLeg, soFar: RoadSoFar?): ValhallaRoute.Result {
                logLeg(index, leg, data.parts[index].data)
                return inOneArea(
                    inArea(leg), data.parts[index].data, open[index], options, true, startHeading.takeIf { index == 0 }, false, priority, cancelled,
                    trial = true, soFar = soFar, area = index, junction = firstChoice.getOrNull(index - 1),
                )
            }
            // Then each junction goes where the road would pass anyway (#1044), but not one kept from a search that did this.
            val riding = priority == RoutePriority.NAVIGATION
            // On the way there is no time for many other places.
            val others = if (riding) OTHERS_RIDING else AcrossRoute.MAX_OTHERS
            val searched = AcrossRoute.route(legs, areas(), hints, settled = settled, others = others) { index, leg -> look(index, leg, soFar) }
            val good = legs.indices.filterTo(HashSet()) { k -> settled[k]?.let { it == searched.legs[k].after } == true }
            val fast = options.mode == RidingMode.FAST && !options.avoidHighways && !options.noMotorways
            val across = JunctionRoad.improve(
                searched, areas(), good,
                // On the way the place where the road ridden so far changes area is tried first.
                quick = riding,
                points = ride.stops.map { it.point },
                places = { a, b, from, to ->
                    if (riding) listOfNotNull(JunctionRoad.on(like, a, b, from, to))
                    else if (fast && !options.avoidTolls) BorderGates.between(a, b, from, to) else emptyList()
                },
                together = { all, work -> together(all, priority, cancelled, work) },
                // Not drawn on the map: most are given up.
                routeLeg = { index, leg -> look(index, leg, null) },
            )
            if (junctionHints.size > 500) junctionHints.clear()
            legs.forEach { l -> l.after?.let { junctionHints.remove(it) } }
            junctionHints.putAll(across.moved)
            // A quick look, or one the engine failed in, is not one to keep.
            if (!riding && across.complete) junctions.keep(legs, ride.stops, ids, asked, across.legs)
            val done = java.util.concurrent.atomic.AtomicReferenceArray<ValhallaRoute.Result>(legs.size)
            together(legs.indices.sortedByDescending { across.parts[it].km }, priority, cancelled) { index ->
                val found = across.parts[index]
                val part = data.parts[index].data
                done[index] = if (fast) {
                    inOneArea(inArea(across.legs[index]), part, open[index], options, instructions, startHeading.takeIf { index == 0 }, false, priority, cancelled)
                } else {
                    // The trial is the default routing, still in [legCache]; only a leg taken from another time of the day is routed again.
                    val road = try {
                        inOneArea(inArea(across.legs[index]), part, open[index], options, true, startHeading.takeIf { index == 0 }, false, priority, cancelled, walk = false)
                    } catch (e: RouteException) {
                        found
                    }
                    if (instructions) walked(road, part, open[index], options, priority, cancelled) else road.copy(maneuvers = emptyList())
                }
            }
            return CrossArea.join(legs.indices.map { done[it] }, across.legs, ride.stops, ::turnText)
        }
        return inOneArea(ride, data, engineFor(data), options, instructions, startHeading, alternatives, priority, cancelled, trial, soFar)
    }

    private fun straightKm(stops: List<Stop>): Double = stops.zipWithNext { a, b -> io.github.nanunic9379.rideplan.ride.distanceKm(a.point, b.point) }.sum()

    /**
     * Runs [work] for each of the areas [indices], a few at the same time: every area has its own engine and an engine
     * does one thing at a time. The caller has the lock of the engines. The first failure is thrown when all have stopped.
     */
    private fun together(indices: List<Int>, priority: RoutePriority, cancelled: () -> Boolean, work: (Int) -> Unit) {
        val width = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, MAX_TOGETHER)
        val left = ParallelRun.run(indices, width, isActive = { !cancelled() }) { index, _ -> work(index) }
        checkpoint(priority, cancelled)
        // No longer cancelled, but it was for a moment: some areas were never started.
        if (left > 0) throw CancellationException("route cancelled")
    }

    private fun eachTogether(all: List<() -> Unit>) {
        if (all.size < 2) all.forEach { it() } else ParallelRun.run(all, MAX_TOGETHER, isActive = { true }) { one, _ -> one() }
    }

    /** How many answers of a walk may be in memory at once, whatever the areas and the alternatives being walked. */
    private val readers = java.util.concurrent.Semaphore((Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, MAX_TOGETHER))

    /** The answers of one walk are read at the same time: the engine gives them one by one, faster than they are read. */
    private fun readTogether(pieces: List<() -> Unit>) = eachTogether(pieces.map { piece ->
        {
            readers.acquire()
            try { piece() } finally { readers.release() }
        }
    })

    /** Routes the legs of [ride] in one area for the search that follows, which finds them in [legCache]. One that cannot be routed is left to it. */
    private fun ahead(
        ride: Ride,
        data: RoutingData,
        valhalla: Valhalla,
        options: RouteOptions,
        startHeading: Double?,
        priority: RoutePriority,
        cancelled: () -> Boolean,
        soFar: RoadSoFar?,
        area: Int,
    ) {
        val legs = StopLegs.of(ride.stops)
        var ridden = 0.0
        for (i in legs.indices) {
            try {
                val road = leg(ride, legs, i, ridden, data, valhalla, options, true, startHeading, false, priority, cancelled, trial = true, junction = null)
                ridden += road.seconds
                synchronized(legCache) { soFar?.found(area, i, road.shape) }
            } catch (e: RouteException) {
                // By the day of the ride the next legs leave at a time that is not known now.
                if (ride.date != null && options.byRideDate) return
            }
        }
    }

    /** The leg [i] of [legs] of [ride], which leaves after [ridden] seconds: found before, or from the engine. */
    private fun leg(
        ride: Ride,
        legs: List<IntRange>,
        i: Int,
        ridden: Double,
        data: RoutingData,
        valhalla: Valhalla,
        options: RouteOptions,
        instructions: Boolean,
        startHeading: Double?,
        alternatives: Boolean,
        priority: RoutePriority,
        cancelled: () -> Boolean,
        trial: Boolean,
        junction: LatLon?,
    ): ValhallaRoute.Result {
        val language = if (instructions) ValhallaRoute.language(app.resources.configuration.locales[0].toLanguageTag()) else null
        val stops = ride.stops.subList(legs[i].first, legs[i].last + 1)
        val key = LegKey(
            data.dataId, stops.map { it.point }, stops.map { it.kind }, options, language, ride.avoid.map { it.area },
            day = ride.date.takeIf { options.byRideDate },
            minutesOn = if (ride.date != null && options.byRideDate) StopLegs.minutesOn(ridden) else 0,
            heading = startHeading.takeIf { i == 0 },
            alternatives = alternatives && instructions && ride.stops.size == 2,
            fastest = if (!trial && FastestRoute.applies(stops, options)) legs.size else 0,
        )
        synchronized(legCache) {
            legCache.get(key)?.let { return it }
            // While a junction is looked for the legs far from it leave a little earlier or later: not worth another road.
            if (trial && key.day != null) for (step in 1..StopLegs.NEAR_STEPS) for (minutes in listOf(key.minutesOn - step * StopLegs.STEP_MIN, key.minutesOn + step * StopLegs.STEP_MIN)) {
                legCache.get(key.copy(minutesOn = minutes))?.let { return it }
            }
            // Routed from the junction itself, before it was known where the area before ends: the same road when it starts right there.
            if (i == 0 && junction != null) legCache.get(key.copy(points = listOf(junction) + key.points.drop(1)))
                ?.takeIf { StopLegs.startsAt(it, key.points.first()) }
                ?.let { legCache.put(key, it); return it }
        }
        val road = routeLeg(key, stops, ride, valhalla, data, priority, cancelled)
        synchronized(legCache) { legCache.put(key, road) }
        return road
    }

    /** The road of [ride] in the one area of [data], leg by leg. [junction]: see [leg]. */
    private fun inOneArea(
        ride: Ride,
        data: RoutingData,
        valhalla: Valhalla,
        options: RouteOptions,
        instructions: Boolean,
        startHeading: Double?,
        alternatives: Boolean,
        priority: RoutePriority,
        cancelled: () -> Boolean,
        trial: Boolean = false,
        soFar: RoadSoFar? = null,
        /** Which of the areas the ride crosses this is, for [soFar]. */
        area: Int = 0,
        junction: LatLon? = null,
        /** Also the limits, surfaces and tolls. */
        walk: Boolean = instructions && !trial,
    ): ValhallaRoute.Result {
        checkpoint(priority, cancelled)
        val legs = StopLegs.of(ride.stops)
        // Each area leaves at the time of the start: a ride across areas takes days, and nobody rides through the night.
        var ridden = 0.0
        val parts = legs.indices.map { i ->
            val road = leg(ride, legs, i, ridden, data, valhalla, options, instructions, startHeading, alternatives, priority, cancelled, trial, junction)
            ridden += road.seconds
            synchronized(legCache) { soFar?.found(area, i, road.shape) }
            road
        }
        val road = StopLegs.join(parts, legs)
        // Speed limits (#31): only for the route that is ridden. Any failure only leaves the limits out: the route itself is fine.
        return if (!walk) road else walked(road, data, valhalla, options, priority, cancelled)
    }

    /**
     * [road], in the one area of [data], with the limits, surfaces, tolls and bans of the roads it follows. Walked whole,
     * not leg by leg: a stop on a banned road, or two stops a few metres apart, must not hide anything (#989).
     */
    private fun walked(road: ValhallaRoute.Result, data: RoutingData, valhalla: Valhalla, options: RouteOptions, priority: RoutePriority, cancelled: () -> Boolean): ValhallaRoute.Result {
        val key = WalkKey(data.dataId, options, road)
        // A walk that failed is tried again the next time.
        return synchronized(walkCache) { walkCache.get(key) }
            ?: withRoads(road, valhalla, options, priority, cancelled).also { if (it.roadsWalked) synchronized(walkCache) { walkCache.put(key, it) } }
    }

    /** The legs routed before, for the next computation of a ride that has them too (#989). */
    private val legCache = RoadCache<LegKey>()

    /** The roads walked before, one per area, for the same. */
    private val walkCache = RoadCache<WalkKey>()

    /** The road of one leg of [ride], from the engine. */
    private fun routeLeg(
        key: LegKey,
        legStops: List<Stop>,
        ride: Ride,
        valhalla: Valhalla,
        data: RoutingData,
        priority: RoutePriority,
        cancelled: () -> Boolean,
    ): ValhallaRoute.Result {
        val options = key.options
        val language = key.language
        // More stops than the engine takes in one request (#631): routed window by window.
        return try { StopWindows.compute(legStops) { windowStops, isFirst -> LongRoute.compute(
            stops = windowStops,
            isDistanceLimit = { error ->
                error is ValhallaException && Regex("""code=154\b""").containsMatchIn(error.message.orEmpty())
            },
            startHeading = key.heading.takeIf { isFirst },
            isUnplaceable = { it is RouteException && it.error == RouteError.NO_ROUTE },
        ) { stops, heading ->
            val withAlternatives = key.alternatives && stops.size == 2
            fun leg(highwayBias: Double?): ValhallaRoute.Result {
                checkpoint(priority, cancelled)
                val response = try {
                    // A ride may come back through an area: its engine does one thing at a time.
                    synchronized(valhalla) { valhalla.routeRaw(
                        ValhallaRoute.request(
                            stops, options, language, heading, ride.avoid.map { it.area },
                            alternatives = if (withAlternatives) 2 else 0,
                            highwayBias = highwayBias,
                            day = ride.date,
                            minutesOn = key.minutesOn,
                        ),
                    ) }
                } catch (e: ValhallaException) {
                    // 44x: no route; 17x: stop far from any road or in an unconnected area.
                    val message = e.message.orEmpty()
                    logLegFailure(data, stops, message)
                    if (Regex("""code=(44\d|17\d)""").containsMatchIn(message)) {
                        throw RouteException(RouteError.NO_ROUTE, message)
                    }
                    throw e
                }
                return try {
                    ValhallaRoute.parse(response)
                } catch (e: Exception) {
                    throw RouteException(RouteError.ENGINE, e.javaClass.simpleName)
                }
            }
            val default = leg(null)
            if (key.fastest == 0) return@compute default
            // Fast mode (#30): the quickest by estimated time, not by the engine's cost.
            val extra = FastestRoute.EXTRA_BIASES.mapNotNull { bias ->
                try { leg(bias) } catch (e: CancellationException) { throw e } catch (e: RoutePreempted) { throw e } catch (e: Exception) { null }
            }
            FastestRoute.pick(listOf(default) + extra, withAlternatives, tieS = FastestRoute.TIE_S / key.fastest)
        } } } catch (e: ValhallaException) {
            throw RouteException(RouteError.ENGINE, e.message.orEmpty().take(120))
        }
    }

    /** [result] with the speed limits, surfaces, tolls and motorroads of the roads it follows (#31, #9, #77); also for its alternatives. */
    private fun withRoads(
        result: ValhallaRoute.Result,
        valhalla: Valhalla,
        options: RouteOptions,
        priority: RoutePriority,
        cancelled: () -> Boolean,
    ): ValhallaRoute.Result {
        // The same walk also gives the unpaved stretches (#9). The road and its alternatives at the same time (#989).
        val all = listOf(result) + result.alternatives
        val walks = java.util.concurrent.atomic.AtomicReferenceArray<RoadAttributes>(all.size)
        // A walk takes any failure for a piece without data: a stop is kept here, or the missing piece would be cached as if complete.
        val stopped = java.util.concurrent.atomic.AtomicReference<RuntimeException>()
        fun ask(request: String): String {
            stopped.get()?.let { throw it }
            try { checkpoint(priority, cancelled) } catch (e: RuntimeException) { stopped.compareAndSet(null, e); throw e }
            return synchronized(valhalla) { valhalla.traceAttributesRaw(request) }
        }
        eachTogether(all.indices.map { i ->
            {
                walks[i] = try {
                    ValhallaRoadAttributes.compute(all[i].shape, bans = options.noMotorways, ::readTogether) { ask(it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RoutePreempted) {
                    throw e
                } catch (e: Exception) {
                    RoadAttributes.NONE
                }
            }
        })
        val roads = walks[0]
        // The road walks swallow their own failures (they split and retry): look again here.
        stopped.get()?.let { throw it }
        checkpoint(priority, cancelled)
        // Under 150 cc (#77): motorroads the motorcycle costing cannot ban, found on the road
        // computed. A failure only leaves the warning out.
        fun motorroads(shape: List<LatLon>, attributes: RoadAttributes): List<BanStretch> =
            if (!options.noMotorways) emptyList()
            else runCatching { ValhallaMotorroads.check(shape, attributes.roads) { ask(it) } }
                .recoverCatching { if (it is CancellationException || it is RoutePreempted) throw it else emptyList() }.getOrThrow()
        val alternatives = result.alternatives.mapIndexed { i, alternative ->
            val altRoads = walks[i + 1]
            alternative.copy(
                speedLimits = altRoads.speedLimits,
                surfaces = altRoads.surfaces,
                motorroads = motorroads(alternative.shape, altRoads),
                tolls = altRoads.tolls,
                roadsWalked = altRoads.walked,
            )
        }
        val walked = result.copy(
            speedLimits = roads.speedLimits,
            surfaces = roads.surfaces,
            motorroads = motorroads(result.shape, roads),
            tolls = roads.tolls,
            roadsWalked = roads.walked,
            alternatives = alternatives,
        )
        stopped.get()?.let { throw it }
        return walked
    }

    /** Roads closed to motorcycles, or motorways under 150 cc, on a track drawn as it is (#9). */
    fun checkTrack(track: List<LatLon>, data: RoutingData, noMotorways: Boolean, cancelled: () -> Boolean = { false }): TrackBans? =
        gate.run(RoutePriority.PLANNING, cancelled) {
            synchronized(this) {
                engines.prepare(dataIds(data))
                val valhalla = engineFor(data)
                ValhallaTrackCheck.check(track, noMotorways) {
                    if (cancelled()) throw CancellationException("track check cancelled")
                    valhalla.traceAttributesRaw(it)
                }
            }
        }

    private fun engineFor(data: RoutingData): Valhalla {
        require(ValhallaDataVersion.compatible(data.valhalla, BuildConfig.VALHALLA_VERSION)) {
            "incompatible Valhalla data version ${data.valhalla}"
        }
        markUsed(data)
        return engines.get(data.dataId) { cacheBytes -> openEngine(data, cacheBytes) }
    }

    private fun openEngine(data: RoutingData, cacheBytes: Int): Valhalla {
        val base = when (data) {
            is RoutingData.Region -> ValhallaConfigFactory.usingTileExtract(tar(data.region).absolutePath)
            // Tile directory: drop tile_extract, otherwise the engine first looks for the default tar.
            is RoutingData.Cells -> ValhallaConfigFactory.usingTilesDir(files(data.area).tiles.absolutePath)
                .let { it.copy(mjolnir = it.mjolnir?.copy(tileExtract = null)) }
            is RoutingData.Across -> error("Routed leg by leg")
        }
        // Towns passed near need a wide radius (#29); by default the engine rejects it.
        // Hard exclusions carry the motorway ban under 150 cc (#8): off by default in Valhalla.
        // Tile cache sized to the phone (#111): Valhalla's default of 1 GB is too much for 3 GB.
        val config = base.copy(
            // The engine compares the tiles it finds level by level and refuses a ride whose stops have local roads in
            // two separate places. With the road first (#898) that is every long ride: the main roads join them.
            loki = base.loki?.copy(useConnectivity = false),
            mjolnir = base.mjolnir?.copy(maxCacheSize = cacheBytes),
            serviceLimits = base.serviceLimits?.copy(
                maxRadius = maxOf(base.serviceLimits?.maxRadius ?: 0, ValhallaRoute.PASS_RADIUS_M),
                allowHardExclusions = true,
                // The zones kept out of a road (#287) have a long boundary together: 10 km by default, one large centre.
                maxExcludePolygonsLength = MAX_EXCLUDE_POLYGONS_M,
                // 500 km by default for a motorcycle, 5000 for a car: a longer leg had to be cut at an
                // arbitrary place, which could be at sea (#998). [LongRoute] stays for what is even longer.
                motorcycle = base.serviceLimits?.motorcycle?.copy(maxDistance = MAX_ROUTE_M),
            ),
        )
        return try {
            Valhalla(app, config, configs)
        } catch (e: Exception) {
            // The engine writes its configuration first: on a full phone that is "no space" (#111).
            if (StorageFull.isNoSpace(e, dir.usableSpace)) throw RouteException(RouteError.NO_SPACE, e.javaClass.simpleName)
            throw e
        }
    }

    @Synchronized
    private fun closeEngine() {
        // Called when the road data on the phone changes: the legs found with the old data go too.
        legCache.clear()
        walkCache.clear()
        engines.closeAll()
    }

    private fun tar(region: RoutingRegion) = File(dir, region.id + ".tar")

    /**
     * Road data on the phone (#21): each whole region, and the cells of each area as one item
     * (#14). With a single area the item has no area name, as before.
     */
    fun mapData(): List<MapDataItem> {
        // This method is called only when Settings > Downloaded data opens, off the UI thread.
        // Checking here avoids periodic/background traffic while still allowing riders to refresh
        // before a trip.
        val latestRegions = runCatching { published().associateBy { it.id } }.getOrDefault(emptyMap())
        val regions = installed().map { local ->
            val update = latestRegions[local.id]?.takeIf { it.osmDate > local.osmDate }?.let(::RegionDownload)
            MapDataItem(
                local.id,
                tar(local).length(),
                isCells = false,
                osmDate = local.osmDate,
                isStale = isOsmDataStale(local.osmDate),
                updateBytes = update?.bytes,
                updateData = update,
                lastUsed = regionUsed(local.id),
            )
        }
        val sizes = areaIds().map { id -> id to listOf(files(id).root, AreaSwap.next(files(id).root)).sumOf { r -> r.walkBottomUp().filter { it.isFile }.sumOf { it.length() } } }
            .filter { it.second > 0 }
        val latestAreas = refreshAreas().associateBy { it.id }
        val localCells = localAreas().associateBy { it.id }
        val ledger = ledger()
        val names = latestAreas.mapValues { it.value.name }
        val cells = sizes.map { (id, bytes) ->
            val local = localCells[id]
            val current = local?.cells
            val area = latestAreas[id]
            val latest = if (area != null) runCatching {
                manifest(releaseUrl(area.release))
            }.getOrNull() else null
            // The damaged ones too: the update brings them back whole (#1031).
            val installed = if (local == null) emptySet() else files(id).listedPacks()
            val changed = current != null && latest != null &&
                (latest.build != current.build || latest.osmDate > current.osmDate)
            var matchingPacks = latest?.packs?.filter { it.id in installed }.orEmpty()
            val matched = matchingPacks.size
            // A cell pack of the old format held the local roads too: the new format has them apart (#898).
            if (current?.format == 1 && latest?.format == RoutingCells.FORMAT_SPLIT) {
                matchingPacks = matchingPacks + latest.packs.filter { it.level == 2 && "l1-" + it.cellNumber in installed }
            }
            // If the new build no longer contains one of the installed packs, avoid offering a
            // partial replacement that would leave an area unusable.
            val update = if (changed && installed.isNotEmpty() && matched == installed.size) {
                CellsDownload(latest!!, matchingPacks, wipe = true, area = id, release = area!!.release)
            } else null
            MapDataItem(
                cellsItemId(id),
                bytes,
                isCells = true,
                area = if (sizes.size > 1) (names[id] ?: id) else null,
                osmDate = current?.osmDate,
                isStale = current?.osmDate?.let(::isOsmDataStale) == true,
                updateBytes = update?.bytes,
                updateData = update,
                lastUsed = cellsUsed(id),
                autoBytes = autoBytes(id, ledger),
            )
        }
        return regions + cells
    }

    private fun isOsmDataStale(osmDate: String): Boolean {
        val parts = osmDate.take(10).split('-').mapNotNull(String::toIntOrNull)
        if (parts.size != 3) return false
        val (year, month, day) = parts
        if (month !in 1..12 || day !in 1..31) return false
        val cutoff = civilDate(System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000)
        return year * 10_000 + month * 100 + day < cutoff.first * 10_000 + cutoff.second * 100 + cutoff.third
    }

    /** Deletes one item of [mapData]; it is downloaded again when a ride there needs it. */
    @Synchronized
    fun delete(item: MapDataItem) {
        closeEngine()
        if (item.isCells) {
            val area = if (item.id == CELLS_ID) RoutingAreas.ITALY else item.id.removePrefix(CELLS_PREFIX)
            AreaSwap.delete(files(area).root)
            changeLedger { it.forgetArea(area) }
        } else listOf(".tar", ".json").forEach { File(dir, item.id + it).delete() }
        usage.forget(item.id)
    }

    /**
     * Automatic cleanup (#266): deletes the regions and cell areas not used for [days] days.
     * Offline, no network is needed; nothing but road data that can be downloaded again goes.
     * Returns the bytes freed.
     */
    @Synchronized
    fun removeUnused(days: Int, now: Long = System.currentTimeMillis()): Long {
        if (days <= 0) return 0
        var freed = 0L
        for (region in installed()) {
            if (!MapRetention.isDue(regionUsed(region.id), now, days)) continue
            freed += tar(region).length()
            closeEngine()
            listOf(".tar", ".json").forEach { File(dir, region.id + it).delete() }
            usage.forget(region.id)
        }
        for (id in areaIds()) {
            val root = files(id).root
            if (!root.exists() || !MapRetention.isDue(cellsUsed(id), now, days)) continue
            freed += root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
            closeEngine()
            AreaSwap.delete(root)
            changeLedger { it.forgetArea(id) }
            usage.forget(cellsItemId(id))
        }
        return freed
    }

    /**
     * The local roads (level 2 packs) along [route] that the phone does not have yet (#898), as one
     * download per area, nearest to the start first. Taken from the manifests on the phone, so no
     * network is needed to ask. Empty for data in the old format, which holds them already.
     * The Release is the area's latest: if the phone's build is older and its Release is gone, the
     * download fails with [NotFound] until the update check brings the new build.
     */
    fun detailsAlong(route: List<LatLon>): List<CellsDownload> {
        val releases = areas().associate { it.id to it.release }
        return localAreas(compatibleOnly = true).mapNotNull { local ->
            val cells = local.cells ?: return@mapNotNull null
            val release = releases[local.id] ?: if (local.id == RoutingAreas.ITALY) RoutingAreas.ITALY_RELEASE else return@mapNotNull null
            val packs = cells.detailsAlong(route, local.installed)
            if (packs.isEmpty()) null else CellsDownload(cells, packs, wipe = false, area = local.id, release = release)
        }
    }

    /**
     * The ride on screen ([holder]) uses packs fetched earlier by themselves for another ride
     * (#418): it holds them too, so they stay while it is open.
     */
    fun hold(holder: String, points: List<LatLon>, fuel: Set<Int> = emptySet()) {
        if (!ledgerFile.isFile) return
        val refs = AutoData.keep(localAreas(), AutoData.corridors(points, fuel))
        if (refs.isNotEmpty()) changeLedger { it.hold(holder, refs) }
    }

    /**
     * The rider asked on purpose for the road data of the ride along [points] (the download
     * button): the packs fetched by themselves for it become theirs and no
     * automatic cleanup removes them (#418).
     */
    fun adopt(points: List<LatLon>, fuel: Set<Int> = emptySet()) {
        if (!ledgerFile.isFile || points.isEmpty()) return
        val refs = AutoData.keep(localAreas(), AutoData.corridors(points, fuel))
        if (refs.isNotEmpty()) changeLedger { it.adopt(refs) }
    }

    /**
     * Cleanup of road data fetched by itself (#418). First [release] drops the holders that are
     * gone (the ride closed: [AutoDataLedger.release]; the navigation ended, #521; app start:
     * [AutoDataLedger.releaseAll]). Then the packs that no holder and no route in [keepRoutes] (the
     * ride on screen) need are deleted, one by one, and leftovers of downloads killed midway
     * go too (see [AutoData.cleanup]). Packs the rider downloaded by hand are never touched.
     * Idempotent: a second run, or a run after a killed one, finishes the job. Returns the bytes freed.
     */
    @Synchronized
    fun releaseAndClean(release: (AutoDataLedger) -> AutoDataLedger, keepRoutes: List<List<LatLon>>): Long {
        val abandoned = dropAbandoned()
        if (!ledgerFile.isFile) return abandoned
        changeLedger(release)
        // The damaged packs too: one that a ride still holds stays until it is fetched again (#1031).
        val local = localAreas().map { it.copy(installed = files(it.id).listedPacks()) }
        return synchronized(packLock) {
            val installed = local.associate { it.id to it.installed }
            val plan = AutoData.cleanup(ledger(), AutoData.keep(local, keepRoutes), installed, installing.toSet())
            if (plan.isEmpty) return@synchronized abandoned
            closeEngine()
            var freed = abandoned
            val deleted = plan.delete.filter { ref -> deletePack(ref)?.let { freed += it } != null }
            // Not installed: only what a killed download moved in, if anything.
            plan.drop.forEach { ref -> deletePack(ref)?.let { freed += it } }
            changeLedger { it.forget(deleted + plan.drop) }
            freed
        }
    }

    /**
     * Frees the navigation details of the cells the rider has left behind (#955): the level 2 packs
     * this navigation fetched ([AutoData.NAVIGATION]) that [LazyPieces.ridden] lists for the [route] and
     * [progressKm] (all the ridden ones when the ride has [ended]). They are let go of by this navigation;
     * the cleanup then deletes only those no other holder (a saved ride, the open ride) needs and that
     * [keepRoutes] (the other saved rides) do not touch. Packs the rider downloaded or pinned are not in
     * the ledger, so they are never deleted. Under the lock of each area, like a download of it.
     * Returns the bytes freed.
     */
    fun freeRidden(route: List<LatLon>, progressKm: Double, ended: Boolean, keepRoutes: List<List<LatLon>>): Long {
        if (!ledgerFile.isFile || route.size < 2) return 0
        val local = localAreas()
        val keep = AutoData.keep(local, keepRoutes)
        val held = ledger().packs.filter { AutoData.NAVIGATION in it.holders }
        val refs = ArrayList<PackRef>()
        for (area in local) {
            val cells = area.cells ?: continue
            val mine = held.filter { it.area == area.id }.map { it.id }.toSet()
            if (mine.isEmpty()) continue
            val shared = keep.filter { it.area == area.id }.map { it.pack }.toSet()
            LazyPieces.ridden(cells, route, mine, shared, progressKm, ended).forEach { refs += PackRef(area.id, it.id) }
        }
        if (refs.isEmpty()) return 0
        fun locked(areas: List<String>, block: () -> Long): Long =
            if (areas.isEmpty()) block() else areaLocks.withLock(areas.first()) { locked(areas.drop(1), block) }
        return locked(refs.map { it.area }.distinct().sorted()) {
            releaseAndClean({ it.releaseFrom(AutoData.NAVIGATION, refs) }, keepRoutes)
        }
    }

    /** Bytes of the packs of [area] fetched by themselves, for Settings > Downloaded data (#418). */
    private fun autoBytes(area: String, ledger: AutoDataLedger): Long {
        val f = files(area)
        return ledger.packs.filter { it.area == area }.sumOf { p ->
            val list = File(f.packLists, p.id + ".txt")
            val tiles = runCatching { list.readLines() }.getOrDefault(emptyList()).map { it.trim() }.filter { TILE.matches(it) }
            tiles.sumOf { File(f.tiles, it).length() } + File(f.fuel, p.id + ".tsv").length()
        }
    }

    /** Removes one pack of an area: its tiles, fuel list and line in installed.txt. Null if it cannot tell its tiles. */
    private fun deletePack(ref: PackRef): Long? {
        val area = files(ref.area)
        val list = File(area.packLists, ref.pack + ".txt")
        if (!list.isFile) return null
        var freed = 0L
        list.readLines().map { it.trim() }.filter { TILE.matches(it) }.forEach { rel ->
            val f = File(area.tiles, rel)
            freed += f.length()
            f.delete()
        }
        File(area.fuel, ref.pack + ".tsv").let { freed += it.length(); it.delete() }
        val left = area.listedPacks() - ref.pack
        PackDisk.writeText(area.installed, left.joinToString("") { it + "\n" })
        list.delete()
        return freed
    }

    /** Italy keeps the id it had before #14. */
    private fun cellsItemId(area: String) = if (area == RoutingAreas.ITALY) CELLS_ID else CELLS_PREFIX + area

    private fun releaseUrl(release: String) = BuildConfig.ROUTING_RELEASES_URL + release + "/"

    fun freeBytes(): Long = dir.usableSpace

    /** "Delete all data" (#21): every piece of road data. */
    @Synchronized
    fun wipe() {
        usage.clear()
        // The ledger lives in the same directory: it goes with the rest.
        closeEngine()
        junctions.clear()
        junctionHints.clear()
        dir.listFiles().orEmpty().forEach { it.deleteRecursively() }
    }

    /** GitHub answers with a redirect to the real file. */

    private fun get(url: String): InputStream {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "RidePlan/${BuildConfig.VERSION_NAME}")
        }
        val code = conn.responseCode
        if (code != 200) {
            conn.disconnect()
            throw if (code == 404) NotFound() else IOException("HTTP $code")
        }
        return conn.inputStream
    }

    private companion object {
        const val MAX_EXCLUDE_POLYGONS_M = 50_000

        /**
         * The longest route asked of the engine in one piece, as the crow flies: as for a car. Western Canada alone is
         * 2,300 km from the Alaska Highway to Montana, and halfway on the straight line there is no road (#1049).
         */
        const val MAX_ROUTE_M = 5_000_000
        const val CELLS_ID = "cells"
        const val CELLS_PREFIX = "cells-"
        /** The index is a few kB per area: anything this big is not one. */
        const val MAX_INDEX_BYTES = 2_000_000
        const val MAX_ON_ROAD = 200
        /** A new build gathered in part waits this long for the rest. */
        const val NEXT_KEPT_MS = 3L * 24 * 60 * 60 * 1000

        /** Other junctions tried for a new route on the way, when there is none with the first ones (#1049). */
        const val OTHERS_RIDING = 4
        /** Areas routed at the same time (#989): more would only wait for the processor. */
        private const val MAX_TOGETHER = 4
        private const val WORLD_RETRY_MS = 600_000L
        private const val NO_ANSWER_RETRY_MS = 15_000L
        private const val SHORT_WAIT_MS = 3_000L
        private const val LONG_WAIT_MS = 30_000L
        /** Areas whose published list is read for one ride (each is one small request). */
        const val MAX_AREAS_TRIED = 4
        /** Times the areas to read are worked out again after some had no usable build. */
        const val MAX_READ_ROUNDS = 3

        /** Published lists of areas read at the same time. */
        const val READ_PARALLEL = 4
        /** A cell's fuel list is a few kB: anything this big is not one. */
        const val MAX_FUEL_BYTES = 4_000_000
        const val FUEL_PARALLEL = 4
        const val FUEL_RETRY_MS = 10 * 60 * 1000L
        /** Cells whose parsed station lists stay in memory: a map view touches a handful (#403). */
        const val FUEL_CACHE_CELLS = 16
        val TILE = Regex("""[012](/\d{3})+\.gph""")
    }

    /** The file is not on the server (HTTP 404). */
    class NotFound : IOException("HTTP 404")
}
