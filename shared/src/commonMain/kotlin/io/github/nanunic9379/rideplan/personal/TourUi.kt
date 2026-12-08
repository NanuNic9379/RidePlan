package io.github.nanunic9379.rideplan.personal

import androidx.compose.animation.core.animateRectAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.tour_back
import io.github.nanunic9379.rideplan.resources.tour_crash_text
import io.github.nanunic9379.rideplan.resources.tour_crash_title
import io.github.nanunic9379.rideplan.resources.tour_curve_text
import io.github.nanunic9379.rideplan.resources.tour_curve_title
import io.github.nanunic9379.rideplan.resources.tour_done
import io.github.nanunic9379.rideplan.resources.tour_garage_text
import io.github.nanunic9379.rideplan.resources.tour_garage_title
import io.github.nanunic9379.rideplan.resources.tour_group_text
import io.github.nanunic9379.rideplan.resources.tour_group_title
import io.github.nanunic9379.rideplan.resources.tour_navigate_text
import io.github.nanunic9379.rideplan.resources.tour_navigate_title
import io.github.nanunic9379.rideplan.resources.tour_new_ride_text
import io.github.nanunic9379.rideplan.resources.tour_new_ride_title
import io.github.nanunic9379.rideplan.resources.tour_next
import io.github.nanunic9379.rideplan.resources.tour_offer_later
import io.github.nanunic9379.rideplan.resources.tour_offer_start
import io.github.nanunic9379.rideplan.resources.tour_offer_text
import io.github.nanunic9379.rideplan.resources.tour_offer_title
import io.github.nanunic9379.rideplan.resources.tour_offline_text
import io.github.nanunic9379.rideplan.resources.tour_offline_title
import io.github.nanunic9379.rideplan.resources.tour_outing_text
import io.github.nanunic9379.rideplan.resources.tour_outing_title
import io.github.nanunic9379.rideplan.resources.tour_plan_text
import io.github.nanunic9379.rideplan.resources.tour_plan_title
import io.github.nanunic9379.rideplan.resources.tour_progress
import io.github.nanunic9379.rideplan.resources.tour_reopen_hint
import io.github.nanunic9379.rideplan.resources.tour_report_text
import io.github.nanunic9379.rideplan.resources.tour_report_title
import io.github.nanunic9379.rideplan.resources.tour_search_text
import io.github.nanunic9379.rideplan.resources.tour_search_title
import io.github.nanunic9379.rideplan.resources.tour_share_text
import io.github.nanunic9379.rideplan.resources.tour_share_title
import io.github.nanunic9379.rideplan.resources.tour_skip
import io.github.nanunic9379.rideplan.resources.tour_stats_text
import io.github.nanunic9379.rideplan.resources.tour_stats_title
import io.github.nanunic9379.rideplan.resources.tour_open
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.ui.reducedMotion
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The steps of the guided tour (#295), in order. [key] is the middle part of its strings
 * (`tour_<key>_title`, `tour_<key>_text`), checked in every language by a test.
 *
 * A step with a [target] lights up that element on the real screen, after switching to [page] when
 * one is given; when the element is not on screen it shows a card instead, with [mock] (or the
 * icon) in place of the real thing. Steps without a target always show the card: the features they
 * explain live deeper in the app (an outing, its curves) and the tour must not open or change them.
 */
enum class TourStep(val key: String, val target: TourTarget?, val page: Page?, val mock: TourMock?) {
    NEW_RIDE("new_ride", TourTarget.NEW_RIDE, Page.HOME, null),
    SEARCH("search", TourTarget.RIDES_SEARCH, Page.HOME, null),
    PLAN("plan", TourTarget.PLAN, Page.MAP, TourMock.PLAN),
    NAVIGATE("navigate", TourTarget.NAVIGATE, null, TourMock.RIDE_SHEET),
    OFFLINE("offline", TourTarget.READY_OFFLINE, null, TourMock.RIDE_SHEET),
    SHARE("share", TourTarget.SHARE, null, TourMock.RIDE_SHEET),
    GROUP("group", null, null, TourMock.GROUP),
    GARAGE("garage", TourTarget.GARAGE, Page.YOU, null),
    OUTING("outing", null, null, TourMock.OUTING),
    CURVE("curve", null, null, TourMock.CURVE),
    STATS("stats", null, null, TourMock.STATS),
    REPORT("report", null, null, TourMock.REPORT),
    CRASH("crash", null, null, TourMock.CRASH),
}

/** When the guided tour is offered and how each step shows. */
object TourCatalog {
    /**
     * The offer shows once, right after the welcome ([pending]). It waits while the What's New
     * dialog is up (never both in one start) and never shows during navigation.
     */
    fun shouldOffer(pending: Boolean, whatsNewOpen: Boolean, navigating: Boolean, tourOpen: Boolean): Boolean =
        pending && !whatsNewOpen && !navigating && !tourOpen

    /** How a step shows. */
    sealed interface View {
        /** The real element, lit up, with the callout beside it. */
        data class Spotlight(val target: TourTarget) : View

        /** A card in the middle of the screen, with a mock-up when there is one. */
        data class Card(val mock: TourMock?) : View
    }

    /** A step lights up its target only when the target is on screen: never a hole over nothing. */
    fun view(step: TourStep, targetVisible: Boolean): View {
        val target = step.target
        return if (target != null && targetVisible) View.Spotlight(target) else View.Card(step.mock)
    }

    /**
     * A target counts as visible when it has some size and lies, at least in part, on the overlay
     * of size [screen]. Bounds are already clipped by scrolling parents.
     */
    fun visible(bounds: Rect?, screen: IntSize, minSide: Float): Boolean =
        bounds != null && bounds.width >= minSide && bounds.height >= minSide &&
            bounds.right > 0f && bounds.bottom > 0f && bounds.left < screen.width && bounds.top < screen.height
}

private val TourStep.title: StringResource
    get() = when (this) {
        TourStep.NEW_RIDE -> Res.string.tour_new_ride_title
        TourStep.SEARCH -> Res.string.tour_search_title
        TourStep.PLAN -> Res.string.tour_plan_title
        TourStep.NAVIGATE -> Res.string.tour_navigate_title
        TourStep.OFFLINE -> Res.string.tour_offline_title
        TourStep.SHARE -> Res.string.tour_share_title
        TourStep.GROUP -> Res.string.tour_group_title
        TourStep.GARAGE -> Res.string.tour_garage_title
        TourStep.OUTING -> Res.string.tour_outing_title
        TourStep.CURVE -> Res.string.tour_curve_title
        TourStep.STATS -> Res.string.tour_stats_title
        TourStep.REPORT -> Res.string.tour_report_title
        TourStep.CRASH -> Res.string.tour_crash_title
    }

private val TourStep.text: StringResource
    get() = when (this) {
        TourStep.NEW_RIDE -> Res.string.tour_new_ride_text
        TourStep.SEARCH -> Res.string.tour_search_text
        TourStep.PLAN -> Res.string.tour_plan_text
        TourStep.NAVIGATE -> Res.string.tour_navigate_text
        TourStep.OFFLINE -> Res.string.tour_offline_text
        TourStep.SHARE -> Res.string.tour_share_text
        TourStep.GROUP -> Res.string.tour_group_text
        TourStep.GARAGE -> Res.string.tour_garage_text
        TourStep.OUTING -> Res.string.tour_outing_text
        TourStep.CURVE -> Res.string.tour_curve_text
        TourStep.STATS -> Res.string.tour_stats_text
        TourStep.REPORT -> Res.string.tour_report_text
        TourStep.CRASH -> Res.string.tour_crash_text
    }

private val TourStep.icon: ImageVector
    get() = when (this) {
        TourStep.NEW_RIDE -> AppIcons.Add
        TourStep.SEARCH -> AppIcons.Search
        TourStep.PLAN -> AppIcons.Map
        TourStep.NAVIGATE -> AppIcons.Route
        TourStep.OFFLINE -> AppIcons.Download
        TourStep.SHARE -> AppIcons.Share
        TourStep.GROUP -> AppIcons.Group
        TourStep.GARAGE -> AppIcons.Moto
        TourStep.OUTING -> AppIcons.History
        TourStep.CURVE -> AppIcons.Chart
        TourStep.STATS -> AppIcons.Chart
        TourStep.REPORT -> AppIcons.Document
        TourStep.CRASH -> AppIcons.Warning
    }

/** The first-launch question: start the tour or leave it for later. Not blocking. */
@Composable
fun TourOfferDialog(onStart: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(Res.string.tour_offer_title)) },
        text = { Text(stringResource(Res.string.tour_offer_text)) },
        confirmButton = {
            TextButton(onClick = onStart, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.tour_offer_start)) }
        },
        dismissButton = {
            TextButton(onClick = onLater, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.tour_offer_later)) }
        },
    )
}

/**
 * The guided tour over the app (#295): the screen dims, the element a step talks about stays lit
 * and a callout beside it explains it; deeper features get a card with a small animated drawing.
 *
 * It only looks: it may switch the bottom tab to reach an element, and on close it puts back the
 * tab and the pages that were open. It never creates or changes rides, stops or settings. Every
 * touch outside its buttons is swallowed, and the app under it is hidden from TalkBack by [App].
 */
@Composable
fun TourOverlay(rides: RideScreenState, targets: TourTargets, onClose: () -> Unit) {
    val steps = TourStep.entries
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    // Where the rider was: the tour gives it back when it ends, however it ends.
    val origin = remember { Pair(rides.page, rides.stack) }
    DisposableEffect(targets) {
        targets.active = true
        onDispose {
            targets.active = false
            if (rides.ride == null) {
                rides.tab(origin.first)
                rides.stack = origin.second
            }
        }
    }
    // A new step waits for its screen to settle before it decides between spotlight and card.
    var settled by remember { mutableStateOf<TourStep?>(null) }
    LaunchedEffect(step) {
        settled = null
        val page = step.page
        if (page != null && rides.ride == null && (rides.page != page || rides.stack.isNotEmpty())) {
            rides.tab(page)
            delay(150)
        }
        step.target?.let { targets.bringIntoView(it) }
        delay(250)
        settled = step
    }
    var origin0 by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val minSide = with(density) { 8.dp.toPx() }
    val bounds = step.target?.let { targets.bounds(it) }?.translate(-origin0)
    val view = if (settled != step) null else TourCatalog.view(step, TourCatalog.visible(bounds, size, minSide))
    val close = onClose
    val back: () -> Unit = { if (index > 0) index-- }
    val next: () -> Unit = { if (index == steps.lastIndex) close() else index++ }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                origin0 = it.boundsInWindow().topLeft
                size = it.size
            }
            // Touches never reach the app under the tour.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        val spot = (view as? TourCatalog.View.Spotlight)?.let { bounds }
        Dim(spot)
        when (view) {
            null -> Unit
            is TourCatalog.View.Spotlight -> if (spot != null) {
                Callout(spot) { StepContent(step, index, steps.size, compact = true, back, next, close) }
            }
            is TourCatalog.View.Card -> CardStep(step, view.mock) { StepContent(step, index, steps.size, compact = false, back, next, close) }
        }
    }
}

/** The dim layer: black at 72 %, with a rounded hole and an orange ring around [hole]. */
@Composable
private fun Dim(hole: Rect?) {
    val density = LocalDensity.current
    val pad = with(density) { 6.dp.toPx() }
    val radius = with(density) { 14.dp.toPx() }
    val ringWidth = with(density) { 3.dp.toPx() }
    val ring = MaterialTheme.colorScheme.primary
    val padded = hole?.let { Rect(it.left - pad, it.top - pad, it.right + pad, it.bottom + pad) }
    val still = reducedMotion()
    val animated by animateRectAsState(padded ?: Rect.Zero, label = "tour-hole")
    val shown = if (padded == null) null else if (still) padded else animated
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val dim = Color.Black.copy(alpha = 0.72f)
        if (shown == null || shown.isEmpty) {
            drawRect(dim)
            return@Canvas
        }
        val cut = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(RoundRect(shown, CornerRadius(radius, radius)))
        }
        drawPath(cut, dim)
        drawRoundRect(ring, shown.topLeft, shown.size, CornerRadius(radius, radius), style = Stroke(ringWidth))
    }
}

/** The callout next to the lit element: placed by [TourPlacement], so it never covers it. */
@Composable
private fun Callout(hole: Rect, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing
    val pad = with(density) { 10.dp.roundToPx() }
    val margin = with(density) { 16.dp.roundToPx() }
    val gap = with(density) { 8.dp.roundToPx() }
    val minWidth = with(density) { 220.dp.roundToPx() }
    val maxWidth = with(density) { 420.dp.roundToPx() }
    val ring = IntRect(
        (hole.left - pad).roundToInt(), (hole.top - pad).roundToInt(),
        (hole.right + pad).roundToInt(), (hole.bottom + pad).roundToInt(),
    )
    Layout(
        content = {
            Surface(
                shape = Radius.Card,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
            ) { Box(Modifier.verticalScroll(rememberScrollState())) { content() } }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val callout = measurables.single()
        // The callout stays clear of the system bars and the cut-out: it is placed in the safe
        // area, with the hole moved into that area's pixels.
        val left = safe.getLeft(this, layoutDirection)
        val top = safe.getTop(this)
        val right = safe.getRight(this, layoutDirection)
        val bottom = safe.getBottom(this)
        val area = IntSize(
            (constraints.maxWidth - left - right).coerceAtLeast(1),
            (constraints.maxHeight - top - bottom).coerceAtLeast(1),
        )
        val local = ring.translate(-left, -top)
        val placement = TourPlacement.place(local, area, margin, gap, minWidth, maxWidth) { w -> callout.maxIntrinsicHeight(w) }
        val placeable = callout.measure(Constraints(minWidth = placement.width, maxWidth = placement.width, maxHeight = placement.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val y = placement.y.coerceAtMost((area.height - placeable.height).coerceAtLeast(0))
            placeable.place(left + placement.x, top + y)
        }
    }
}

/** A step with nothing on screen to light: a card in the middle, the drawing beside or above the words. */
@Composable
private fun CardStep(step: TourStep, mock: TourMock?, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.Center) {
        val wide = maxWidth > maxHeight && maxHeight < 480.dp
        Surface(
            shape = Radius.Sheet,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.widthIn(max = if (wide) 760.dp else 560.dp),
        ) {
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Picture(step, mock, Modifier.weight(0.42f).padding(start = 16.dp, top = 16.dp, bottom = 16.dp))
                    Box(Modifier.weight(0.58f).verticalScroll(rememberScrollState())) { content() }
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Picture(step, mock, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun Picture(step: TourStep, mock: TourMock?, modifier: Modifier) {
    if (mock != null) {
        TourMockup(mock, modifier.aspectRatio(16f / 10f).clip(Radius.Card), focus = step.target)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Box(Modifier.size(88.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(step.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(44.dp))
            }
        }
    }
}

/**
 * Progress, Skip, title, text and Back/Next. The whole block is a pane announced politely, so
 * TalkBack reads each new step; the buttons are at least [Touch.Min] tall.
 */
@Composable
private fun StepContent(
    step: TourStep,
    index: Int,
    count: Int,
    compact: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val last = index == count - 1
    val tourName = stringResource(Res.string.tour_open)
    Column(
        Modifier
            .padding(horizontal = 20.dp, vertical = if (compact) 8.dp else 12.dp)
            .semantics {
                paneTitle = tourName
                liveRegion = LiveRegionMode.Polite
                traversalIndex = -1f
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.tour_progress, index + 1, count),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (!last) {
                TextButton(onClick = onClose, modifier = Modifier.defaultMinSize(minHeight = Touch.Min, minWidth = Touch.Min)) {
                    Text(stringResource(Res.string.tour_skip))
                }
            }
        }
        Text(
            stringResource(step.title),
            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(step.text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (last) {
            Text(
                stringResource(Res.string.tour_reopen_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onBack,
                enabled = index > 0,
                modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.tour_back), textAlign = TextAlign.Center) }
            Button(
                onClick = onNext,
                modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                shape = Radius.Control,
            ) { Text(stringResource(if (last) Res.string.tour_done else Res.string.tour_next), textAlign = TextAlign.Center) }
        }
    }
}
