package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.profile.PhotoSpot
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** What one search of the visible map found. */
data class ExploreSearch(
    val rides: List<ExploreRide>,
    /** Relays that replied, of [asked]. */
    val answered: Int,
    val asked: Int,
    /** The map shows too much for one search: nothing was asked. */
    val tooWide: Boolean = false,
)

/** What the list needs to show next to a ride. */
data class ExploreExtras(
    val authors: Map<String, AuthorProfile> = emptyMap(),
    val ratings: Map<String, RatingSummary> = emptyMap(),
)

fun NostrService.setExploreRides(on: Boolean) = store.update { it.copy(exploreRides = on) }

/**
 * The rides published in the area [bounds], on the rider's own relays only: one REQ per relay with
 * the `#g` cells of the map (#98). Only events with a valid signature count; muted and hidden rides
 * are left out, the same ride from several relays counts once.
 */
suspend fun NostrService.searchRides(bounds: GeoBounds): ExploreSearch {
    val relays = data.relays
    if (!data.exploreOn) return ExploreSearch(emptyList(), 0, 0)
    val query = ExploreArea.query(bounds) as? ExploreArea.Query.Cells ?: return ExploreSearch(emptyList(), 0, relays.size, tooWide = true)
    if (relays.isEmpty()) return ExploreSearch(emptyList(), 0, 0)
    // The cells of the view and their parents in two requests: rides tagged only with a wider parent
    // cell, most of them outside the view, cannot crowd out the local ones within one limit.
    fun filterFor(cells: List<String>) = NostrFilter(kinds = listOf(RideEvent.KIND), tags = mapOf("g" to cells), limit = SEARCH_LIMIT)
    val (local, wide) = coroutineScope {
        val wide = query.parents.takeIf { it.isNotEmpty() }?.let { async { fetchVerified(filterFor(it), relays, SEARCH_LIMIT) } }
        fetchVerified(filterFor(query.cells), relays, SEARCH_LIMIT) to wide?.await()
    }
    val events = (local.first + wide?.first.orEmpty()).distinctBy { it.id }
    val answered = maxOf(local.second, wide?.second ?: 0)
    val allowed = events.filter { contentFilter.reasonFor(it.id, it.pubkey) == null }
    val rides = allowed.mapNotNull(ExploreRides::fromEvent)
        .filter { contentFilter.reasonFor(it.coordinate, it.pubkey) == null }
    return ExploreSearch(ExploreRides.inArea(ExploreRides.dedupe(rides), bounds), answered, relays.size)
}

/**
 * Nicknames, bikes and votes of the listed [rides], each in one request to the relays. Nicknames are
 * only read while "Show the author" is on; votes only while ratings are on.
 */
suspend fun NostrService.exploreExtras(rides: List<ExploreRide>): ExploreExtras {
    val data = data
    if (!data.exploreOn || rides.isEmpty()) return ExploreExtras()
    val relays = data.relays
    if (relays.isEmpty()) return ExploreExtras()
    val authors = if (data.showAuthors) exploreAuthors(rides.map { it.pubkey }.distinct().take(MAX_AUTHORS_PER_SEARCH), relays) else emptyMap()
    val ratings = if (data.ratings) exploreRatings(rides, relays) else emptyMap()
    return ExploreExtras(authors, ratings)
}

private suspend fun NostrService.exploreAuthors(pubkeys: List<String>, relays: List<String>): Map<String, AuthorProfile> {
    val now = nowMs()
    val known = pubkeys.mapNotNull { k -> data.authorFor(k)?.takeIf { now - it.fetchedAt < AUTHOR_FRESH_MS } }.associateBy { it.pubkey }
    val missing = pubkeys.filter { it !in known }
    if (missing.isEmpty()) return known
    val (events, _) = fetchVerified(NostrFilter(kinds = listOf(ProfileEvent.KIND), authors = missing, limit = missing.size * 3), relays, missing.size * 3)
    val fresh = events.filter { it.pubkey in missing }
        .groupBy { it.pubkey }
        .mapNotNull { (_, list) -> list.sortedByDescending { it.createdAt }.firstNotNullOfOrNull { ProfileEvent.parse(it, now) } }
    if (fresh.isNotEmpty()) store.update { d -> fresh.fold(d) { acc, a -> acc.withAuthor(a) } }
    // Cached ones, even old, still beat nothing when relays did not answer.
    val stale = missing.filter { k -> fresh.none { it.pubkey == k } }.mapNotNull { data.authorFor(it) }
    return (known.values + fresh + stale).associateBy { it.pubkey }
}

private suspend fun NostrService.exploreRatings(rides: List<ExploreRide>, relays: List<String>): Map<String, RatingSummary> {
    val coordinates = rides.map { it.coordinate }.take(MAX_RATING_COORDINATES)
    val (events, _) = fetchVerified(
        NostrFilter(kinds = listOf(RatingEvent.KIND), tags = mapOf("a" to coordinates), limit = RATING_LIMIT),
        relays,
        RATING_LIMIT,
    )
    val filter = contentFilter
    val shown = events.filter(filter::allow)
    val me = data.signer?.pubkey
    return rides.take(MAX_RATING_COORDINATES).mapNotNull { ride ->
        val ratings = shown.mapNotNull { RatingEvent.parse(it, ride.address) }
        if (ratings.isEmpty()) null else ride.coordinate to RideRatings.summarize(ratings, emptySet(), me)
    }.toMap()
}

/**
 * The precision-5 cells that hold a photo spot near one of [rides] (#98 "Only with photos"): one
 * request for the cells of every ride. A spot counts when it is in the same cell as a stop.
 */
suspend fun NostrService.exploreRidesWithPhotos(rides: List<ExploreRide>): Set<String> {
    if (!data.exploreOn || rides.isEmpty()) return emptySet()
    val relays = data.relays.takeIf { it.isNotEmpty() } ?: return emptySet()
    val cells = ExploreRides.photoCellsFor(rides)
    if (cells.isEmpty()) return emptySet()
    val (events, _) = fetchVerified(
        NostrFilter(kinds = listOf(PhotoSpotEvent.KIND), tags = mapOf("g" to cells), limit = PHOTO_LIMIT),
        relays,
        PHOTO_LIMIT,
    )
    return events.filter { contentFilter.reasonFor(it.id, it.pubkey) == null }
        .mapNotNull(PhotoSpotEvent::parse)
        .mapTo(mutableSetOf()) { spot: PhotoSpot -> Geohash.encode(io.github.nanunic9379.rideplan.ride.LatLon(spot.lat, spot.lon), ExploreRides.PHOTO_PRECISION) }
}

private const val SEARCH_LIMIT = 200
private const val MAX_AUTHORS_PER_SEARCH = 50
private const val MAX_RATING_COORDINATES = 50
private const val RATING_LIMIT = 500
private const val PHOTO_LIMIT = 200
private const val AUTHOR_FRESH_MS = 24L * 60 * 60 * 1000
