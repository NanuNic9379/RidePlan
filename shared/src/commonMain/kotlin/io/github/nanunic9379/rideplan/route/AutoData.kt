package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.MobileDownloads
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stages
import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Road data fetched by itself (#418, #521): the rider never downloads it by hand. When a ride
 * needs cells that are not on the phone they are fetched while the route is computed, and along
 * the road while navigating ([BackgroundData]). They are temporary: nothing stays on the phone
 * for a ride that is not open, so saved rides keep no road data.
 */
object AutoData {
    /** Largest automatic download on mobile data with [MobileDownloads.SMALL]. */
    const val SMALL_BYTES = 50_000_000L

    /** At most this many points of a drawn track are used to find its cells. */
    private const val MAX_TRACK_POINTS = 60

    /** The holder of the packs fetched for the ride on screen (planning, viewing). */
    const val OPEN_RIDE = "open"

    /** The holder of the packs fetched along the road while navigating: they go when it ends (#521). */
    const val NAVIGATION = "navigation"

    /** Prefix of the holders of saved rides: their road data is kept until the ride's day (see [savedHolders]). */
    const val SAVED_PREFIX = "ride:"

    /** The holder of the road data fetched in the background for the saved ride [rideId]. */
    fun savedHolder(rideId: String): String = SAVED_PREFIX + rideId

    /**
     * The days a saved ride takes, counted like the ride sheet: the stages when it has overnight
     * stops or a day limit ([Stages.split]), otherwise one.
     */
    fun days(ride: SavedRide): Int {
        val r = ride.toRide()
        return if (Stages.active(r)) Stages.split(r).size.coerceAtLeast(1) else 1
    }

    /** The last day of a saved ride, days since 1970-01-01: its day plus the further days of a multi-day trip. Null without a day. */
    fun lastDay(ride: SavedRide): Int? = ride.date?.let { it + days(ride) - 1 }

    /**
     * The holders to keep: the saved rides that have not been ridden yet, that is their last day
     * (the first day plus the further days of a multi-day trip, see [lastDay]) is ahead (today
     * included) or not chosen. Once it has passed, or the ride is deleted (not in [rides]), its
     * road data may go. [today]: days since 1970-01-01, like [SavedRide.date].
     */
    fun savedHolders(rides: List<SavedRide>, today: Int): Set<String> =
        rides.filter { r -> lastDay(r)?.let { it >= today } != false }.map { savedHolder(it.id) }.toSet()

    /**
     * The points that tell which road data [ride] needs: a drawn track or route line (as the
     * navigation pre-download uses it, sampled), otherwise the stops. The corridor is the same
     * ([RoutingCells.touched]), so a GPX with two stops follows its real bend.
     */
    fun planPoints(ride: Ride): List<LatLon> =
        if (ride.track.size >= 2) sample(ride.track) else ride.stops.map { it.point }

    /** The positions in [planPoints] of the fuel stops along the road (#1023); none along a drawn track. */
    fun planFuel(ride: Ride): Set<Int> = if (ride.track.size >= 2) emptySet() else DataPoints.fuelIn(ride.stops)

    /**
     * Whether the navigation details (#898) may be fetched now: with "Wi-Fi only" ([wifiOnly])
     * not on a [metered] network, whatever the mobile-data limit says; they wait for Wi-Fi.
     */
    fun detailsAllowed(wifiOnly: Boolean, metered: Boolean): Boolean = !(wifiOnly && metered)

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

    /** What to do about the road data a ride needs, as the route card and the background download see it. */
    enum class Plan {
        /** Nothing is missing. */
        READY,

        /** Fetch it now, in the background. */
        DOWNLOAD,

        /** Too big for mobile data: wait for Wi-Fi (the card says so, "Download now" forces it). */
        WAIT_WIFI,

        /** Not enough free space: the same message as the manual card. */
        NO_SPACE,

        /** The switch is off: the manual card lists the areas and waits for the button. */
        MANUAL,
    }

    /**
     * The plan for [missingBytes] of road data. The free-space check ([StorageFull.hasRoom]) comes
     * before any network rule, so a full phone is never told to "wait for Wi-Fi". "Download only on
     * Wi-Fi" ([wifiOnly]) is the rider's older, blunter setting: it never lets [MobileDownloads.ALWAYS]
     * pull a big download over mobile data, but the small automatic ones still go as [mobile] says.
     */
    fun plan(
        enabled: Boolean,
        metered: Boolean,
        mobile: MobileDownloads,
        wifiOnly: Boolean,
        missingBytes: Long,
        freeBytes: Long,
    ): Plan {
        if (missingBytes <= 0) return Plan.READY
        if (!enabled) return Plan.MANUAL
        if (!StorageFull.hasRoom(freeBytes, missingBytes)) return Plan.NO_SPACE
        val effective = if (wifiOnly && mobile == MobileDownloads.ALWAYS) MobileDownloads.SMALL else mobile
        return if (decide(true, metered, effective, missingBytes) == Decision.AUTO) Plan.DOWNLOAD else Plan.WAIT_WIFI
    }

    /** At most [max] points of [line], evenly spread, first and last included. */
    fun sample(line: List<LatLon>, max: Int = MAX_TRACK_POINTS): List<LatLon> {
        if (line.size <= max) return line
        val step = (line.size - 1).toDouble() / (max - 1)
        return (0 until max).map { line[(it * step).toInt().coerceAtMost(line.lastIndex)] }.let { it.dropLast(1) + line.last() }
    }

    /**
     * The routes whose packs a ride with stops at [points] keeps (#1023): through all of them, and
     * without the fuel stops along the road among the ones at [fuel], which is how its data was chosen.
     */
    fun corridors(points: List<LatLon>, fuel: Set<Int>): List<List<LatLon>> =
        if (fuel.isEmpty()) listOf(points) else listOf(points, DataPoints(points, fuel).road).distinct()

    /**
     * The installed packs that [routes] (the ride on screen) need, area by area: the same
     * corridor as for routing ([RoutingCells.touched]), even where a route leaves the area.
     */
    fun keep(local: List<LocalArea>, routes: List<List<LatLon>>): Set<PackRef> {
        val out = HashSet<PackRef>()
        for (area in local) {
            val cells = area.cells ?: continue
            for (route in routes) cells.touched(route).forEach { if (it.id in area.installed) out += PackRef(area.id, it.id) }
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
 * A pack fetched by itself (#418) and who still needs it: the ride on screen, a navigation.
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

    /** [holder] no longer needs these packs only (#955): the rider is past them. Others holding them keep them.*/
    fun releaseFrom(holder: String, refs: Collection<PackRef>): AutoDataLedger {
        val set = refs.toSet()
        return copy(packs = packs.map { p -> if (PackRef(p.area, p.id) in set) p.copy(holders = p.holders - holder) else p })
    }

    /** At app start nothing is open: every holder is gone, except the saved rides still to come (see [releaseSavedExcept]). */
    fun releaseAll(): AutoDataLedger =
        copy(packs = packs.map { p -> p.copy(holders = p.holders.filter { it.startsWith(AutoData.SAVED_PREFIX) }.toSet()) })

    /** The finish of a saved ride was reached: its holder goes at once, whatever its day (stopping early keeps it, see [savedHolders]). */
    fun arrived(rideId: String): AutoDataLedger = release(AutoData.savedHolder(rideId))

    /** Saved rides whose day has passed, or that were deleted, no longer hold anything: only [live] stay. */
    fun releaseSavedExcept(live: Set<String>): AutoDataLedger =
        copy(packs = packs.map { p -> p.copy(holders = p.holders.filter { !it.startsWith(AutoData.SAVED_PREFIX) || it in live }.toSet()) })

    /**
     * The rider asked for this data on purpose (a download button): it is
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

    /**
     * The area moved to a new build: the packs it had ([before]) are now the ones in [now], the same cells with new roads.
     * They keep their holders, and the rider's own (not listed) stay theirs. [holder] asked for the ones in [asked]:
     * null, the rider did.
     */
    fun replaced(area: String, before: Set<String>, now: Set<String>, asked: Set<String>, holder: String?): AutoDataLedger {
        val listed = packs.filter { it.area == area }.mapTo(HashSet()) { it.id }
        val left = copy(packs = packs.filter { it.area != area || it.id in now })
        if (holder == null) return left.adopt(asked.map { PackRef(area, it) })
        val own = before - listed
        return left.fetched(area, asked + (now - before) - own, holder)
    }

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
