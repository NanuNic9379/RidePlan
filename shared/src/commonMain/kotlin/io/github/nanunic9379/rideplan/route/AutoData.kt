package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.MobileDownloads
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.floor

/**
 * Road data fetched by itself (#418): the rider never downloads it by hand. When a ride needs
 * cells that are not on the phone they are fetched while the route is computed, and they are
 * temporary: once the ride is closed they go, unless a saved ride still to be ridden or the home
 * area needs them.
 */
object AutoData {
    /** Largest automatic download on mobile data with [MobileDownloads.SMALL]. */
    const val SMALL_BYTES = 50_000_000L

    /** A saved ride not opened for this long no longer keeps its road data. */
    const val KEEP_DAYS = 60

    /** At most this many points of a drawn track are used to find its cells. */
    private const val MAX_TRACK_POINTS = 60

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** The holder of the packs fetched for the ride on screen (planning, viewing, navigating). */
    const val OPEN_RIDE = "open"

    /** How a download that the route needs goes ahead. */
    enum class Decision {
        /** Fetched now, with only a short status line while the route waits. */
        AUTO,

        /** Offered to the rider, as before #418: a card with the size and a button. */
        ASK,
    }

    /**
     * [enabled]: the "Get road data automatically" switch. [metered]: mobile data (or any network
     * the phone counts as metered). Wi-Fi: any size. Mobile data: as the rider chose.
     */
    fun decide(enabled: Boolean, metered: Boolean, mobile: MobileDownloads, bytes: Long): Decision = when {
        !enabled -> Decision.ASK
        !metered -> Decision.AUTO
        mobile == MobileDownloads.ALWAYS -> Decision.AUTO
        mobile == MobileDownloads.SMALL && bytes <= SMALL_BYTES -> Decision.AUTO
        else -> Decision.ASK
    }

    /**
     * The routes whose road data stays on the phone after a ride is closed: the saved rides still
     * to be ridden that were saved or opened in the last [KEEP_DAYS] days (stops, or the drawn
     * track when there are none), and the ride on screen, if any.
     */
    fun keptRoutes(saved: List<SavedRide>, open: List<LatLon>?, now: Long): List<List<LatLon>> {
        val since = now - KEEP_DAYS * DAY_MS
        val upcoming = saved.filter { it.ridden.isEmpty() && it.lastOpened >= since }.map(::routePoints)
        return (upcoming + listOfNotNull(open)).filter { it.isNotEmpty() }
    }

    /**
     * The points that tell which cells a saved ride needs: the stops, as for routing; a drawn track
     * (GPX) is followed as it is, so its points.
     */
    fun routePoints(ride: SavedRide): List<LatLon> =
        if (ride.track.size >= 4 || ride.stops.isEmpty()) sample(ride.shape) else ride.stops.map { LatLon(it.lat, it.lon) }

    /** At most [max] points of [line], evenly spread, first and last included. */
    fun sample(line: List<LatLon>, max: Int = MAX_TRACK_POINTS): List<LatLon> {
        if (line.size <= max) return line
        val step = (line.size - 1).toDouble() / (max - 1)
        return (0 until max).map { line[(it * step).toInt().coerceAtMost(line.lastIndex)] }.let { it.dropLast(1) + line.last() }
    }

    /**
     * The rider's usual area: the 1-degree square where most of [starts] fall, at its centre of
     * gravity; null with fewer than two starts there (nothing "usual" yet).
     */
    fun home(starts: List<LatLon>): LatLon? {
        val groups = starts.groupBy { floor(it.lat).toInt() to floor(it.lon).toInt() }
        val best = groups.values.maxByOrNull { it.size } ?: return null
        if (best.size < 2) return null
        return LatLon(best.sumOf { it.lat } / best.size, best.sumOf { it.lon } / best.size)
    }

    /**
     * The installed packs that [routes] and [home] need, area by area: the same corridor as for
     * routing ([RoutingCells.touched]), even where a route leaves the area.
     */
    fun keep(local: List<LocalArea>, routes: List<List<LatLon>>, home: LatLon?): Set<PackRef> {
        val all = routes + listOfNotNull(home?.let(::listOf))
        val out = HashSet<PackRef>()
        for (area in local) {
            val cells = area.cells ?: continue
            for (route in all) cells.touched(route).forEach { if (it.id in area.installed) out += PackRef(area.id, it.id) }
        }
        return out
    }

    /**
     * The packs [ledger] fetched by itself that can go now: no holder left, not in [keep], and
     * still on the phone ([installed] by area).
     */
    fun removable(ledger: AutoDataLedger, keep: Set<PackRef>, installed: Map<String, Set<String>>): List<PackRef> =
        ledger.packs.filter { it.holders.isEmpty() }
            .map { PackRef(it.area, it.id) }
            .filter { it !in keep && it.pack in installed[it.area].orEmpty() }

    /**
     * One cleanup pass (#418), decided from the files alone so that it is the same after a killed
     * app: [Cleanup.delete], the packs fetched by themselves that nothing needs any more (see
     * [removable]); [Cleanup.drop], the ledger entries of packs not on the phone (area replaced or
     * deleted by hand, or a download killed before the pack was complete), whose leftover tiles go
     * too. Packs in [busy] (a download is installing them right now) are left alone either way.
     * Packs the rider downloaded on purpose are never in the ledger, so never in either list.
     * Running it twice changes nothing the second time.
     */
    fun cleanup(ledger: AutoDataLedger, keep: Set<PackRef>, installed: Map<String, Set<String>>, busy: Set<PackRef> = emptySet()): Cleanup {
        val delete = removable(ledger, keep, installed).filter { it !in busy }
        val drop = ledger.packs.map { PackRef(it.area, it.id) }
            .filter { it.pack !in installed[it.area].orEmpty() && it !in busy }
        return Cleanup(delete, drop)
    }

    /** See [cleanup]. */
    data class Cleanup(val delete: List<PackRef>, val drop: List<PackRef>) {
        val isEmpty: Boolean get() = delete.isEmpty() && drop.isEmpty()
    }
}

/** One pack of one area's road data. */
@Serializable
data class PackRef(val area: String, val pack: String)

/**
 * A pack fetched by itself (#418) and who still needs it: the ride on screen, a navigation...
 * The pack is temporary: once [holders] is empty it may go (see [AutoData.removable]).
 */
@Serializable
data class AutoPack(val area: String, val id: String, val holders: Set<String> = emptySet())

/**
 * The packs fetched by themselves, with their holders: a reference count per pack. Packs the
 * rider downloaded by hand are never listed, so they never go this way (only through #266).
 */
@Serializable
data class AutoDataLedger(val packs: List<AutoPack> = emptyList()) {
    /** The packs just fetched for [holder]. */
    fun fetched(area: String, ids: Collection<String>, holder: String): AutoDataLedger {
        val known = packs.filter { it.area == area }.map { it.id }.toSet()
        val added = ids.filter { it !in known }.distinct().map { AutoPack(area, it, setOf(holder)) }
        return copy(packs = packs.map { p -> if (p.area == area && p.id in ids) p.copy(holders = p.holders + holder) else p } + added)
    }

    /** [holder] also uses these packs (fetched earlier for another ride). Packs not listed stay unlisted. */
    fun hold(holder: String, refs: Collection<PackRef>): AutoDataLedger {
        val set = refs.toSet()
        return copy(packs = packs.map { p -> if (PackRef(p.area, p.id) in set) p.copy(holders = p.holders + holder) else p })
    }

    /** [holder] no longer needs anything: the ride was closed, the navigation ended. */
    fun release(holder: String): AutoDataLedger = copy(packs = packs.map { it.copy(holders = it.holders - holder) })

    /** At app start nothing is open: every holder is gone. */
    fun releaseAll(): AutoDataLedger = copy(packs = packs.map { it.copy(holders = emptySet()) })

    /**
     * The rider asked for this data on purpose (a download button, "Ready without signal"): it is
     * no longer temporary, so it leaves the ledger and no automatic cleanup removes it.
     */
    fun adopt(refs: Collection<PackRef>): AutoDataLedger = forget(refs)

    /** The packs were deleted (cleanup, or by hand). */
    fun forget(refs: Collection<PackRef>): AutoDataLedger {
        val set = refs.toSet()
        return copy(packs = packs.filter { PackRef(it.area, it.id) !in set })
    }

    /** The whole area was deleted or replaced by a new build. */
    fun forgetArea(area: String): AutoDataLedger = copy(packs = packs.filter { it.area != area })

    /** How many holders keep the pack; zero for a pack not fetched by itself. */
    fun count(ref: PackRef): Int = packs.firstOrNull { it.area == ref.area && it.id == ref.pack }?.holders?.size ?: 0

    fun encode(): String = JSON.encodeToString(serializer(), this)

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true }

        /** A broken or missing file is an empty ledger: nothing is deleted by mistake. */
        fun decode(text: String?): AutoDataLedger =
            text?.let { runCatching { JSON.decodeFromString(serializer(), it) }.getOrNull() } ?: AutoDataLedger()
    }
}

/** Area names for the status line while road data is fetched (#418), e.g. "Italy, Alps". */
fun DataDownload.areaIds(): List<String> = when (this) {
    is CellsDownload -> listOf(area)
    is AreasDownload -> parts.filter { it.packs.isNotEmpty() }.map { it.area }.ifEmpty { parts.map { it.area } }
    is RegionDownload -> emptyList()
}
