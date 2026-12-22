package io.github.nanunic9379.rideplan.cockpit

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * The four places of data at the edges of the map (#641): two at the top, two at the bottom. The
 * area in front of the turn arrow and the turn banner are never a slot.
 */
enum class RideSlot {
    TOP_START, TOP_END, BOTTOM_START, BOTTOM_END,
    ;

    /** The slot beside this one on the same edge: the one an [RideSize.EXTENDED] chip takes. */
    val partner: RideSlot
        get() = when (this) {
            TOP_START -> TOP_END
            TOP_END -> TOP_START
            BOTTOM_START -> BOTTOM_END
            BOTTOM_END -> BOTTOM_START
        }
}

/** How big a chip is drawn: the same three words as the launcher widget (Compact, Standard, Extended). */
enum class RideSize(val id: String) {
    /** Only the value. */
    COMPACT("compact"),

    /** Name and value: how the chips were always drawn. */
    STANDARD("standard"),

    /** Takes the slot beside it too, for a bigger figure. */
    EXTENDED("extended"),
    ;

    companion object {
        /** Anything unknown (an older or newer app) reads as [STANDARD]. */
        fun fromId(id: String?): RideSize = entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

/** What one slot holds: an item (null = empty) and its size. */
data class RideSlotConfig(val item: RideDisplayItem? = null, val size: RideSize = RideSize.STANDARD)

/** The four slots of one screen, in [RideSlot] order. Build it with [RideLayouts.normalize] when in doubt. */
data class RideScreenLayout(val slots: List<RideSlotConfig>) {
    operator fun get(slot: RideSlot): RideSlotConfig = slots.getOrElse(slot.ordinal) { RideSlotConfig() }

    /** The items shown, in slot order. */
    val items: List<RideDisplayItem> get() = slots.mapNotNull { it.item }
}

/** Where the rider can edit the screens: never while moving, and never during navigation. */
enum class RideEditLock { NONE, NAVIGATING, MOVING }

/** What the edit is locked by: navigation first (also at a red light), then movement. */
fun rideEditLock(navigating: Boolean, stopped: Boolean): RideEditLock = when {
    navigating -> RideEditLock.NAVIGATING
    !stopped -> RideEditLock.MOVING
    else -> RideEditLock.NONE
}

/**
 * Tells "stopped" from a speed reading: stopped means no speed of [thresholdKmh] or more for
 * [holdMs]. With no reading (no GPS, no ride detection running) nothing says the bike is moving,
 * so it counts as stopped. Before any fast reading it is stopped too: a slow first fix is no move.
 */
class RideStopDetector(private val thresholdKmh: Double = STOPPED_BELOW_KMH, private val holdMs: Long = STOPPED_FOR_MS) {
    private var lastFastAt: Long? = null

    /** Feeds one reading ([speedKmh] null = unknown) taken at [nowMs] and says whether the bike is stopped. */
    fun update(nowMs: Long, speedKmh: Double?): Boolean {
        if (speedKmh == null || !speedKmh.isFinite()) {
            lastFastAt = null
            return true
        }
        if (speedKmh >= thresholdKmh) lastFastAt = nowMs
        val fast = lastFastAt ?: return true
        return nowMs - fast >= holdMs
    }

    companion object {
        const val STOPPED_BELOW_KMH = 5.0
        const val STOPPED_FOR_MS = 4_000L
    }
}

/** The layouts: the defaults of the four screens and the rules that keep a layout valid. */
object RideLayouts {
    val SLOTS: List<RideSlot> = RideSlot.entries

    private fun layout(vararg items: RideDisplayItem?): RideScreenLayout =
        RideScreenLayout(items.map { RideSlotConfig(it) })

    /**
     * The factory layout of [profile]: it never changes, the rider edits a copy. The limit sign is
     * not placed here; while no slot holds it, the speed chip carries it as it always did.
     */
    fun default(profile: RideDisplayProfile): RideScreenLayout = when (profile) {
        RideDisplayProfile.ESSENTIAL -> layout(null, null, RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL)
        RideDisplayProfile.TOURING -> layout(RideDisplayItem.NEXT_STOP, RideDisplayItem.RANGE, RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL)
        RideDisplayProfile.SPORT -> layout(null, null, RideDisplayItem.SPEED, null)
        RideDisplayProfile.GROUP -> layout(null, null, RideDisplayItem.SPEED, RideDisplayItem.GROUP)
    }

    /** The "Start from" presets of the editor: the four screens and the city one. */
    enum class Preset { ESSENTIAL, TOURING, SPORT, GROUP, CITY }

    fun preset(preset: Preset): RideScreenLayout = when (preset) {
        Preset.ESSENTIAL -> default(RideDisplayProfile.ESSENTIAL)
        Preset.TOURING -> default(RideDisplayProfile.TOURING)
        Preset.SPORT -> default(RideDisplayProfile.SPORT)
        Preset.GROUP -> default(RideDisplayProfile.GROUP)
        Preset.CITY -> layout(RideDisplayItem.SPEED_LIMIT, null, RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL)
    }

    /** The slots hidden under an extended neighbour. Nothing is drawn or edited there. */
    fun covered(layout: RideScreenLayout): Set<RideSlot> =
        SLOTS.filter { layout[it].size == RideSize.EXTENDED && layout[it].item != null }.map { it.partner }.toSet()

    /**
     * A valid layout from any list: four slots (cut or padded), an item once only (the first slot
     * keeps it), an empty slot is standard size, and an extended slot empties the slot beside it
     * (when both are extended, the first wins).
     */
    fun normalize(layout: RideScreenLayout): RideScreenLayout {
        val seen = mutableSetOf<RideDisplayItem>()
        val slots = SLOTS.map { slot ->
            val c = layout[slot]
            val item = c.item?.takeIf { seen.add(it) }
            if (item == null) RideSlotConfig() else RideSlotConfig(item, c.size)
        }.toMutableList()
        for (slot in SLOTS) {
            val c = slots[slot.ordinal]
            if (c.size == RideSize.EXTENDED && c.item != null) {
                // The earlier slot of the pair owns it: an extended neighbour is emptied with the rest.
                slots[slot.partner.ordinal] = RideSlotConfig()
            }
        }
        return RideScreenLayout(slots)
    }

    /**
     * Puts [item] (null = empty) in [slot]. An item appears once: when it is already in another
     * slot, the two slots swap their items. A slot covered by an extended neighbour takes nothing.
     */
    fun place(layout: RideScreenLayout, slot: RideSlot, item: RideDisplayItem?): RideScreenLayout {
        val base = normalize(layout)
        if (slot in covered(base)) return base
        val from = item?.let { wanted -> SLOTS.firstOrNull { it != slot && base[it].item == wanted } }
        val slots = base.slots.toMutableList()
        val target = slots[slot.ordinal]
        if (from != null) {
            // Swap the items only: each slot keeps its own size.
            slots[from.ordinal] = slots[from.ordinal].copy(item = target.item)
        }
        slots[slot.ordinal] = target.copy(item = item)
        return normalize(RideScreenLayout(slots))
    }

    /** Sets the size of [slot]; empty or covered slots keep theirs. Extended empties the neighbour. */
    fun resize(layout: RideScreenLayout, slot: RideSlot, size: RideSize): RideScreenLayout {
        val base = normalize(layout)
        if (slot in covered(base) || base[slot].item == null) return base
        val slots = base.slots.toMutableList()
        slots[slot.ordinal] = slots[slot.ordinal].copy(size = size)
        if (size == RideSize.EXTENDED) slots[slot.partner.ordinal] = RideSlotConfig()
        return normalize(RideScreenLayout(slots))
    }

    /** Whether a chip is worth drawing now: speed, arrival and the limit always, the rest only with something to say. */
    fun visible(item: RideDisplayItem, snapshot: CockpitSnapshot): Boolean = when (item) {
        RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL, RideDisplayItem.SPEED_LIMIT -> true
        RideDisplayItem.NEXT_STOP -> snapshot.nextStop.state != CockpitState.UNAVAILABLE
        RideDisplayItem.RANGE -> snapshot.rangeLeftKm.state != CockpitState.UNAVAILABLE
        RideDisplayItem.GROUP -> snapshot.group.state != CockpitState.UNAVAILABLE
    }
}

/** One screen as the rider keeps it: a [layout] and whether the factory layout shows instead ("Use default screen"). */
data class RideScreenEntry(val layout: RideScreenLayout, val useDefault: Boolean = false)

/**
 * What the rider changed, for all bikes: one copy per screen, next to the untouched defaults.
 * [damaged] lists the screens whose saved copy could not be read: they ride on the default.
 */
class RideLayoutBook(
    val entries: Map<RideDisplayProfile, RideScreenEntry> = emptyMap(),
    val damaged: Set<RideDisplayProfile> = emptySet(),
) {
    /** The layout to draw: the rider's copy, else the default. A damaged copy never gets here. */
    fun layoutFor(profile: RideDisplayProfile): RideScreenLayout {
        val entry = entries[profile]
        return if (entry == null || entry.useDefault) RideLayouts.default(profile) else entry.layout
    }

    /** The rider's copy is the one drawn. */
    fun isCustom(profile: RideDisplayProfile): Boolean = entries[profile]?.useDefault == false

    /** The layout the editor starts from: the copy if there is one (also while switched off), else the default. */
    fun editable(profile: RideDisplayProfile): RideScreenLayout = entries[profile]?.layout ?: RideLayouts.default(profile)

    fun withLayout(profile: RideDisplayProfile, layout: RideScreenLayout): RideLayoutBook =
        RideLayoutBook(entries + (profile to RideScreenEntry(RideLayouts.normalize(layout), useDefault = false)), damaged - profile)

    fun withUseDefault(profile: RideDisplayProfile, useDefault: Boolean): RideLayoutBook {
        val entry = entries[profile] ?: RideScreenEntry(RideLayouts.default(profile))
        return RideLayoutBook(entries + (profile to entry.copy(useDefault = useDefault)), damaged - profile)
    }

    /** Back to the factory screen: the copy is deleted. */
    fun reset(profile: RideDisplayProfile): RideLayoutBook = RideLayoutBook(entries - profile, damaged - profile)

    fun resetAll(): RideLayoutBook = RideLayoutBook()

    /** The saved text: versioned, keys by screen id. */
    fun encode(): String {
        if (entries.isEmpty()) return ""
        val screens = JsonObject(
            entries.entries.associate { (profile, entry) ->
                profile.id to JsonObject(
                    mapOf(
                        "default" to JsonPrimitive(entry.useDefault),
                        "slots" to JsonArray(
                            RideSlot.entries.map { slot ->
                                val c = entry.layout[slot]
                                JsonObject(mapOf("i" to (c.item?.id?.let { JsonPrimitive(it) } ?: JsonNull), "s" to JsonPrimitive(c.size.id)))
                            },
                        ),
                    ),
                )
            },
        )
        return JsonObject(mapOf("v" to JsonPrimitive(VERSION), "screens" to screens)).toString()
    }

    companion object {
        const val VERSION = 1

        /**
         * Reads the saved text without ever failing: blank = nothing changed; text that is not a
         * layout file marks every screen damaged; one screen that is not readable marks only it. An
         * unknown item or size reads as empty or standard, an unknown screen or key is ignored, and
         * a newer version is read as far as it is understood.
         */
        fun decode(raw: String?): RideLayoutBook {
            if (raw.isNullOrBlank()) return RideLayoutBook()
            val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
                ?: return RideLayoutBook(damaged = RideDisplayProfile.entries.toSet())
            val screens = root["screens"] as? JsonObject
                ?: return if (root.containsKey("screens")) RideLayoutBook(damaged = RideDisplayProfile.entries.toSet()) else RideLayoutBook()
            val entries = mutableMapOf<RideDisplayProfile, RideScreenEntry>()
            val damaged = mutableSetOf<RideDisplayProfile>()
            for (profile in RideDisplayProfile.entries) {
                val element = screens[profile.id] ?: continue
                val entry = readEntry(element)
                if (entry == null) damaged += profile else entries[profile] = entry
            }
            return RideLayoutBook(entries, damaged)
        }

        private fun readEntry(element: JsonElement): RideScreenEntry? {
            val obj = element as? JsonObject ?: return null
            val slots = obj["slots"] as? JsonArray ?: return null
            val configs = slots.map { slot ->
                val s = slot as? JsonObject
                val itemId = (s?.get("i") as? JsonPrimitive)?.contentOrNull
                RideSlotConfig(
                    item = RideDisplayItem.entries.firstOrNull { it.id == itemId },
                    size = RideSize.fromId((s?.get("s") as? JsonPrimitive)?.contentOrNull),
                )
            }
            val useDefault = (obj["default"] as? JsonPrimitive)?.booleanOrNull ?: false
            return RideScreenEntry(RideLayouts.normalize(RideScreenLayout(configs)), useDefault)
        }
    }
}
