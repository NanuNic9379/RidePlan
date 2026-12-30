package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SEARCH_MIN_CHARS

/** Idle time after the last key before the offline search starts. */
internal const val OFFLINE_SEARCH_IDLE_MS = 400L

/** Idle time after the last key, in total, before typed text may leave the phone. */
internal const val ONLINE_SEARCH_IDLE_MS = 1_000L

/** Results shown while planning. */
private const val SHOWN_RESULTS = 6

/** Offline rows shown while an online answer is still to come, so there is room for it below. */
private const val OFFLINE_WHILE_WAITING = 3

/** How long the offline rows of an address wait for the online ones, which belong above them. */
internal const val ADDRESS_HOLD_MS = 3_000L

private const val SAME_PLACE_KM = 1.0

/**
 * Whether the online search runs for [query], after the offline one found [offline] (empty too when
 * there is no offline search). [explicit]: the rider asked with the search button or the keyboard.
 * The offline index holds no addresses.
 */
internal fun searchesOnline(query: String, offline: List<PlaceResult>, explicit: Boolean): Boolean =
    explicit || (query.length >= SEARCH_MIN_CHARS && (offline.isEmpty() || looksLikeAddress(query)))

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
