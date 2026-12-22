package io.github.nanunic9379.rideplan.cockpit

/**
 * The profiles of the Ride Display (#638, #639). They change only the small layer of data on the
 * edges of the map: the map with the route stays full screen in every profile.
 * [id] is what the settings store; an unknown id reads as [ESSENTIAL].
 */
enum class RideDisplayProfile(val id: String) {
    /** Turn banner, speed and arrival. */
    ESSENTIAL("essential"),

    /** Adds the next stop and the range. */
    TOURING("touring"),

    /** A big speed and the limit. Lean angle and curves are not shown: the app has no live source for them. */
    SPORT("sport"),

    /** Speed and the riders of the group; offered only during a group ride. */
    GROUP("group"),
    ;

    companion object {
        /** The profile stored as [id]; anything unknown (an old or newer app, a damaged file) is [ESSENTIAL]. */
        fun fromId(id: String?): RideDisplayProfile = entries.firstOrNull { it.id == id } ?: ESSENTIAL
    }
}

/**
 * A piece of data the Ride Display can draw as a chip at the edge of the map. [id] is what the
 * saved layouts store (#641). [SPEED_LIMIT] is the round sign alone; while no slot holds it, the
 * speed chip carries it as before.
 */
enum class RideDisplayItem(val id: String) {
    SPEED("speed"), ARRIVAL("arrival"), NEXT_STOP("next_stop"), RANGE("range"), GROUP("group"), SPEED_LIMIT("speed_limit"),
}

/** How a chip is drawn: always also with words, never by colour alone. */
enum class ChipState {
    /** Known, fresh and measured. */
    FRESH,

    /** Calculated, not measured: "~" and the word "estimate". */
    ESTIMATED,

    /** Old: dashed border and "seen N min ago". */
    STALE,

    /** Not known: "—" and the word "unavailable". */
    UNAVAILABLE,
}

/** What a chip must look like for this value. An error reads as unavailable. */
fun CockpitValue<*>.chipState(): ChipState = when (state) {
    CockpitState.AVAILABLE -> if (estimated) ChipState.ESTIMATED else ChipState.FRESH
    CockpitState.STALE -> ChipState.STALE
    CockpitState.UNAVAILABLE, CockpitState.ERROR -> ChipState.UNAVAILABLE
}

/** Which profiles are offered, and which data each one draws. */
object RideDisplayLayout {
    /** The profiles to offer: the group one only during a group ride. */
    fun profiles(groupActive: Boolean): List<RideDisplayProfile> =
        RideDisplayProfile.entries.filter { it != RideDisplayProfile.GROUP || groupActive }

    /** The profile really drawn: a stored group profile without a group ride falls back to Essential. */
    fun effective(profile: RideDisplayProfile, groupActive: Boolean): RideDisplayProfile =
        if (profile == RideDisplayProfile.GROUP && !groupActive) RideDisplayProfile.ESSENTIAL else profile

    /**
     * The chips of [profile], in the order they are drawn. Speed and arrival always show, with
     * "—" when unknown; the next stop, the range and the group show only when there is something
     * to say (a route without stops or a bike without range gets no empty chip).
     */
    fun items(profile: RideDisplayProfile, snapshot: CockpitSnapshot): List<RideDisplayItem> = when (profile) {
        RideDisplayProfile.ESSENTIAL -> listOf(RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL)
        RideDisplayProfile.TOURING -> buildList {
            add(RideDisplayItem.SPEED)
            add(RideDisplayItem.ARRIVAL)
            if (snapshot.nextStop.state != CockpitState.UNAVAILABLE) add(RideDisplayItem.NEXT_STOP)
            if (snapshot.rangeLeftKm.state != CockpitState.UNAVAILABLE) add(RideDisplayItem.RANGE)
        }
        RideDisplayProfile.SPORT -> listOf(RideDisplayItem.SPEED)
        RideDisplayProfile.GROUP -> buildList {
            add(RideDisplayItem.SPEED)
            if (snapshot.group.state != CockpitState.UNAVAILABLE) add(RideDisplayItem.GROUP)
        }
    }
}
