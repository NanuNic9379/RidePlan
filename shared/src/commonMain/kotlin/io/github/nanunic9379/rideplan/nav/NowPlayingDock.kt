package io.github.nanunic9379.rideplan.nav

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where the music bubble of the Ride Display may rest (#836). Pure geometry in dp, no Compose: the
 * layout reports the rectangles it uses (banner, chips, speed limit, controls, arrow area) and
 * this file turns them into docks, the spots the bubble snaps to.
 */
internal data class DockRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun inflate(by: Float) = DockRect(left - by, top - by, right + by, bottom + by)

    fun intersects(o: DockRect): Boolean = left < o.right && right > o.left && top < o.bottom && bottom > o.top

    fun contains(o: DockRect): Boolean = o.left >= left && o.right <= right && o.top >= top && o.bottom <= bottom
}

/** Where the open bar of a dock sits: its top edge, and whether it grows to the left (the cover is at the right end). */
internal data class BarSpot(val y: Float, val end: Boolean)

/** A resting place: the top-left corner of the 64 dp bubble, and where its bar opens. */
internal data class Dock(val x: Float, val y: Float, val bar: BarSpot) {
    val centerX: Float get() = x + NowPlayingDock.BUBBLE / 2
    val centerY: Float get() = y + NowPlayingDock.BUBBLE / 2
}

internal object NowPlayingDock {
    /** The folded bubble, and the height of the open bar. */
    const val BUBBLE = 64f

    /** Every element of the layout keeps this much room around it. */
    const val CLEAR = 8f

    /** How far the bar may slide up or down from its dock to find a clear row. */
    const val MAX_SLIDE = 160f

    /** Dragging needs the bike to be slower than this. */
    const val DRAG_MAX_KMH = 10.0

    /** The release velocity is projected this far ahead to choose the dock. */
    const val FLING_SECONDS = 0.12f

    /** A free stretch along an edge at least this long (three bubbles) also gets a dock in its middle. */
    private const val RUN_FOR_MIDDLE = BUBBLE * 3

    /** The zones as the bubble must see them: every element grown by [CLEAR]. */
    fun keepClear(zones: List<DockRect>): List<DockRect> = zones.map { it.inflate(CLEAR) }

    /** The bar of a bubble at [x]: it starts at the bubble and grows right, or ends at it and grows left. */
    fun barRect(x: Float, y: Float, barWidth: Float, end: Boolean): DockRect =
        if (end) DockRect(x + BUBBLE - barWidth, y, x + BUBBLE, y + BUBBLE) else DockRect(x, y, x + barWidth, y + BUBBLE)

    private fun fits(clear: List<DockRect>, area: DockRect, r: DockRect) = area.contains(r) && clear.none { it.intersects(r) }

    /**
     * The row where the bar of a bubble at ([x], [y]) fits: its own row first, then the nearest row
     * within [MAX_SLIDE], on the bubble's own side before the other one. Null: it cannot open here.
     */
    fun barRow(clear: List<DockRect>, area: DockRect, x: Float, y: Float, barWidth: Float): BarSpot? {
        val ownEnd = x + BUBBLE / 2 > (area.left + area.right) / 2
        for (end in listOf(ownEnd, !ownEnd)) {
            if (fits(clear, area, barRect(x, y, barWidth, end))) return BarSpot(y, end)
            var d = 1
            while (d <= MAX_SLIDE.toInt()) {
                for (yy in floatArrayOf(y - d, y + d)) {
                    if (fits(clear, area, barRect(x, yy, barWidth, end))) return BarSpot(yy, end)
                }
                d += 1
            }
        }
        return null
    }

    /**
     * The docks of a layout: the corners of the free spaces that can hold the bubble (next to an
     * element or to the edge of the screen), plus the middle of a free run of three bubbles or more
     * along an edge. A dock whose bar cannot open, even after sliding, is dropped. [edge] is the
     * room kept to the screen's edge; [barWidth] is already clamped to the screen.
     */
    fun docks(zones: List<DockRect>, screen: DockRect, barWidth: Float, edge: Float = 0f): List<Dock> {
        val clear = keepClear(zones)
        val area = DockRect(screen.left + edge, screen.top + edge, screen.right - edge, screen.bottom - edge)
        if (area.width < BUBBLE || area.height < BUBBLE) return emptyList()
        val minX = area.left
        val maxX = area.right - BUBBLE
        val minY = area.top
        val maxY = area.bottom - BUBBLE
        val xs = mutableSetOf(minX, maxX)
        val ys = mutableSetOf(minY, maxY)
        for (z in clear) {
            xs += z.right; xs += z.left - BUBBLE
            ys += z.bottom; ys += z.top - BUBBLE
        }
        fun freeAt(x: Float, y: Float) = x in minX..maxX && y in minY..maxY && fits(clear, area, DockRect(x, y, x + BUBBLE, y + BUBBLE))
        val found = LinkedHashSet<Pair<Float, Float>>()
        // A corner: blocked on one side in each direction, so that the bubble could not slide further.
        fun corner(x: Float, y: Float) = (!freeAt(x, y - 1f) || !freeAt(x, y + 1f)) && (!freeAt(x - 1f, y) || !freeAt(x + 1f, y))
        for (x in xs) for (y in ys) if (freeAt(x, y) && corner(x, y)) found += x to y
        // The middle of a long free run along the two side edges.
        for (x in listOf(minX, maxX)) {
            var y = minY
            while (y <= maxY) {
                if (!freeAt(x, y)) { y += 1f; continue }
                val start = y
                while (y + 1f <= maxY && freeAt(x, y + 1f)) y += 1f
                if (y - start + BUBBLE >= RUN_FOR_MIDDLE) found += x to ((start + y) / 2f).roundToInt().toFloat()
                y += 1f
            }
        }
        fun touchesEdge(p: Pair<Float, Float>) = p.first == minX || p.first == maxX || p.second == minY || p.second == maxY
        val order = found.sortedWith(compareBy({ if (touchesEdge(it)) 0 else 1 }, { it.second }, { it.first }))
        val kept = ArrayList<Dock>()
        for ((x, y) in order) {
            val edgeDock = touchesEdge(x to y)
            val apart = kept.all {
                val dx = abs(it.x - x)
                val dy = abs(it.y - y)
                max(dx, dy) >= BUBBLE && (edgeDock || dx * dx + dy * dy >= MIN_GAP * MIN_GAP)
            }
            if (!apart) continue
            val bar = barRow(clear, area, x, y, barWidth) ?: continue
            kept += Dock(x, y, bar)
        }
        return kept.sortedWith(compareBy({ it.y }, { it.x }))
    }

    /** Free-standing docks (not on an edge) keep at least this far from each other. */
    private const val MIN_GAP = 120f

    /** The first dock under the banner on the start side: where a bubble that was never moved rests. */
    fun default(docks: List<Dock>, screen: DockRect): Dock? {
        val mid = (screen.left + screen.right) / 2
        return docks.filter { it.centerX < mid }.minWithOrNull(compareBy({ it.y }, { it.x })) ?: docks.firstOrNull()
    }

    /**
     * The dock a bubble released at [x], [y] (its top-left corner) goes to. [vx], [vy] is the release
     * velocity in dp/s: the point is projected [FLING_SECONDS] ahead, so a flick reaches further.
     */
    fun nearest(docks: List<Dock>, x: Float, y: Float, vx: Float = 0f, vy: Float = 0f): Dock? {
        val px = x + vx * FLING_SECONDS
        val py = y + vy * FLING_SECONDS
        return docks.minByOrNull { (it.x - px) * (it.x - px) + (it.y - py) * (it.y - py) }
    }

    /** The dock after [current] in the list, and back to the first: the TalkBack action that needs no drag. */
    fun next(docks: List<Dock>, current: Dock?): Dock? {
        if (docks.isEmpty()) return null
        val i = docks.indexOfFirst { current != null && abs(it.x - current.x) < 1f && abs(it.y - current.y) < 1f }
        return docks[(i + 1) % docks.size]
    }

    /** The dock centre as screen fractions, "0.123:0.456", for the settings. */
    fun encode(dock: Dock, screenWidth: Float, screenHeight: Float): String =
        "${fraction(dock.centerX / screenWidth)}:${fraction(dock.centerY / screenHeight)}"

    /** The centre in dp the saved text stands for on a screen of this size; null for no or broken text. */
    fun decode(saved: String, screenWidth: Float, screenHeight: Float): Pair<Float, Float>? {
        val parts = saved.split(':')
        if (parts.size != 2) return null
        val fx = parts[0].toFloatOrNull() ?: return null
        val fy = parts[1].toFloatOrNull() ?: return null
        if (fx !in 0f..1f || fy !in 0f..1f) return null
        return fx * screenWidth to fy * screenHeight
    }

    /** The dock a saved position goes to on this layout: the nearest valid one, or the default. */
    fun restore(docks: List<Dock>, screen: DockRect, saved: String): Dock? {
        val c = decode(saved, screen.width, screen.height) ?: return default(docks, screen)
        return nearest(docks, c.first - BUBBLE / 2, c.second - BUBBLE / 2) ?: default(docks, screen)
    }

    private fun fraction(v: Float): String {
        val m = (min(1f, max(0f, v)) * 1000f).roundToInt()
        return "${m / 1000}.${(m % 1000).toString().padStart(3, '0')}"
    }
}
