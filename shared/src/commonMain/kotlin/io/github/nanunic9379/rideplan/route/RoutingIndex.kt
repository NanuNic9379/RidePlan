package io.github.nanunic9379.rideplan.route

import kotlin.coroutines.cancellation.CancellationException

/**
 * Where the app finds the index of the areas (#653). The repository has GitHub immutable releases
 * on: a published Release can never get a new file, so the index can no longer be replaced inside
 * the fixed "routing-index" Release. It is published on the routing-index-data branch instead
 * ([CURRENT_URL], one plain GET, no API rate limit) and names the Release of every area's latest
 * complete build. The old Release is frozen but still there: older app versions read it, and this
 * version uses it only when it has nothing better.
 *
 * Order: the current index; if it cannot be read (offline, not published yet, a format this
 * version cannot read), the copy of the last index read, so the choice of the area also works
 * offline and an older index never replaces a newer one; then the old frozen index; then only
 * Italy ([RoutingAreas.FALLBACK]).
 */
object RoutingIndex {
    const val CURRENT_URL = "https://raw.githubusercontent.com/NanuNic9379/RidePlan/routing-index-data/areas.json"

    /** The old fixed Release, frozen since immutable releases (#653). */
    const val LEGACY_RELEASE = "routing-index"

    /** The areas read and, when they came from the network, the text to keep as the offline copy. */
    class Result(val areas: List<RoutingArea>, val save: String?)

    /**
     * [current] and [legacy] download an index (and throw when they cannot); [cached] is the copy of
     * the last index read, or null. A cached copy that does not parse counts as none.
     */
    fun read(current: () -> String, cached: () -> String?, legacy: () -> String): Result {
        parsed(current)?.let { return Result(it.first, it.second) }
        parsed { cached() ?: throw NoSuchElementException() }?.let { return Result(it.first, null) }
        parsed(legacy)?.let { return Result(it.first, it.second) }
        return Result(RoutingAreas.FALLBACK, null)
    }

    private fun parsed(fetch: () -> String): Pair<List<RoutingArea>, String>? = try {
        val text = fetch()
        RoutingAreas.parse(text) to text
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
