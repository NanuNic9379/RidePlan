package io.github.nanunic9379.rideplan.nav

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_warnings_more
import io.github.nanunic9379.rideplan.ui.Touch
import org.jetbrains.compose.resources.stringResource

/**
 * The warnings the navigation screen can show under the turn banner (#522), most urgent first:
 * the order of the entries is the priority. [safety] ones are never hidden behind a less urgent
 * one, and the rider cannot cycle them away. (The crash alarm is a full-screen dialog over
 * everything and never part of this list.)
 */
enum class NavWarning(val safety: Boolean) {
    SPEED_CAMERA(true),
    AVERAGE_SPEED(true),
    LOW_RANGE(true),
    ZTL(false),

    /** A reported road condition ahead (#735): below the cameras, above the group and break warnings. */
    ROAD_CONDITION(false),
    FRIEND(false),
    DETOUR(false),
    BREAK(false),
    SUNSET(false),

    /** The cold or ice point of the forecast is within 25 km ahead (#231). */
    COLD(false),
    SHARE_STOPPED(false),
    /** The next cheap fill-up (#743): information, never urgent, the last to be shown. */
    CHEAP_FUEL(false),
}

/** Which of several warnings is on screen: one at a time, the most urgent first. */
object NavWarningPriority {
    /** The active warnings, most urgent first. */
    fun ordered(active: Set<NavWarning>): List<NavWarning> = active.sortedBy { it.ordinal }

    /**
     * The warning to show. While a safety warning is active the most urgent one is always shown;
     * otherwise [cycle] (the rider's taps on "+N") walks through the list, 0 being the most urgent.
     */
    fun pick(active: Set<NavWarning>, cycle: Int = 0): NavWarning? {
        val list = ordered(active)
        if (list.isEmpty()) return null
        if (list.first().safety) return list.first()
        return list[cycle.mod(list.size)]
    }

    /** How many warnings wait behind the shown one. */
    fun hidden(active: Set<NavWarning>): Int = (active.size - 1).coerceAtLeast(0)

    /** Whether a tap on "+N" can change what is shown: never while a safety warning is up. */
    fun canCycle(active: Set<NavWarning>): Boolean = active.size > 1 && !ordered(active).first().safety
}

/** The warnings on screen right now; the banners report in, one is shown. */
@Stable
class NavWarnings {
    private val counts = mutableStateMapOf<NavWarning, Int>()
    private var cycle by mutableIntStateOf(0)

    val active: Set<NavWarning> get() = counts.filterValues { it > 0 }.keys
    val shown: NavWarning? get() = NavWarningPriority.pick(active, cycle)
    val hidden: Int get() = NavWarningPriority.hidden(active)
    val canCycle: Boolean get() = NavWarningPriority.canCycle(active)

    internal fun report(w: NavWarning) {
        counts[w] = (counts[w] ?: 0) + 1
        if (counts[w] == 1) cycle = 0
    }

    internal fun clear(w: NavWarning) {
        val n = (counts[w] ?: 0) - 1
        if (n <= 0) {
            counts.remove(w)
            cycle = 0
        } else {
            counts[w] = n
        }
    }

    fun next() {
        cycle += 1
    }
}

val LocalNavWarnings = compositionLocalOf<NavWarnings?> { null }

/** Wraps a banner's card: it reports itself and is drawn only when it is the warning to show. */
@Composable
fun NavWarningSlot(kind: NavWarning, content: @Composable () -> Unit) {
    val warnings = LocalNavWarnings.current
    if (warnings == null) {
        content()
        return
    }
    DisposableEffect(warnings, kind) {
        warnings.report(kind)
        onDispose { warnings.clear(kind) }
    }
    if (warnings.shown == kind) content()
}

/** "+2": more warnings wait; a tap shows the next one (not while a safety warning is up). */
@Composable
fun NavWarningsMore(warnings: NavWarnings, modifier: Modifier = Modifier) {
    val n = warnings.hidden
    if (n <= 0) return
    val description = stringResource(Res.string.nav_warnings_more, n)
    Surface(
        onClick = warnings::next,
        enabled = warnings.canCycle,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(top = 6.dp).heightIn(min = Touch.Glove).semantics { contentDescription = description },
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("+$n", style = MaterialTheme.typography.titleMedium)
        }
    }
}
