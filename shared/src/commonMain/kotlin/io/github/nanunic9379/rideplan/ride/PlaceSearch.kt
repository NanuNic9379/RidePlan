package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SEARCH_MIN_CHARS

/** Idle time after the last key before the offline search starts. */
internal const val OFFLINE_SEARCH_IDLE_MS = 400L

/** Idle time after the last key, in total, before typed text may leave the phone. */
internal const val ONLINE_SEARCH_IDLE_MS = 1_000L

/** Results shown while planning. */
private const val SHOWN_RESULTS = 6

/** Places of the list kept for the online results, so a full offline list does not hide them. */
private const val KEPT_ONLINE = 3

private const val SAME_PLACE_KM = 1.0

/**
 * Whether the online search runs for [query], after the offline one found [offline] (empty too when
 * there is no offline search). [explicit]: the rider asked with the search button or the keyboard.
 * A digit means an address, which the offline index does not hold.
 */
internal fun searchesOnline(query: String, offline: List<PlaceResult>, explicit: Boolean): Boolean =
    explicit || (query.length >= SEARCH_MIN_CHARS && (offline.isEmpty() || query.any { it.isDigit() }))

/** The list on screen. Online results come first for an address, after the offline ones otherwise. */
internal fun shownPlaces(query: String, offline: List<PlaceResult>, online: List<PlaceResult>): List<PlaceResult> {
    val extra = online.filterNot { found -> offline.any { samePlace(it, found) } }
    if (query.any { it.isDigit() }) return (extra + offline).take(SHOWN_RESULTS)
    return (offline.take(SHOWN_RESULTS - minOf(extra.size, KEPT_ONLINE)) + extra).take(SHOWN_RESULTS)
}

/** A geocoder's "23900 Lecco LC, Italy" is the offline "Lecco" next to it. */
private fun samePlace(offline: PlaceResult, online: PlaceResult): Boolean {
    if (distanceKm(offline.point, online.point) > SAME_PLACE_KM) return false
    // Post codes and two-letter province codes are not part of the name.
    val name = online.name.substringBefore(',').split(' ')
        .filterNot { word -> word.any { it.isDigit() } || (word.length == 2 && word.all { it.isUpperCase() }) }
        .joinToString(" ").trim()
    return name.equals(offline.name.trim(), ignoreCase = true)
}
