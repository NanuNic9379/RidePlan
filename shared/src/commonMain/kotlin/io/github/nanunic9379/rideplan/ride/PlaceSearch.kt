package io.github.nanunic9379.rideplan.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.route.OfflinePlaces
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Letters needed before a text goes online without the rider asking. */
internal const val SEARCH_MIN_CHARS = 3

/** Idle time after the last key before the offline search starts. */
internal const val OFFLINE_SEARCH_IDLE_MS = 400L

/** Idle time after the last key, in total, before typed text may leave the phone. */
internal const val ONLINE_SEARCH_IDLE_MS = 1_000L

/** Results shown under a search field. */
private const val SHOWN_RESULTS = 6

/** Offline rows shown while an online answer is still to come, so there is room for it below. */
private const val OFFLINE_WHILE_WAITING = 3

/** How long the offline rows of an address wait for the online ones, which belong above them. */
internal const val ADDRESS_HOLD_MS = 3_000L

private const val SAME_PLACE_KM = 1.0

/**
 * Whether the online search runs for [query], after the offline one found [offline] (empty too when
 * there is no offline search). [explicit]: the rider asked with the search button or the keyboard.
 * [onlineOnAsk]: nothing is sent unless the rider asks (private zones).
 * The offline index holds no addresses.
 */
internal fun searchesOnline(query: String, offline: List<PlaceResult>, explicit: Boolean, onlineOnAsk: Boolean = false): Boolean =
    explicit || (!onlineOnAsk && query.length >= SEARCH_MIN_CHARS && (offline.isEmpty() || looksLikeAddress(query)))

/** The phone's online place search, or null while the rider has it off: then nothing typed is sent. */
internal fun onlineSearchIfAllowed(
    settings: AppSettings?,
    search: (suspend (String) -> List<PlaceResult>)?,
): (suspend (String) -> List<PlaceResult>)? = search?.takeIf { settings?.onlinePlaceSearch != false }

/** A digit means an address. */
internal fun looksLikeAddress(query: String): Boolean = query.any { it.isDigit() }

/**
 * The list on screen after new results. Rows in [shown] stay where they are, so none moves under
 * the rider's finger; new ones only go below, online before offline.
 * [onlinePending]: an online answer is still to come. [holdOffline]: no offline rows yet.
 */
internal fun addRows(
    shown: List<PlaceResult>,
    offline: List<PlaceResult>,
    online: List<PlaceResult>,
    onlinePending: Boolean,
    holdOffline: Boolean,
): List<PlaceResult> {
    val rows = shown.toMutableList()
    for (place in online) {
        if (rows.size >= SHOWN_RESULTS) break
        if (place !in rows && rows.none { it in offline && samePlace(it, place) }) rows += place
    }
    if (!holdOffline) {
        val max = if (onlinePending) OFFLINE_WHILE_WAITING else SHOWN_RESULTS
        for (place in offline) {
            if (rows.size >= max) break
            if (place !in rows && rows.none { it in online && samePlace(place, it) }) rows += place
        }
    }
    return rows
}

/** Room made when the rider asks for an online search over a full offline list. */
internal fun rowsKeptForSearch(shown: List<PlaceResult>): List<PlaceResult> = shown.take(OFFLINE_WHILE_WAITING)

/** A geocoder's "23900 Lecco LC, Italy" is the offline "Lecco" next to it. */
private fun samePlace(offline: PlaceResult, online: PlaceResult): Boolean {
    if (distanceKm(offline.point, online.point) > SAME_PLACE_KM) return false
    // Post codes and two-letter province codes are not part of the name.
    val name = online.name.substringBefore(',').split(' ')
        .filterNot { word -> word.any { it.isDigit() } || (word.length == 2 && word.all { it.isUpperCase() }) }
        .joinToString(" ").trim()
    return name.equals(offline.name.trim(), ignoreCase = true)
}

/** What was found for one text: a late answer about an older one lands in its own, unseen. Null = not searched. */
private class SearchOfText {
    var offlineFound by mutableStateOf<OfflinePlaces?>(null)
    var offlineThrew by mutableStateOf(false)
    var onlineFound by mutableStateOf<List<PlaceResult>?>(null)
    var onlineFailed by mutableStateOf(false)
    var places by mutableStateOf<List<PlaceResult>>(emptyList())
}

/** One run of the search: one that was cancelled writes to its own, not to the next one's. */
private class SearchRun {
    var offlineRunning by mutableStateOf(false)
    var onlineRunning by mutableStateOf(false)
    var onlineDone by mutableStateOf(false)
    var holdOver by mutableStateOf(false)
}

/**
 * A place search field (#90), shared by planning and by the saved place and private zone dialogs.
 * Typing searches the place indexes on the phone ([searchOffline]). [searchPlaces], the phone's online
 * geocoder (null: not allowed or none), runs too when [searchesOnline] says so: after a longer pause,
 * or at once when the rider asks ([search]). With [onlineOnAsk] it runs only when the rider asks.
 */
@Stable
internal class PlaceSearchState(private val onlineOnAsk: Boolean = false) {
    // Set at every recomposition: the callers build these lambdas anew, the running search uses the latest.
    var searchPlaces: (suspend (String) -> List<PlaceResult>)? = null
    var searchOffline: (suspend (String) -> OfflinePlaces)? = null

    /** The field's text. */
    var text by mutableStateOf("")
        private set

    /** The text the rider asked to search. */
    private var asked by mutableStateOf<String?>(null)

    /** How many times the rider asked: a new tap searches again. */
    var taps by mutableStateOf(0)
        private set
    private var found by mutableStateOf(SearchOfText())
    private var current by mutableStateOf(SearchRun())

    val query: String get() = text.trim()
    val places: List<PlaceResult> get() = found.places
    val offlineFound: OfflinePlaces? get() = found.offlineFound
    val onlineFound: List<PlaceResult>? get() = found.onlineFound
    val onlineFailed: Boolean get() = found.onlineFailed
    val offlineRunning: Boolean get() = current.offlineRunning
    val searched: Boolean get() = offlineFound != null || onlineFound != null
    val searching: Boolean
        get() = current.offlineRunning || current.onlineRunning || (offlineFound != null && onlinePending(query, found, current))

    /**
     * The first results are about to appear, so a map tap must not add a stop (#944). Once the phone has
     * answered with nothing to show, the online search alone does not block the map.
     */
    val blocksMap: Boolean
        get() = places.isEmpty() && (offlineRunning || (holdsOffline(query, found, current) && offlineFound?.places?.isNotEmpty() == true))

    fun type(value: String) {
        if (value.trim() != query) {
            asked = null
            found = SearchOfText()
            current = SearchRun()
        }
        text = value
    }

    fun clear() {
        type("")
        asked = null
    }

    /** The search button or the keyboard's Search key. */
    fun search() {
        if (query.isEmpty() || (searching && asked == query)) return
        // Over a full offline list the online results would have no room.
        if (searchPlaces != null && onlineFound.isNullOrEmpty()) found.places = rowsKeptForSearch(found.places)
        asked = query
        taps++
        current = SearchRun()
    }

    private fun onlinePending(query: String, text: SearchOfText, run: SearchRun): Boolean {
        if (searchPlaces == null || query.isEmpty() || run.onlineDone) return false
        val explicit = asked == query
        val offline = text.offlineFound
            ?: return explicit || (!onlineOnAsk && query.length >= SEARCH_MIN_CHARS && looksLikeAddress(query))
        return searchesOnline(query, offline.places, explicit, onlineOnAsk)
    }

    private fun holdsOffline(query: String, text: SearchOfText, run: SearchRun) =
        looksLikeAddress(query) && !run.holdOver && onlinePending(query, text, run)

    private fun showResults(query: String, text: SearchOfText, run: SearchRun) {
        text.places = addRows(
            text.places,
            text.offlineFound?.places.orEmpty(),
            text.onlineFound.orEmpty(),
            onlinePending(query, text, run),
            holdsOffline(query, text, run),
        )
    }

    /** Searches the current text. Cancel it when the text, [taps] or the offline search changes. */
    suspend fun run() {
        val query = query
        if (query.isEmpty()) return
        val text = found
        val run = SearchRun().also { current = it }
        val explicit = asked == query
        val canSearchOffline = searchOffline != null
        coroutineScope {
            val idle = launch { if (!explicit) delay(ONLINE_SEARCH_IDLE_MS) }
            val again = explicit && (text.offlineThrew || text.offlineFound?.indexed == false)
            val offlineJob = if (!canSearchOffline || (text.offlineFound != null && !again)) null else launch {
                if (!explicit) delay(OFFLINE_SEARCH_IDLE_MS)
                run.offlineRunning = true
                var threw = false
                val result = try {
                    searchOffline?.invoke(query)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    threw = true
                    OfflinePlaces(emptyList(), indexed = true)
                }
                text.offlineThrew = threw
                text.offlineFound = result
                run.offlineRunning = false
                showResults(query, text, run)
            }
            // Also when the offline rows were already there, held by the run this one replaced.
            launch {
                offlineJob?.join()
                if (holdsOffline(query, text, run)) {
                    delay(ADDRESS_HOLD_MS)
                    run.holdOver = true
                    showResults(query, text, run)
                }
            }
            val online = searchPlaces
            if (online == null || (text.onlineFound != null && !explicit)) {
                run.onlineDone = true
                idle.cancel()
                showResults(query, text, run)
                return@coroutineScope
            }
            // An address or an explicit search does not wait for the phone, which may be downloading its index.
            if (!explicit && !looksLikeAddress(query)) offlineJob?.join()
            if (!searchesOnline(query, text.offlineFound?.places.orEmpty(), explicit, onlineOnAsk)) {
                idle.cancel()
                return@coroutineScope
            }
            idle.join()
            run.onlineRunning = true
            text.onlineFailed = false
            try {
                text.onlineFound = online(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The answer of an earlier search of this text stays.
                text.onlineFailed = true
                text.onlineFound = text.onlineFound.orEmpty()
            }
            run.onlineRunning = false
            run.onlineDone = true
            showResults(query, text, run)
        }
    }
}

/** A [PlaceSearchState] that searches as the rider types. */
@Composable
internal fun rememberPlaceSearch(
    searchPlaces: (suspend (String) -> List<PlaceResult>)?,
    searchOffline: (suspend (String) -> OfflinePlaces)?,
    onlineOnAsk: Boolean = false,
): PlaceSearchState {
    val state = remember(onlineOnAsk) { PlaceSearchState(onlineOnAsk) }
    state.searchPlaces = searchPlaces
    state.searchOffline = searchOffline
    // Typing on restarts this, which cancels the search of the old text.
    LaunchedEffect(state, state.query, searchOffline != null, state.taps) { state.run() }
    return state
}
