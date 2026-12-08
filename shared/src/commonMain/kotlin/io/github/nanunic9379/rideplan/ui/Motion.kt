package io.github.nanunic9379.rideplan.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize

/**
 * Motion tokens (#463): two curves and a few durations, 150 to 300 ms, for the whole app. Motion
 * only explains a change (a page arrives, a section opens, a state switches, a number moves);
 * nothing loops, pulses or bounces. Every spec and transition of the app comes from here, so
 * [reduced] turns all of them into instant changes at once.
 */
object Motion {
    /**
     * Reduce motion: the switch in Settings, or animations removed on the phone ([reducedMotion]).
     * [io.github.nanunic9379.rideplan.App] keeps it up to date; every spec below then snaps.
     */
    var reduced by mutableStateOf(false)

    /** Fast out, long settle: things arriving, content switching. */
    val Emphasized = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    /** Material standard easing: things that move on screen and stay (pages, sections opening). */
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Material emphasized accelerate: things leaving, quick and out of the way. */
    val Leaving = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Feedback: press, selection, colour changes, what leaves the screen. */
    const val Feedback = 150

    /** Content entering or switching, sections opening and closing. */
    const val Enter = 250

    /** One page replacing another. */
    const val Page = 300

    /** First part of a page change: the old page fades out, then the new one fades in. */
    const val PageOut = 90

    /** The route drawing itself on the ride preview, once (a drawing, not a transition). */
    const val Draw = 600

    /** Delay between items of the single list stagger, capped at [StaggerMax] items. */
    const val Stagger = 40
    const val StaggerMax = 6

    /** Scale of something pressed: just enough to feel it under the finger. */
    const val Pressed = 0.98f

    fun <T> feedback(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(Feedback, easing = Emphasized)

    fun <T> enter(delay: Int = 0): FiniteAnimationSpec<T> = if (reduced) snap() else tween(Enter, delay, Emphasized)

    /** Something moving or resizing on screen: a section opening, a list making room. */
    fun <T> spatial(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(Enter, easing = Standard)

    /** Something leaving: shorter than its arrival. */
    fun <T> exit(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(Feedback, easing = Leaving)

    fun <T> draw(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(Draw, easing = Emphasized)

    /** Fade in with a short rise of [risePx]: content appearing in a sheet or a card. */
    fun riseIn(risePx: Int, delay: Int = 0): EnterTransition =
        fadeIn(enter(delay)) + slideInVertically(enter(delay)) { risePx }

    val fadeOut: ExitTransition get() = fadeOut(feedback())

    /** A section opening in place: it makes room and fades in. */
    val reveal: EnterTransition get() = if (reduced) EnterTransition.None else
        fadeIn(enter()) + expandVertically(spatial(), expandFrom = Alignment.Top)

    /** A section closing in place: it fades and gives its room back. */
    val conceal: ExitTransition get() = if (reduced) ExitTransition.None else
        fadeOut(exit()) + shrinkVertically(spatial(), shrinkTowards = Alignment.Top)

    /** While riding (#463): only a short fade, nothing that moves or draws the eye. */
    val calmIn: EnterTransition get() = if (reduced) EnterTransition.None else fadeIn(tween(Enter, easing = Standard))
    val calmOut: ExitTransition get() = if (reduced) ExitTransition.None else fadeOut(exit())

    /** Nothing animates: two maps never live together, and reduce motion. */
    val instant: ContentTransform get() = EnterTransition.None togetherWith ExitTransition.None

    /**
     * A page opened on top (shared axis): the new page comes from the right, a twelfth of the
     * width, while the old one leaves to the left; both fade. [forward] false = back, the other way.
     */
    fun page(forward: Boolean): ContentTransform {
        if (reduced) return instant
        val sign = if (forward) 1 else -1
        return (fadeIn(tween(Page - PageOut, PageOut, Standard)) + slideInHorizontally(tween(Page, easing = Standard)) { sign * it / 12 })
            .togetherWith(fadeOut(tween(PageOut, easing = LinearEasing)) + slideOutHorizontally(tween(Page, easing = Standard)) { -sign * it / 12 })
    }

    /**
     * Fade through: the old content fades out, then the new one fades in. For content with no
     * order between them and no background of its own (the body of a tab).
     */
    val fadeThrough: ContentTransform get() = if (reduced) instant else
        fadeIn(tween(Page - PageOut, PageOut, Standard)).togetherWith(fadeOut(tween(PageOut, easing = LinearEasing)))

    /**
     * A whole screen with its own background (home, the map, welcome) fades in over the old one,
     * which stays as it is until covered: what both share, like the bottom bar, never blinks.
     */
    val screen: ContentTransform get() = if (reduced) instant else
        fadeIn(tween(Enter, easing = Standard)).togetherWith(fadeOut(snap(Enter)))

    /** A small state switch inside a screen (loading to result, empty to content). */
    val crossfade: ContentTransform get() = if (reduced) instant else
        fadeIn(enter()).togetherWith(fadeOut(exit()))
}

/**
 * A section that opens and closes in place ([Motion.reveal], [Motion.conceal]): a group of
 * settings under its switch, details under a "Show" button.
 */
@Composable
fun Reveal(visible: Boolean, modifier: Modifier = Modifier, content: @Composable AnimatedVisibilityScope.() -> Unit) =
    AnimatedVisibility(visible, modifier, enter = Motion.reveal, exit = Motion.conceal, content = content)

/** [Reveal] for a value that may be null: while it closes, the section keeps showing the last value. */
@Composable
fun <T : Any> RevealOf(value: T?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val last = remember { Held<T>() }
    if (value != null) last.value = value
    Reveal(value != null, modifier) { last.value?.let { content(it) } }
}

/** While riding (#463): a message that fades in and out in place, keeping its last value while it fades. */
@Composable
fun <T : Any> CalmOf(value: T?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val last = remember { Held<T>() }
    if (value != null) last.value = value
    AnimatedVisibility(value != null, modifier, enter = Motion.calmIn, exit = Motion.calmOut) { last.value?.let { content(it) } }
}

private class Held<T : Any> { var value: T? = null }

/**
 * A state switch in place (loading to result, empty to content, #463): the old content fades
 * out, the new one fades in, and the room between them follows smoothly.
 */
@Composable
fun <S> StateSwap(state: S, modifier: Modifier = Modifier, content: @Composable (S) -> Unit) =
    AnimatedContent(
        state,
        modifier,
        transitionSpec = { Motion.crossfade.using(SizeTransform(clip = false) { _, _ -> Motion.spatial() }) },
        label = "state",
    ) { content(it) }

/** The size of what is inside follows its content smoothly (a card growing with a result). */
fun Modifier.motionSize(): Modifier = composed {
    if (Motion.reduced) this else animateContentSize(Motion.spatial())
}

/** A row of a lazy list that fades in, out and slides to its new place with the list (#463). */
fun LazyItemScope.listItem(modifier: Modifier = Modifier): Modifier =
    if (Motion.reduced) modifier else with(modifier) { animateItem(fadeInSpec = Motion.enter(), placementSpec = Motion.spatial(), fadeOutSpec = Motion.exit()) }

/** 8 dp in pixels: how far content rises while it fades in. */
@Composable
fun riseDistance(): Int = with(LocalDensity.current) { 8.dp.roundToPx() }

/**
 * Clickable that shrinks a little while pressed. The scale lives in the graphics layer, so a
 * press redraws the item and never measures or recomposes what is inside it.
 */
fun Modifier.pressable(onClick: () -> Unit, enabled: Boolean = true, role: Role? = Role.Button): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) Motion.Pressed else 1f, Motion.feedback(), label = "press")
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(source, LocalIndication.current, enabled = enabled, role = role, onClick = onClick)
}

/**
 * A ride figure (km, time, speed) that rolls when it changes: the old value slides up and out,
 * the new one comes in from below. The first value shows at once.
 */
@Composable
fun Figure(text: String, style: TextStyle, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    val rise = riseDistance()
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(Motion.enter()) + slideInVertically(Motion.enter()) { rise })
                .togetherWith(fadeOut(Motion.feedback()) + slideOutVertically(Motion.feedback()) { -rise })
                .using(SizeTransform(clip = false))
        },
        label = "figure",
    ) { value ->
        // With large system text (#118) a figure shrinks to fit its room rather than being cut:
        // never bigger than its style, never under half of it.
        val size = style.fontSize
        val fit = if (size.isSp) TextAutoSize.StepBased(minFontSize = (size.value / 2).sp, maxFontSize = size) else null
        Text(value, style = style, color = color, maxLines = 1, autoSize = fit)
    }
}

/**
 * The single list stagger: item [index] fades in and rises [riseDistance] after the ones before
 * it, [Motion.Stagger] ms apart, for the first [Motion.StaggerMax] items only. Alpha and offset
 * live in the graphics layer: nothing is measured again while it plays.
 */
fun Modifier.staggerIn(index: Int, enabled: Boolean): Modifier =
    if (!enabled || index >= Motion.StaggerMax) this else composed {
        val shown = remember { Animatable(0f) }
        val rise = riseDistance()
        LaunchedEffect(Unit) { shown.animateTo(1f, Motion.enter(index * Motion.Stagger)) }
        graphicsLayer {
            alpha = shown.value
            translationY = (1f - shown.value) * rise
        }
    }

/**
 * The rider asked the phone for less motion (Android: animations removed; iPhone: Reduce Motion).
 * [Motion.reduced] follows it together with the switch in Settings; anything that loops (only the
 * guided tour's mock-ups, #295) must check this and stand still on a single frame.
 */
@Composable
expect fun reducedMotion(): Boolean
