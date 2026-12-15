package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min

/**
 * Real elements the guided tour (#295) can point at. Each one marks itself with
 * [Modifier.tourTarget]; when it is not on screen the step shows a card instead.
 */
enum class TourTarget { NEW_RIDE, PLAN, NAVIGATE, SHARE, GARAGE, LAYERS }

/**
 * Where the tour targets are, in window coordinates. Elements report their bounds only while the
 * tour is [active], so outside the tour the modifier costs one boolean read per layout.
 */
@Stable
class TourTargets {
    private class Entry(val owner: Any, val bounds: Rect, val requester: BringIntoViewRequester)

    private val entries = mutableStateMapOf<TourTarget, Entry>()

    var active by mutableStateOf(false)

    internal fun place(target: TourTarget, owner: Any, bounds: Rect, requester: BringIntoViewRequester) {
        val old = entries[target]
        if (old == null || old.owner !== owner || old.bounds != bounds) entries[target] = Entry(owner, bounds, requester)
    }

    internal fun remove(target: TourTarget, owner: Any) {
        if (entries[target]?.owner === owner) entries.remove(target)
    }

    /** Bounds in the window, clipped by the parents (a row scrolled away has none), or null. */
    fun bounds(target: TourTarget): Rect? = entries[target]?.bounds

    /**
     * Waits until [target] has bounds and they stay the same for [frames] frames in a row (its page
     * is up and no longer moving), for [timeoutMs] at most. Frame by frame, never a fixed delay:
     * a target already in place costs a couple of frames. Returns the bounds, or null if it never showed.
     */
    suspend fun awaitStable(target: TourTarget, timeoutMs: Long, frames: Int = 2): Rect? {
        withTimeoutOrNull(timeoutMs) {
            var last: Rect? = null
            var same = 0
            while (same < frames) {
                withFrameNanos { }
                val now = bounds(target)
                same = if (now != null && now == last) same + 1 else 0
                last = now
            }
        }
        return bounds(target)
    }

    /** Scrolls the target into view when it sits in a scrolling list or page. */
    suspend fun bringIntoView(target: TourTarget) {
        runCatching { entries[target]?.requester?.bringIntoView() }
    }
}

/** The registry of the tour on screen; null outside [io.github.nanunic9379.rideplan.App]. */
val LocalTourTargets = staticCompositionLocalOf<TourTargets?> { null }

/** Marks this element as [target] of the guided tour: the tour can light it up. */
fun Modifier.tourTarget(target: TourTarget): Modifier = composed {
    val targets = LocalTourTargets.current ?: return@composed Modifier
    val owner = remember { Any() }
    val requester = remember { BringIntoViewRequester() }
    DisposableEffect(targets, target) { onDispose { targets.remove(target, owner) } }
    Modifier
        .bringIntoViewRequester(requester)
        .onGloballyPositioned { if (targets.active) targets.place(target, owner, it.boundsInWindow(), requester) }
}

/**
 * Where the callout of a spotlight step goes: next to the lit element, never over it. Pure, so it
 * is tested without a screen.
 */
object TourPlacement {
    enum class Side { BELOW, ABOVE, RIGHT, LEFT }

    class Placement(val side: Side, val x: Int, val y: Int, val width: Int, val maxHeight: Int)

    /**
     * [hole]: the lit element (with its ring) in the overlay's pixels. [heightFor]: the height the
     * callout needs at a given width. The first side where it fits whole wins, below first; when
     * none does (landscape with a large font) the roomiest side is used and the callout scrolls,
     * still without covering the element.
     */
    fun place(
        hole: IntRect,
        screen: IntSize,
        margin: Int,
        gap: Int,
        minWidth: Int,
        maxWidth: Int,
        heightFor: (Int) -> Int,
    ): Placement {
        val regions = listOf(
            Side.BELOW to IntRect(0, hole.bottom + gap, screen.width, screen.height),
            Side.ABOVE to IntRect(0, 0, screen.width, hole.top - gap),
            Side.RIGHT to IntRect(hole.right + gap, 0, screen.width, screen.height),
            Side.LEFT to IntRect(0, 0, hole.left - gap, screen.height),
        )
        fun widthIn(r: IntRect) = min(maxWidth, r.width - 2 * margin)
        fun roomIn(r: IntRect) = r.height - 2 * margin
        val fit = regions.firstOrNull { (_, r) ->
            val w = widthIn(r)
            w >= minWidth && roomIn(r) > 0 && heightFor(w) <= roomIn(r)
        }
        val (side, region) = fit ?: regions.filter { widthIn(it.second) > 0 && roomIn(it.second) > 0 }
            .maxByOrNull { (_, r) -> widthIn(r).toLong() * roomIn(r) }
            ?: (Side.BELOW to IntRect(0, 0, screen.width, screen.height))
        val width = max(1, widthIn(region))
        val room = max(1, roomIn(region))
        val height = min(heightFor(width), room)
        val x = (hole.center.x - width / 2).coerceIn(region.left + margin, max(region.left + margin, region.right - margin - width))
        val y = when (side) {
            Side.BELOW -> region.top
            Side.ABOVE -> region.bottom - height
            Side.RIGHT, Side.LEFT -> (hole.center.y - height / 2)
                .coerceIn(region.top + margin, max(region.top + margin, region.bottom - margin - height))
        }.coerceAtLeast(0)
        return Placement(side, x, y, width, room)
    }
}
