package io.github.nanunic9379.rideplan.personal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.tour_back
import io.github.nanunic9379.rideplan.resources.tour_chapter_basics
import io.github.nanunic9379.rideplan.resources.tour_chapter_more
import io.github.nanunic9379.rideplan.resources.tour_chapter_pick
import io.github.nanunic9379.rideplan.resources.tour_crash_text
import io.github.nanunic9379.rideplan.resources.tour_crash_title
import io.github.nanunic9379.rideplan.resources.tour_done
import io.github.nanunic9379.rideplan.resources.tour_fuel_text
import io.github.nanunic9379.rideplan.resources.tour_fuel_title
import io.github.nanunic9379.rideplan.resources.tour_garage_text
import io.github.nanunic9379.rideplan.resources.tour_garage_title
import io.github.nanunic9379.rideplan.resources.tour_group_text
import io.github.nanunic9379.rideplan.resources.tour_group_title
import io.github.nanunic9379.rideplan.resources.tour_know_text
import io.github.nanunic9379.rideplan.resources.tour_know_title
import io.github.nanunic9379.rideplan.resources.tour_layers_text
import io.github.nanunic9379.rideplan.resources.tour_layers_title
import io.github.nanunic9379.rideplan.resources.tour_live_share_text
import io.github.nanunic9379.rideplan.resources.tour_live_share_title
import io.github.nanunic9379.rideplan.resources.tour_navigate_text
import io.github.nanunic9379.rideplan.resources.tour_navigate_title
import io.github.nanunic9379.rideplan.resources.tour_new_ride_text
import io.github.nanunic9379.rideplan.resources.tour_new_ride_title
import io.github.nanunic9379.rideplan.resources.tour_next
import io.github.nanunic9379.rideplan.resources.tour_nostr_key_text
import io.github.nanunic9379.rideplan.resources.tour_nostr_moderation_text
import io.github.nanunic9379.rideplan.resources.tour_nostr_moderation_title
import io.github.nanunic9379.rideplan.resources.tour_nostr_key_title
import io.github.nanunic9379.rideplan.resources.tour_nostr_relays_text
import io.github.nanunic9379.rideplan.resources.tour_ride_feedback_text
import io.github.nanunic9379.rideplan.resources.tour_ride_feedback_title
import io.github.nanunic9379.rideplan.resources.tour_nostr_relays_title
import io.github.nanunic9379.rideplan.resources.tour_nostr_what_text
import io.github.nanunic9379.rideplan.resources.tour_nostr_what_title
import io.github.nanunic9379.rideplan.resources.tour_offer_later
import io.github.nanunic9379.rideplan.resources.tour_offer_start
import io.github.nanunic9379.rideplan.resources.tour_offer_text
import io.github.nanunic9379.rideplan.resources.tour_offer_title
import io.github.nanunic9379.rideplan.resources.tour_offline_text
import io.github.nanunic9379.rideplan.resources.tour_offline_title
import io.github.nanunic9379.rideplan.resources.tour_open
import io.github.nanunic9379.rideplan.resources.tour_outing_text
import io.github.nanunic9379.rideplan.resources.tour_outing_title
import io.github.nanunic9379.rideplan.resources.tour_photo_spots_text
import io.github.nanunic9379.rideplan.resources.tour_photo_spots_title
import io.github.nanunic9379.rideplan.resources.tour_plan_text
import io.github.nanunic9379.rideplan.resources.tour_plan_title
import io.github.nanunic9379.rideplan.resources.tour_progress
import io.github.nanunic9379.rideplan.resources.tour_reopen_hint
import io.github.nanunic9379.rideplan.resources.tour_report_text
import io.github.nanunic9379.rideplan.resources.tour_report_title
import io.github.nanunic9379.rideplan.resources.tour_route_options_text
import io.github.nanunic9379.rideplan.resources.tour_route_options_title
import io.github.nanunic9379.rideplan.resources.tour_share_text
import io.github.nanunic9379.rideplan.resources.tour_share_title
import io.github.nanunic9379.rideplan.resources.tour_show_more
import io.github.nanunic9379.rideplan.resources.tour_skip
import io.github.nanunic9379.rideplan.resources.tour_stats_text
import io.github.nanunic9379.rideplan.resources.tour_stats_title
import io.github.nanunic9379.rideplan.resources.tour_voice_text
import io.github.nanunic9379.rideplan.resources.tour_ride_display_title
import io.github.nanunic9379.rideplan.resources.tour_ride_display_text
import io.github.nanunic9379.rideplan.resources.tour_voice_title
import io.github.nanunic9379.rideplan.resources.tour_warnings_text
import io.github.nanunic9379.rideplan.resources.tour_warnings_title
import io.github.nanunic9379.rideplan.resources.tour_weather_text
import io.github.nanunic9379.rideplan.resources.tour_weather_title
import io.github.nanunic9379.rideplan.resources.tour_groups_text
import io.github.nanunic9379.rideplan.resources.tour_groups_title
import io.github.nanunic9379.rideplan.resources.tour_fix_it_text
import io.github.nanunic9379.rideplan.resources.tour_fix_it_title
import io.github.nanunic9379.rideplan.resources.tour_ride_plan_text
import io.github.nanunic9379.rideplan.resources.tour_ride_plan_title
import io.github.nanunic9379.rideplan.resources.tour_rider_pace_text
import io.github.nanunic9379.rideplan.resources.tour_rider_pace_title
import io.github.nanunic9379.rideplan.resources.tour_rides_search_text
import io.github.nanunic9379.rideplan.resources.tour_rides_search_title
import io.github.nanunic9379.rideplan.resources.tour_widgets_text
import io.github.nanunic9379.rideplan.resources.tour_widgets_title
import io.github.nanunic9379.rideplan.resources.tour_functions_collapsed
import io.github.nanunic9379.rideplan.resources.tour_functions_expanded
import io.github.nanunic9379.rideplan.resources.tour_functions_row
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Motion
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import io.github.nanunic9379.rideplan.ui.reducedMotion
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The two chapters of the guided tour: the basics every rider sees first, and the "More features"
 * chapter (planning, safety, fuel, weather, sharing) that the basics offer at their end and that
 * About and updates can start directly.
 */
enum class TourChapter { BASICS, MORE }

/**
 * The steps of the guided tour (#295), in order, basics first. [key] is the middle part of its
 * strings (`tour_<key>_title`, `tour_<key>_text`), checked in every language by a test.
 *
 * A step with a [target] lights up that element on the real screen, after switching to [page] when
 * one is given; when the element is not on screen it shows a card instead, with [mock] (or the
 * icon) in place of the real thing. Steps without a target always show the card: the features they
 * explain live deeper in the app (an outing, its curves) and the tour must not open or change them.
 */
enum class TourStep(val key: String, val chapter: TourChapter, val target: TourTarget?, val page: Page?, val mock: TourMock?) {
    NEW_RIDE("new_ride", TourChapter.BASICS, TourTarget.NEW_RIDE, Page.HOME, null),
    PLAN("plan", TourChapter.BASICS, TourTarget.PLAN, Page.MAP, TourMock.PLAN),
    NAVIGATE("navigate", TourChapter.BASICS, TourTarget.NAVIGATE, null, TourMock.RIDE_SHEET),
    SHARE("share", TourChapter.BASICS, TourTarget.SHARE, null, TourMock.RIDE_SHEET),
    GROUP("group", TourChapter.BASICS, null, null, TourMock.GROUP),
    GROUPS("groups", TourChapter.BASICS, null, null, TourMock.GROUP),
    GARAGE("garage", TourChapter.BASICS, TourTarget.GARAGE, Page.YOU, null),
    OUTING("outing", TourChapter.BASICS, null, null, TourMock.OUTING),
    STATS("stats", TourChapter.BASICS, null, null, TourMock.STATS),
    REPORT("report", TourChapter.BASICS, null, null, TourMock.REPORT),
    CRASH("crash", TourChapter.BASICS, null, null, TourMock.CRASH),

    LAYERS("layers", TourChapter.MORE, TourTarget.LAYERS, Page.MAP, null),
    PHOTO_SPOTS("photo_spots", TourChapter.MORE, null, null, null),
    ROUTE_OPTIONS("route_options", TourChapter.MORE, null, null, TourMock.PLAN),
    KNOW("know", TourChapter.MORE, null, null, TourMock.RIDE_SHEET),
    WARNINGS("warnings", TourChapter.MORE, null, null, null),
    FIX_IT("fix_it", TourChapter.MORE, null, null, TourMock.RIDE_SHEET),
    FUEL("fuel", TourChapter.MORE, null, null, null),
    WEATHER("weather", TourChapter.MORE, null, null, null),
    RIDE_PLAN("ride_plan", TourChapter.MORE, null, null, null),
    RIDER_PACE("rider_pace", TourChapter.MORE, null, null, null),
    RIDES_SEARCH("rides_search", TourChapter.MORE, null, null, null),
    OFFLINE("offline", TourChapter.MORE, null, null, null),
    VOICE("voice", TourChapter.MORE, null, null, null),
    RIDE_DISPLAY("ride_display", TourChapter.MORE, null, null, null),
    WIDGETS("widgets", TourChapter.MORE, null, null, null),
    NOSTR_WHAT("nostr_what", TourChapter.MORE, null, null, TourMock.RELAYS),
    LIVE_SHARE("live_share", TourChapter.MORE, null, null, TourMock.GROUP),
    NOSTR_KEY("nostr_key", TourChapter.MORE, null, null, null),
    NOSTR_RELAYS("nostr_relays", TourChapter.MORE, null, null, TourMock.RELAYS),
    NOSTR_MODERATION("nostr_moderation", TourChapter.MORE, null, null, null),
    RIDE_FEEDBACK("ride_feedback", TourChapter.MORE, null, null, null),
}

/** What this platform offers that some tour steps are about; a step of a missing feature is skipped. */
data class TourFeatures(val widgets: Boolean = true, val groups: Boolean = true) {
    companion object {
        val All = TourFeatures()

        /** Home-screen widgets and group live sharing exist only where the platform provides them. */
        fun of(platform: PlatformActions?) = TourFeatures(widgets = platform?.homeWidgets != null, groups = platform?.roomShare != null)
    }
}

/** When the guided tour is offered and how each step shows. */
object TourCatalog {
    /**
     * The offer shows once, right after the welcome ([pending]). It waits while the What's New
     * dialog is up (never both in one start) and never shows during navigation.
     */
    fun shouldOffer(pending: Boolean, whatsNewOpen: Boolean, navigating: Boolean, tourOpen: Boolean): Boolean =
        pending && !whatsNewOpen && !navigating && !tourOpen

    /** Whether [step] is shown on a platform with these [features]: a feature the platform lacks has no step. */
    fun available(step: TourStep, features: TourFeatures = TourFeatures.All): Boolean = when (step) {
        TourStep.WIDGETS -> features.widgets
        TourStep.GROUPS -> features.groups
        else -> true
    }

    /** The steps of [chapter] this platform offers, in order. */
    fun steps(chapter: TourChapter, features: TourFeatures = TourFeatures.All): List<TourStep> =
        TourStep.entries.filter { it.chapter == chapter && available(it, features) }

    /** Where [chapter] starts in [TourStep.entries]. */
    fun firstIndex(chapter: TourChapter, features: TourFeatures = TourFeatures.All): Int =
        steps(chapter, features).firstOrNull()?.ordinal ?: TourStep.entries.indexOfFirst { it.chapter == chapter }.coerceAtLeast(0)

    /** The last step of its chapter: the one that ends the tour, or offers the next chapter. */
    fun endsChapter(step: TourStep, features: TourFeatures = TourFeatures.All): Boolean = steps(step.chapter, features).lastOrNull() == step

    /** The end of the basics offers the second chapter, which a rider starting there is already in. */
    fun offersMore(step: TourStep, features: TourFeatures = TourFeatures.All): Boolean =
        step.chapter == TourChapter.BASICS && endsChapter(step, features)

    /** The offered step after [step] in [TourStep.entries], or null at the end. */
    fun after(step: TourStep, features: TourFeatures = TourFeatures.All): TourStep? =
        TourStep.entries.drop(step.ordinal + 1).firstOrNull { available(it, features) }

    /** The offered step before [step] that is not before [startIndex], or null. */
    fun before(step: TourStep, startIndex: Int, features: TourFeatures = TourFeatures.All): TourStep? =
        TourStep.entries.take(step.ordinal).lastOrNull { it.ordinal >= startIndex && available(it, features) }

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

    /**
     * Whether a step has to wait before it can show. A card shows at once. A target waits when the
     * tour has just switched page to reach it ([pageSwitch]) or when it is not fully on screen yet
     * ([bounds]) and its page is one the tour can reach. A step with no page of its own (the ride
     * sheet buttons) never waits: it lights its target if it happens to be there, else shows a card.
     */
    fun needsSettling(step: TourStep, pageSwitch: Boolean, bounds: Rect?, screen: IntSize): Boolean {
        if (step.target == null) return false
        if (pageSwitch) return true
        if (step.page == null) return false
        return !fullyOnScreen(bounds, screen)
    }

    /** Whether [bounds] lies completely inside the overlay of size [screen]. */
    fun fullyOnScreen(bounds: Rect?, screen: IntSize): Boolean =
        bounds != null && bounds.width > 0f && bounds.height > 0f &&
            bounds.left >= 0f && bounds.top >= 0f && bounds.right <= screen.width && bounds.bottom <= screen.height
}

private val TourStep.title: StringResource
    get() = when (this) {
        TourStep.NEW_RIDE -> Res.string.tour_new_ride_title
        TourStep.PLAN -> Res.string.tour_plan_title
        TourStep.NAVIGATE -> Res.string.tour_navigate_title
        TourStep.SHARE -> Res.string.tour_share_title
        TourStep.GROUP -> Res.string.tour_group_title
        TourStep.GARAGE -> Res.string.tour_garage_title
        TourStep.OUTING -> Res.string.tour_outing_title
        TourStep.STATS -> Res.string.tour_stats_title
        TourStep.REPORT -> Res.string.tour_report_title
        TourStep.CRASH -> Res.string.tour_crash_title
        TourStep.LAYERS -> Res.string.tour_layers_title
        TourStep.ROUTE_OPTIONS -> Res.string.tour_route_options_title
        TourStep.KNOW -> Res.string.tour_know_title
        TourStep.WARNINGS -> Res.string.tour_warnings_title
        TourStep.FUEL -> Res.string.tour_fuel_title
        TourStep.PHOTO_SPOTS -> Res.string.tour_photo_spots_title
        TourStep.WEATHER -> Res.string.tour_weather_title
        TourStep.GROUPS -> Res.string.tour_groups_title
        TourStep.FIX_IT -> Res.string.tour_fix_it_title
        TourStep.RIDE_PLAN -> Res.string.tour_ride_plan_title
        TourStep.RIDER_PACE -> Res.string.tour_rider_pace_title
        TourStep.RIDES_SEARCH -> Res.string.tour_rides_search_title
        TourStep.WIDGETS -> Res.string.tour_widgets_title
        TourStep.OFFLINE -> Res.string.tour_offline_title
        TourStep.VOICE -> Res.string.tour_voice_title
        TourStep.RIDE_DISPLAY -> Res.string.tour_ride_display_title
        TourStep.NOSTR_WHAT -> Res.string.tour_nostr_what_title
        TourStep.LIVE_SHARE -> Res.string.tour_live_share_title
        TourStep.NOSTR_KEY -> Res.string.tour_nostr_key_title
        TourStep.NOSTR_RELAYS -> Res.string.tour_nostr_relays_title
        TourStep.NOSTR_MODERATION -> Res.string.tour_nostr_moderation_title
        TourStep.RIDE_FEEDBACK -> Res.string.tour_ride_feedback_title
    }

private val TourStep.text: StringResource
    get() = when (this) {
        TourStep.NEW_RIDE -> Res.string.tour_new_ride_text
        TourStep.PLAN -> Res.string.tour_plan_text
        TourStep.NAVIGATE -> Res.string.tour_navigate_text
        TourStep.SHARE -> Res.string.tour_share_text
        TourStep.GROUP -> Res.string.tour_group_text
        TourStep.GARAGE -> Res.string.tour_garage_text
        TourStep.OUTING -> Res.string.tour_outing_text
        TourStep.STATS -> Res.string.tour_stats_text
        TourStep.REPORT -> Res.string.tour_report_text
        TourStep.CRASH -> Res.string.tour_crash_text
        TourStep.LAYERS -> Res.string.tour_layers_text
        TourStep.ROUTE_OPTIONS -> Res.string.tour_route_options_text
        TourStep.KNOW -> Res.string.tour_know_text
        TourStep.WARNINGS -> Res.string.tour_warnings_text
        TourStep.FUEL -> Res.string.tour_fuel_text
        TourStep.PHOTO_SPOTS -> Res.string.tour_photo_spots_text
        TourStep.WEATHER -> Res.string.tour_weather_text
        TourStep.GROUPS -> Res.string.tour_groups_text
        TourStep.FIX_IT -> Res.string.tour_fix_it_text
        TourStep.RIDE_PLAN -> Res.string.tour_ride_plan_text
        TourStep.RIDER_PACE -> Res.string.tour_rider_pace_text
        TourStep.RIDES_SEARCH -> Res.string.tour_rides_search_text
        TourStep.WIDGETS -> Res.string.tour_widgets_text
        TourStep.OFFLINE -> Res.string.tour_offline_text
        TourStep.VOICE -> Res.string.tour_voice_text
        TourStep.RIDE_DISPLAY -> Res.string.tour_ride_display_text
        TourStep.NOSTR_WHAT -> Res.string.tour_nostr_what_text
        TourStep.LIVE_SHARE -> Res.string.tour_live_share_text
        TourStep.NOSTR_KEY -> Res.string.tour_nostr_key_text
        TourStep.NOSTR_RELAYS -> Res.string.tour_nostr_relays_text
        TourStep.NOSTR_MODERATION -> Res.string.tour_nostr_moderation_text
        TourStep.RIDE_FEEDBACK -> Res.string.tour_ride_feedback_text
    }

private val TourStep.icon: ImageVector
    get() = when (this) {
        TourStep.NEW_RIDE -> AppIcons.Add
        TourStep.PLAN -> AppIcons.Map
        TourStep.NAVIGATE -> AppIcons.Route
        TourStep.SHARE -> AppIcons.Share
        TourStep.GROUP -> AppIcons.Group
        TourStep.GARAGE -> AppIcons.Moto
        TourStep.OUTING -> AppIcons.History
        TourStep.STATS -> AppIcons.Chart
        TourStep.REPORT -> AppIcons.Document
        TourStep.CRASH -> AppIcons.Warning
        TourStep.LAYERS -> AppIcons.Layers
        TourStep.ROUTE_OPTIONS -> AppIcons.Tune
        TourStep.KNOW -> AppIcons.Info
        TourStep.WARNINGS -> AppIcons.Shield
        TourStep.FUEL -> AppIcons.Fuel
        TourStep.PHOTO_SPOTS -> AppIcons.PhotoSpotMarker
        TourStep.WEATHER -> AppIcons.Cloud
        TourStep.GROUPS -> AppIcons.Group
        TourStep.FIX_IT -> AppIcons.Wrench
        TourStep.RIDE_PLAN -> AppIcons.Calendar
        TourStep.RIDER_PACE -> AppIcons.History
        TourStep.RIDES_SEARCH -> AppIcons.Search
        TourStep.WIDGETS -> AppIcons.Phone
        TourStep.OFFLINE -> AppIcons.Download
        TourStep.VOICE -> AppIcons.Mic
        TourStep.RIDE_DISPLAY -> AppIcons.Route
        TourStep.NOSTR_WHAT -> AppIcons.Share
        TourStep.LIVE_SHARE -> AppIcons.Group
        TourStep.NOSTR_KEY -> AppIcons.Lock
        TourStep.NOSTR_RELAYS -> AppIcons.Storage
        TourStep.NOSTR_MODERATION -> AppIcons.Flag
        TourStep.RIDE_FEEDBACK -> AppIcons.Star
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

/** The question of Settings, About and updates: start the tour from the basics or from "More features". */
@Composable
fun TourChapterDialog(onPick: (TourChapter) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.tour_open)) },
        text = { Text(stringResource(Res.string.tour_chapter_pick)) },
        confirmButton = {
            TextButton(onClick = { onPick(TourChapter.BASICS) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.tour_chapter_basics))
            }
        },
        dismissButton = {
            TextButton(onClick = { onPick(TourChapter.MORE) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                Text(stringResource(Res.string.tour_chapter_more))
            }
        },
    )
}

/** What the overlay shows: kept while the next step settles, so a tap on Next never blanks the screen. */
private class ShownStep {
    var step: TourStep? = null
    var view: TourCatalog.View? = null
    var spot: Rect? = null
}

/**
 * The guided tour over the app (#295): the screen dims, the element a step talks about stays lit
 * and a callout beside it explains it; deeper features get a card with a small animated drawing.
 * It has two chapters ([TourChapter]): it starts at the chapter [RideScreenState.tourChapter] says,
 * and the end of the basics can go on into "More features".
 *
 * It only looks: it may switch the bottom tab to reach an element, and on close it puts back the
 * tab and the pages that were open. It never creates or changes rides, stops or settings. Every
 * touch outside its buttons is swallowed, and the app under it is hidden from TalkBack by [App].
 *
 * Next is instant: a card shows at once, and a step that points at something keeps the previous
 * step on screen until its target is in place (a few frames, longer only when the page changes or
 * the target has to scroll into view), never a blank screen in between.
 */
@Composable
fun TourOverlay(rides: RideScreenState, targets: TourTargets, onClose: () -> Unit, features: TourFeatures = TourFeatures.All) {
    val all = TourStep.entries
    val startIndex = remember { TourCatalog.firstIndex(rides.tourChapter, features) }
    var index by rememberSaveable { mutableIntStateOf(startIndex) }
    val step = all[index.coerceIn(0, all.lastIndex)]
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
    var origin0 by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // A step that points at something waits for its target; a card does not wait at all.
    var settled by remember { mutableStateOf<TourStep?>(null) }
    LaunchedEffect(step) {
        val target = step.target
        val page = step.page
        val switching = page != null && rides.ride == null && (rides.page != page || rides.stack.isNotEmpty())
        if (switching && page != null) rides.tab(page)
        val now = target?.let { targets.bounds(it)?.translate(-origin0) }
        if (target != null && TourCatalog.needsSettling(step, switching, now, size)) {
            // The target appears once its page is up and stops moving when the page has settled;
            // a target in a scrolling page is scrolled into view, then the bounds settle again.
            targets.awaitStable(target, APPEAR_MS)
            targets.bringIntoView(target)
            targets.awaitStable(target, SCROLL_MS)
        }
        settled = step
    }
    val density = LocalDensity.current
    val minSide = with(density) { 8.dp.toPx() }
    val shown = remember { ShownStep() }
    val bounds = step.target?.let { targets.bounds(it) }?.translate(-origin0)
    if (step.target == null || settled == step) {
        val view = TourCatalog.view(step, TourCatalog.visible(bounds, size, minSide))
        shown.step = step
        shown.view = view
        shown.spot = if (view is TourCatalog.View.Spotlight) bounds else null
    }
    val current = shown.step
    val view = shown.view
    val spot = shown.spot
    val close = onClose
    val back: () -> Unit = { if (current != null) TourCatalog.before(current, startIndex, features)?.let { index = it.ordinal } }
    val next: () -> Unit = {
        if (current != null) {
            val following = TourCatalog.after(current, features)
            if (TourCatalog.endsChapter(current, features) || following == null) close() else index = following.ordinal
        }
    }
    val more: () -> Unit = { index = TourCatalog.firstIndex(TourChapter.MORE, features) }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                origin0 = it.boundsInWindow().topLeft
                size = it.size
            }
            // Touches never reach the app under the tour: being hit on top of it is enough. Nothing is consumed
            // here, or a finger that moves a little would cancel the scroll and the buttons of the card (#991).
            .pointerInput(Unit) {},
    ) {
        Dim(spot)
        if (current != null && view != null) {
            val chapterSteps = TourCatalog.steps(current.chapter, features)
            val content: @Composable (Boolean, @Composable () -> Unit) -> Unit = { compact, top ->
                StepContent(
                    step = current,
                    position = chapterSteps.indexOf(current) + 1,
                    count = chapterSteps.size,
                    compact = compact,
                    canBack = TourCatalog.before(current, startIndex, features) != null,
                    last = TourCatalog.endsChapter(current, features),
                    offersMore = TourCatalog.offersMore(current, features),
                    onBack = back,
                    onNext = next,
                    onMore = more,
                    onClose = close,
                    top = top,
                )
            }
            when (view) {
                is TourCatalog.View.Spotlight -> if (spot != null) Callout(spot) { content(true) {} }
                is TourCatalog.View.Card -> CardStep(current, view.mock) { top -> content(false, top) }
            }
        }
    }
}

/** How long a target may take to show up after its page was switched, and to settle after scrolling. */
private const val APPEAR_MS = 450L
private const val SCROLL_MS = 350L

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
            ) { content() }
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
private fun CardStep(step: TourStep, mock: TourMock?, content: @Composable (@Composable () -> Unit) -> Unit) {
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
                    Box(Modifier.weight(0.58f)) { content {} }
                }
            } else {
                content { Picture(step, mock, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) }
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
 * Progress, Skip, title, text and Back/Next. The title and text are a polite live region, so
 * TalkBack reads each new step (not the function fold); the buttons are at least [Touch.Min] tall. At the end of the
 * basics ([offersMore]) a first button goes on into "More features" and Done ends the tour.
 * [top] and the words scroll; the buttons stay in view under them, however long the step is (#991).
 */
@Composable
private fun StepContent(
    step: TourStep,
    position: Int,
    count: Int,
    compact: Boolean,
    canBack: Boolean,
    last: Boolean,
    offersMore: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onMore: () -> Unit,
    onClose: () -> Unit,
    top: @Composable () -> Unit = {},
) {
    val tourName = stringResource(Res.string.tour_open)
    val edge = if (compact) 8.dp else 12.dp
    Column(
        Modifier.semantics {
            paneTitle = tourName
            traversalIndex = -1f
        },
    ) {
      // Every step starts from its top.
      Column(Modifier.weight(1f, fill = false).verticalScroll(key(step) { rememberScrollState() })) {
        top()
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = edge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.tour_progress, position, count),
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
        // Only the title and the text are announced when the step changes; the function fold below
        // stays outside the live region, so opening it does not make TalkBack read the step again.
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
        // "More features" steps say which functions they cover and where each one lives (#885).
        val functions = TourFunctions.of(step)
        if (functions.isNotEmpty()) key(step) { TourFunctionsFold(functions.map { stringResource(it) }) }
        if (last) {
            Text(
                stringResource(Res.string.tour_reopen_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        }
      }
      Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = edge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (offersMore) {
            Button(
                onClick = onMore,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min).padding(top = 4.dp),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.tour_show_more), textAlign = TextAlign.Center) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onBack,
                enabled = canBack,
                modifier = Modifier.weight(1f).heightIn(min = Touch.Min),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.tour_back), textAlign = TextAlign.Center) }
            val doneLabel = stringResource(if (last) Res.string.tour_done else Res.string.tour_next)
            if (offersMore) {
                OutlinedButton(onClick = onNext, modifier = Modifier.weight(1f).heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(doneLabel, textAlign = TextAlign.Center)
                }
            } else {
                Button(onClick = onNext, modifier = Modifier.weight(1f).heightIn(min = Touch.Min), shape = Radius.Control) {
                    Text(doneLabel, textAlign = TextAlign.Center)
                }
            }
        }
      }
    }
}

/**
 * The collapsed row "Included functions (N)" of a "More features" step (#885): a tap opens the list
 * of functions, each with where to find it or its switch. The row is at least [Touch.Min] tall and
 * the list opens without motion when the rider asked for reduced motion. [entries] are the
 * "Function|Where" texts of [TourFunctions].
 */
@Composable
internal fun TourFunctionsFold(entries: List<String>, startOpen: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val label = stringResource(Res.string.tour_functions_row, entries.size)
    val state = stringResource(if (open) Res.string.tour_functions_expanded else Res.string.tour_functions_collapsed)
    Column(Modifier.fillMaxWidth().clip(Radius.Control).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Touch.Min)
                .clickable(role = Role.Button) { open = !open }
                .semantics(mergeDescendants = true) { stateDescription = state }
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Icon(
                AppIcons.Chevron,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.rotate(if (open) -90f else 90f),
            )
        }
        AnimatedVisibility(open, enter = Motion.reveal, exit = Motion.conceal) {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                for (entry in entries) {
                    val (name, where) = TourFunctions.split(entry)
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                        if (where != null) {
                            Text(where, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** A "More features" card as it looks in the tour, for the screenshot tests: [expanded] opens its function list. */
@Composable
fun TourStepCardPreview(step: TourStep, expanded: Boolean) {
    Surface(shape = Radius.Sheet, color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        val chapterSteps = TourCatalog.steps(step.chapter)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(Res.string.tour_progress, chapterSteps.indexOf(step) + 1, chapterSteps.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(step.title), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(stringResource(step.text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TourFunctionsFold(TourFunctions.of(step).map { stringResource(it) }, startOpen = expanded)
        }
    }
}
