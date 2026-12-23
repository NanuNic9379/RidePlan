package io.github.nanunic9379.rideplan.nav

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.VectorConverter
import androidx.compose.material3.Icon
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.now_playing_controls_hide
import io.github.nanunic9379.rideplan.resources.now_playing_controls_next
import io.github.nanunic9379.rideplan.resources.now_playing_controls_pause
import io.github.nanunic9379.rideplan.resources.now_playing_controls_play
import io.github.nanunic9379.rideplan.resources.now_playing_controls_reduce
import io.github.nanunic9379.rideplan.resources.now_playing_controls_show
import io.github.nanunic9379.rideplan.resources.now_playing_move_next
import io.github.nanunic9379.rideplan.resources.now_playing_move_stop_first
import io.github.nanunic9379.rideplan.resources.ride_display_cover
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Motion
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** The folded music bubble: a round cover, as big as a glove target. */
private const val BUBBLE_DP = NowPlayingDock.BUBBLE

/** The open bar: 64 dp high like the bubble, so the circle becomes the bar by changing the width only. */
private const val BAR_WIDE_DP = 374f
private const val BAR_NARROW_DP = 340f

/** Border of the bubble and of the bar; the cover sits inside it, concentric with the ring. */
private val RingWidth = 3.dp
private val CoverSize = 58.dp

/** The open bar closes by itself this long after the last touch: shorter than the classic 30 s, the rider is busy. */
private const val RIDE_BUBBLE_FOLD_MS = 8_000L

/** One turn of the cover takes this long: slow enough not to catch the eye. */
private const val COVER_TURN_MS = 8_000

/** How far the controls travel while they fade in, from the side of the cover. */
private val ControlsSlide = 8.dp

/** Where the Ride Display layer reports its elements (window pixels) so that the bubble keeps clear of them (#836). */
@Stable
class RideZones {
    internal val rects = mutableStateMapOf<String, Rect>()
}

/** Reports the bounds of this element as a keep-clear zone named [key] for as long as it is in the composition. */
fun Modifier.rideZone(zones: RideZones?, key: String): Modifier =
    if (zones == null) this else composed {
        DisposableEffect(zones, key) { onDispose { zones.rects.remove(key) } }
        onGloballyPositioned {
            val r = it.boundsInWindow()
            if (zones.rects[key] != r) zones.rects[key] = r
        }
    }

/** The springs and tweens of the bubble, in one place: with reduced motion every one of them is a snap. */
private object BubbleMotion {
    fun <T> open(): FiniteAnimationSpec<T> = if (Motion.reduced) snap() else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
    fun <T> close(): FiniteAnimationSpec<T> = if (Motion.reduced) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)
    fun <T> position(): FiniteAnimationSpec<T> = if (Motion.reduced) snap() else spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
    fun <T> lift(): FiniteAnimationSpec<T> = if (Motion.reduced) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh)
    fun <T> controlsIn(delayMillis: Int): FiniteAnimationSpec<T> = if (Motion.reduced) snap() else tween(140, 110 + delayMillis, Motion.Emphasized)
    fun <T> controlsOut(): FiniteAnimationSpec<T> = if (Motion.reduced) snap() else tween(80, easing = Motion.Leaving)
    const val CLOSE_DELAY_MS = 50L
    const val STAGGER_MS = 30
}

/**
 * The music bubble of the Ride Display (#431, #638, #836): a round album cover that turns slowly while the
 * music plays. Folded: the cover alone, which the rider can drag to one of the docks that keep clear of
 * the turn banner and every chip (below 10 km/h only); a tap grows the same shape into a slim bar (cover,
 * title and artist, play, next) that folds back after a few seconds; a long press hides it until the next track.
 * One tree, one width: the cover never moves and the controls fade in after the shape.
 *
 * It fills the container it is given (the Ride Display area) and places the bubble itself. [zones] come
 * from the layer; with none, only the area's edge and the arrow count. [savedDock] is the position kept
 * for this orientation ("x:y", see [NowPlayingDock.encode]), [onDockSaved] gets the new one on release.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RideMusicBubble(
    info: NowPlayingInfo,
    spin: Boolean,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
    zones: RideZones? = null,
    savedDock: String = "",
    onDockSaved: (String) -> Unit = {},
    /** The speed of the bike in km/h; null = unknown (dragging is allowed). */
    speedKmh: () -> Double? = { null },
    initiallyOpen: Boolean = false,
) {
    val playLabel = stringResource(Res.string.now_playing_controls_play)
    val pauseLabel = stringResource(Res.string.now_playing_controls_pause)
    val nextLabel = stringResource(Res.string.now_playing_controls_next)
    val moveNextLabel = stringResource(Res.string.now_playing_move_next)
    val stopFirstText = stringResource(Res.string.now_playing_move_stop_first)
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        val density = LocalDensity.current.density
        val w = maxWidth.value
        val h = maxHeight.value
        val landscape = w > h
        val barWidth = minOf(if (landscape) BAR_NARROW_DP else BAR_WIDE_DP, w)
        val screen = DockRect(0f, 0f, w, h)
        // What the bubble keeps clear of: the elements the layer reported, and the arrow of the rider.
        val reported = zones?.rects?.values?.map {
            DockRect((it.left - origin.x) / density, (it.top - origin.y) / density, (it.right - origin.x) / density, (it.bottom - origin.y) / density)
        }.orEmpty()
        val arrowTop = ARROW_TOP_DP + (h - ARROW_TOP_DP).coerceAtLeast(0f) / 2f
        val arrow = DockRect(w / 2f - 50f, arrowTop - 52f, w / 2f + 50f, arrowTop + 53f)
        val zoneList = reported + arrow
        val docks = remember(zoneList, w, h) { NowPlayingDock.docks(zoneList, screen, barWidth) }
        val fallback = remember { Dock(0f, 0f, BarSpot(0f, end = false)) }
        // Nothing is drawn until the layer has said where its elements are: no jump from a guess.
        val ready = zones == null || zones.rects.isNotEmpty()

        var dock by remember(landscape) { mutableStateOf<Dock?>(null) }
        val pos = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
        var dragPos by remember { mutableStateOf<Offset?>(null) }
        var dragging by remember { mutableStateOf(false) }
        var pendingVelocity by remember { mutableStateOf(Offset.Zero) }
        var fold by remember { mutableStateOf(NowPlayingFold(expanded = initiallyOpen)) }
        val morph = remember { Animatable(if (initiallyOpen) 1f else 0f) }
        val fades = remember { List(3) { Animatable(if (initiallyOpen) 1f else 0f) } }
        val lift = remember { Animatable(0f) }
        var stopFirst by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current
        val saved by rememberUpdatedState(savedDock)
        val onSaved by rememberUpdatedState(onDockSaved)
        val speed by rememberUpdatedState(speedKmh)

        fun restPx(d: Dock) = Offset(d.x * density, d.y * density)
        fun barPx(d: Dock) = Offset(d.x * density, d.bar.y * density)
        fun same(a: Dock, b: Dock) = kotlin.math.abs(a.x - b.x) < 1.5f && kotlin.math.abs(a.y - b.y) < 1.5f

        // First placement: the saved dock, or the default under the banner. A layout that moved the dock away: the nearest valid one.
        LaunchedEffect(docks, ready) {
            if (!ready) return@LaunchedEffect
            val cur = dock
            if (cur == null) {
                val first = NowPlayingDock.restore(docks, screen, saved) ?: fallback
                pos.snapTo(restPx(first))
                dock = first
            } else if (docks.isNotEmpty() && docks.none { same(it, cur) }) {
                dock = NowPlayingDock.nearest(docks, cur.x, cur.y) ?: cur
            }
        }
        // The fold wait starts again with every touch.
        LaunchedEffect(fold) {
            if (!fold.expanded) return@LaunchedEffect
            delay(RIDE_BUBBLE_FOLD_MS)
            fold = fold.folded()
        }
        // The shape and the controls: open is a soft spring and the controls follow, close is quicker and the controls go first.
        LaunchedEffect(fold.expanded) {
            coroutineScope {
                if (fold.expanded) {
                    launch { morph.animateTo(1f, BubbleMotion.open()) }
                    fades.forEachIndexed { i, a -> launch { a.animateTo(1f, BubbleMotion.controlsIn(i * BubbleMotion.STAGGER_MS)) } }
                } else {
                    fades.forEach { a -> launch { a.animateTo(0f, BubbleMotion.controlsOut()) } }
                    launch {
                        if (!Motion.reduced) delay(BubbleMotion.CLOSE_DELAY_MS)
                        morph.animateTo(0f, BubbleMotion.close())
                    }
                }
            }
        }
        // Where the bubble is: its dock, or the row of its bar while it is open. A release keeps its speed.
        LaunchedEffect(dock, fold.expanded, dragging) {
            val d = dock ?: return@LaunchedEffect
            if (dragging) return@LaunchedEffect
            dragPos?.let { pos.snapTo(it); dragPos = null }
            val v = pendingVelocity
            pendingVelocity = Offset.Zero
            pos.animateTo(if (fold.expanded) barPx(d) else restPx(d), BubbleMotion.position(), initialVelocity = v)
        }
        LaunchedEffect(dragging) { lift.animateTo(if (dragging) 1f else 0f, BubbleMotion.lift()) }
        LaunchedEffect(stopFirst) {
            if (!stopFirst) return@LaunchedEffect
            delay(2_500)
            stopFirst = false
        }

        // The angle is kept when the music pauses, and goes on from there.
        val angle = remember { Animatable(0f) }
        LaunchedEffect(spin && info.isPlaying) {
            if (!(spin && info.isPlaying)) return@LaunchedEffect
            while (true) {
                angle.animateTo(angle.value + 360f, tween(COVER_TURN_MS, easing = LinearEasing))
                angle.snapTo(angle.value % 360f)
            }
        }

        val current = dock
        if (!ready || current == null) return@BoxWithConstraints

        fun slowEnough(): Boolean {
            val v = speed()
            if (v != null && v > NowPlayingDock.DRAG_MAX_KMH) {
                stopFirst = true
                return false
            }
            return true
        }
        fun moveTo(target: Dock, velocity: Offset = Offset.Zero) {
            pendingVelocity = velocity
            dock = target
            onSaved(NowPlayingDock.encode(target, w, h))
        }

        val ring = if (info.isPlaying) RideInk.Accent else RideInk.Line
        val barEnd = current.bar.end
        val progress = morph.value
        val widthDp = (BUBBLE_DP + (barWidth - BUBBLE_DP) * progress).coerceIn(BUBBLE_DP, maxOf(BUBBLE_DP, w))
        val open = fold.expanded
        val folded = !open
        val controlsShown = open || progress > 0.001f || fades[0].value > 0.001f
        val bubbleShape = CircleShape
        val liftValue = lift.value
        val scale = if (Motion.reduced) 1f else 1f + 0.08f * liftValue

        // While dragging: the docks, and the elements to keep clear of.
        if (dragging) {
            val at = dragPos ?: pos.value
            val near = NowPlayingDock.nearest(docks, at.x / density, at.y / density)
            Canvas(Modifier.fillMaxSize()) {
                for (z in NowPlayingDock.keepClear(zoneList)) {
                    drawRoundRect(Color(0x33D92D20), Offset(z.left * density, z.top * density), Size(z.width * density, z.height * density), CornerRadius(12f * density))
                }
                for (d in docks) {
                    val c = Offset((d.x + BUBBLE_DP / 2) * density, (d.y + BUBBLE_DP / 2) * density)
                    val r = BUBBLE_DP / 2 * density
                    if (d == near) {
                        drawCircle(RideInk.Accent.copy(alpha = 0.16f), r, c)
                        drawCircle(RideInk.Accent, r, c, style = Stroke(3f * density))
                    } else {
                        drawCircle(RideInk.Accent.copy(alpha = 0.6f), r, c, style = Stroke(2f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * density, 6f * density))))
                    }
                }
            }
        }

        val cover: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { size ->
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                Box(Modifier.size(size).graphicsLayer { rotationZ = angle.value }.clip(CircleShape)) {
                    val art = info.artwork
                    if (art != null) Image(art, contentDescription = stringResource(Res.string.ride_display_cover), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else GenericDisc()
                }
                if (!info.isPlaying) {
                    // Paused: the angle stays, and a play sign says so.
                    Box(Modifier.size(size * 0.5f).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.32f))
                    }
                }
            }
        }

        val gestures = if (folded) {
            Modifier
                .pointerInput(docks, landscape) {
                    val tracker = VelocityTracker()
                    var total = Offset.Zero
                    var blocked = false
                    detectDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            blocked = !slowEnough()
                            total = pos.value
                            if (!blocked) {
                                dragPos = total
                                dragging = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            if (!blocked) {
                                val v = tracker.calculateVelocity()
                                val at = dragPos ?: total
                                val target = NowPlayingDock.nearest(docks, at.x / density, at.y / density, v.x / density, v.y / density) ?: current
                                dragging = false
                                moveTo(target, Offset(v.x, v.y))
                            }
                        },
                        onDragCancel = {
                            if (!blocked) {
                                dragging = false
                                pendingVelocity = Offset.Zero
                            }
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            if (blocked) return@detectDragGestures
                            total += amount
                            tracker.addPosition(change.uptimeMillis, total)
                            dragPos = Offset(
                                total.x.coerceIn(0f, (w - BUBBLE_DP) * density),
                                total.y.coerceIn(0f, (h - BUBBLE_DP) * density),
                            )
                        },
                    )
                }
                .combinedClickable(
                    onClickLabel = stringResource(Res.string.now_playing_controls_show),
                    onLongClickLabel = stringResource(Res.string.now_playing_controls_hide),
                    role = Role.Button,
                    onLongClick = onHide,
                    onClick = { fold = fold.touched() },
                )
                .semantics {
                    contentDescription = listOfNotNull(info.title, info.artist).joinToString(" · ")
                    // No drag needed: a custom action cycles through the docks (TalkBack, switch access).
                    customActions = listOf(CustomAccessibilityAction(moveNextLabel) {
                        if (slowEnough()) NowPlayingDock.next(docks, current)?.let { moveTo(it) }
                        true
                    })
                }
        } else {
            // Any touch on the open bar starts the wait again.
            Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) fold = fold.touched()
                    }
                }
            }
        }

        Box(
            Modifier
                .offset {
                    val p = dragPos ?: pos.value
                    val bubbleW = (BUBBLE_DP * density)
                    val left = if (barEnd) p.x + bubbleW - widthDp * density else p.x
                    IntOffset(left.roundToInt(), p.y.roundToInt())
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    shadowElevation = (2f + 10f * liftValue) * density
                    shape = bubbleShape
                    clip = false
                }
                .width(widthDp.dp).height(BUBBLE_DP.dp)
                .background(RideInk.Button, bubbleShape)
                .border(BorderStroke(RingWidth, ring), bubbleShape)
                .clip(bubbleShape)
                .then(gestures),
        ) {
            Box(Modifier.fillMaxSize().padding(RingWidth)) {
                Box(
                    Modifier.align(if (barEnd) Alignment.CenterEnd else Alignment.CenterStart)
                        .then(if (open) Modifier.clickable(onClickLabel = stringResource(Res.string.now_playing_controls_reduce), role = Role.Button) { fold = fold.folded() } else Modifier),
                ) { cover(CoverSize) }
                if (controlsShown) {
                    val controlsWidth = (barWidth - BUBBLE_DP).dp
                    val dir = if (barEnd) 1f else -1f
                    Row(
                        Modifier.fillMaxSize().layout { m, c ->
                            val ctl = controlsWidth.roundToPx()
                            val cov = CoverSize.roundToPx()
                            val p = m.measure(Constraints.fixed(ctl, c.maxHeight))
                            layout(c.maxWidth, c.maxHeight) { p.place(if (barEnd) c.maxWidth - cov - ctl else cov, 0) }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // The title scrolls only while the bar is open and animations are on: with reduced motion it is cut.
                        val text = remember(info.title, info.artist) {
                            buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) { append(info.title) }
                                info.artist?.let { withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = RideInk.Label)) { append(" · $it") } }
                            }
                        }
                        val marquee = open && !Motion.reduced
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clipToBounds()
                                .graphicsLayer {
                                    alpha = fades[0].value
                                    translationX = dir * (1f - fades[0].value) * ControlsSlide.toPx()
                                }
                                .then(if (open) Modifier.clickable(onClickLabel = stringResource(Res.string.now_playing_controls_reduce), role = Role.Button) { fold = fold.folded() } else Modifier)
                                .padding(start = 14.dp, end = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text, style = TextStyle(fontSize = 16.sp), maxLines = 1, softWrap = false,
                                overflow = if (marquee) TextOverflow.Clip else TextOverflow.Ellipsis,
                                modifier = if (marquee) Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1200, repeatDelayMillis = 1500, velocity = 40.dp) else Modifier,
                            )
                        }
                        BarButton(
                            onClick = { fold = fold.touched(); onToggle() }, enabled = open && info.canToggle, dim = !info.canToggle,
                            accent = true, fade = fades[1].value, dir = dir,
                            icon = if (info.isPlaying) AppIcons.Pause else AppIcons.Play, label = if (info.isPlaying) pauseLabel else playLabel, iconSize = 26.dp,
                        )
                        BarButton(
                            onClick = { fold = fold.touched(); onNext() }, enabled = open && info.canSkipNext, dim = !info.canSkipNext,
                            accent = false, fade = fades[2].value, dir = dir,
                            icon = AppIcons.Next, label = nextLabel, iconSize = 28.dp,
                        )
                    }
                }
            }
        }
        if (stopFirst) {
            val at = dragPos ?: pos.value
            Surface(
                modifier = Modifier
                    .offset {
                        val below = at.y + (BUBBLE_DP + 8f) * density
                        val y = if (below + 44f * density < h * density) below else at.y - 52f * density
                        IntOffset((at.x.coerceAtMost((w - 260f).coerceAtLeast(0f) * density)).roundToInt(), y.roundToInt())
                    }
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShapeMessage,
                color = Color(0xF00E0D0B),
                contentColor = Color.White,
                border = BorderStroke(2.dp, RideInk.Accent),
            ) {
                Text(stopFirstText, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val RoundedCornerShapeMessage = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)

/** The arrow of the rider sits this far down the screen plus half of what is left (see the chevron of the map). */
private const val ARROW_TOP_DP = 260f

/** Play and next: 56 dp wide (Touch.Glove), the face is a 46 dp round button. */
@Composable
private fun RowScope.BarButton(
    onClick: () -> Unit,
    enabled: Boolean,
    dim: Boolean,
    accent: Boolean,
    fade: Float,
    dir: Float,
    icon: ImageVector,
    label: String,
    iconSize: androidx.compose.ui.unit.Dp,
) {
    Box(
        Modifier.width(Touch.Glove).fillMaxHeight()
            .graphicsLayer {
                alpha = fade * (if (dim) 0.38f else 1f)
                translationX = dir * (1f - fade) * ControlsSlide.toPx()
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(46.dp).background(RideInk.Button, CircleShape).border(BorderStroke(2.dp, if (accent) RideInk.Accent else RideInk.Line), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(iconSize))
        }
    }
}

/** A record, for a track whose player gives no cover: never an invented cover. */
@Composable
private fun GenericDisc() {
    val dark = MaterialTheme.colorScheme.inverseSurface
    val light = MaterialTheme.colorScheme.inverseOnSurface
    val label = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        val c = center
        val r = size.minDimension / 2
        drawCircle(dark, r, c)
        for (k in listOf(0.82f, 0.66f)) drawCircle(light.copy(alpha = 0.28f), r * k, c, style = Stroke(1.5.dp.toPx()))
        drawCircle(label, r * 0.36f, c)
        // Off centre, so that the turning can be seen.
        drawCircle(light, r * 0.07f, Offset(c.x + r * 0.2f, c.y - r * 0.1f))
        drawCircle(dark, r * 0.06f, c)
    }
}
