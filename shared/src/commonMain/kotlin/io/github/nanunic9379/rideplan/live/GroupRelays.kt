package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Relays

/**
 * The relays a group's live positions use (#966). An invite carries no relays, so two riders with
 * different relay lists could end up with none in common and never hear each other. Every group
 * therefore uses the app's default relays (the same for every rider) plus the rider's own:
 * whatever either rider has set, they always share the defaults.
 */
object GroupRelays {
    /**
     * [own] (the rider's relays) with the defaults added, normalised and without repeats; the rider's
     * own come first. Empty when [own] is empty: a rider who has no relay at all has live sharing off
     * on purpose, and the defaults are not contacted behind their back.
     */
    fun forGroup(own: List<String>): List<String> {
        val mine = own.mapNotNull(Relays::normalize).distinct()
        if (mine.isEmpty()) return emptyList()
        return (mine + Relays.DEFAULTS.map { it.url }).distinct()
    }
}
