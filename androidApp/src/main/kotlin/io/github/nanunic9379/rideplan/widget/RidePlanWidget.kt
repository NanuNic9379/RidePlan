package io.github.nanunic9379.rideplan.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.nanunic9379.rideplan.InternalEntry
import io.github.nanunic9379.rideplan.R
import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.ride.PlaceShortcut

/**
 * The one RidePlan launcher widget (#643). It draws the summary the app saved ([WidgetStore]) and
 * its own set-up: no GPS, no location, no network, never the app's profile. It draws again only
 * when the app saves a new summary, when the rider changes its set-up, after midnight
 * ([HomeWidgets.newDay]) or on the slow system interval (a day).
 */
class RidePlanWidget : GlanceAppWidget() {
    /** The widget follows its real size, so the number of slots follows the launcher grid. */
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent { Content(widgetId) }
    }

    @Composable
    private fun Content(widgetId: Int) {
        val context = LocalContext.current
        val size = LocalSize.current
        // Collecting the change counter draws the widget again as soon as a new summary or set-up is saved.
        val version by WidgetStore.changes.collectAsState()
        val model = remember(version, size) { current(context, widgetId, WidgetSize.ofDp(size.width.value.toInt(), size.height.value.toInt()), size.height.value.toInt(), WidgetInsets.of(context)) }
        val palette = WidgetPalette.of(model.model.theme)
        val insets = remember(context, size) { WidgetInsets.of(context).forHeight(size.height.value.toInt()) }
        val click = clickAction(context, widgetId, model.config, model.summary, model.model.needsSetup)
        Box(
            modifier = GlanceModifier.fillMaxSize().background(palette.surface.glance()).cornerRadius(insets.cornerDp.dp).padding(horizontal = insets.horizontalDp.dp, vertical = insets.verticalDp.dp).clickable(click),
            contentAlignment = Alignment.TopStart,
        ) {
            Node(model.model.root, palette)
        }
    }

    private class Current(val model: WidgetModel, val config: WidgetConfig?, val summary: WidgetSummary?)

    private fun current(context: Context, widgetId: Int, size: WidgetSize, heightDp: Int, insets: WidgetInsets): Current {
        val store = WidgetStore(context)
        val config = store.config(widgetId)
        val summary = store.summary()
        val now = System.currentTimeMillis()
        val today = ((now + localUtcOffsetMinutes(now) * 60_000L).floorDiv(86_400_000L)).toInt()
        val text = WidgetText(context, summary?.miles == true)
        return Current(WidgetModels.build(text, context, config, summary, store.summaryAllowed, size, today, heightDp, insets = insets, places = store.places()), config, summary)
    }

    private fun clickAction(context: Context, widgetId: Int, config: WidgetConfig?, summary: WidgetSummary?, needsSetup: Boolean) =
        actionStartActivity(
            if (needsSetup) setupIntent(context, widgetId) else WidgetIntents.open(context, widgetId, config?.tapValue ?: WidgetTap.OPEN_APP, summary?.nextRide?.rideId),
        )

    @Composable
    private fun Node(node: WidgetNode, palette: WidgetPalette) {
        when (node) {
            is WidgetNode.Text -> Text(
                node.text,
                maxLines = if (node.role == WidgetRole.NOTE) 3 else 1,
                style = TextStyle(
                    color = if (node.muted || node.role == WidgetRole.LABEL) palette.subtle.glance() else palette.text.glance(),
                    fontSize = WidgetStyle.size(node.role, node.muted).sp,
                    fontWeight = weight(node.role, node.muted),
                ),
            )
            is WidgetNode.Gap -> Spacer(GlanceModifier.height(node.dp.dp))
            is WidgetNode.Button -> Box(
                modifier = GlanceModifier.background(palette.accent.glance()).cornerRadius(18.dp).padding(horizontal = 12.dp, vertical = WidgetStyle.BUTTON_VPAD_DP.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    node.icon?.let { Icon(it, palette.onAccent, WidgetStyle.BUTTON_ICON_DP) ; Spacer(GlanceModifier.width(5.dp)) }
                    Text(node.text, maxLines = 1, style = TextStyle(color = palette.onAccent.glance(), fontSize = WidgetStyle.BUTTON_SP.sp, fontWeight = FontWeight.Bold))
                }
            }
            is WidgetNode.Header -> Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // The real launcher icon in its own colours, never a tinted symbol.
                Image(ImageProvider(R.drawable.widget_app_icon), null, GlanceModifier.size(WidgetStyle.LOGO_DP.dp))
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    node.context,
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(color = palette.text.glance(), fontSize = WidgetStyle.HEADER_SP.sp, fontWeight = FontWeight.Medium),
                )
                if (node.locked) { Icon(WidgetIcon.LOCK, palette.subtle, WidgetStyle.HEADER_ICON_DP); Spacer(GlanceModifier.width(3.dp)) }
                if (node.trailing.isNotEmpty()) {
                    Text(node.trailing, maxLines = 1, style = TextStyle(color = palette.subtle.glance(), fontSize = WidgetStyle.TRAILING_SP.sp))
                }
            }
            is WidgetNode.Link -> Row(verticalAlignment = Alignment.CenterVertically) {
                node.icon?.let { Icon(it, palette.accent, WidgetStyle.LABEL_ICON_DP); Spacer(GlanceModifier.width(4.dp)) }
                Text(node.text, maxLines = 2, style = TextStyle(color = palette.accent.glance(), fontSize = WidgetStyle.LINK_SP.sp, fontWeight = FontWeight.Bold))
            }
            is WidgetNode.Cell -> Column(modifier = GlanceModifier.fillMaxWidth().described(node.description)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    node.icon?.let { Icon(it, palette.subtle, WidgetStyle.LABEL_ICON_DP); Spacer(GlanceModifier.width(3.dp)) }
                    Text(node.label, maxLines = 1, style = TextStyle(color = palette.subtle.glance(), fontSize = WidgetStyle.size(WidgetRole.LABEL, false).sp, fontWeight = FontWeight.Medium))
                }
                Text(
                    node.value,
                    maxLines = 1,
                    style = TextStyle(
                        color = if (node.warn) palette.warn.glance() else if (node.muted) palette.subtle.glance() else palette.text.glance(),
                        fontSize = WidgetStyle.size(node.role, node.muted).sp,
                        fontWeight = weight(node.role, node.muted),
                    ),
                )
                node.bar?.let { bar ->
                    Spacer(GlanceModifier.height(3.dp))
                    LinearProgressIndicator(
                        progress = bar.coerceIn(0f, 1f),
                        modifier = GlanceModifier.fillMaxWidth(),
                        color = if (node.warn) palette.warn.glance() else palette.accent.glance(),
                        backgroundColor = palette.tile.glance(),
                    )
                }
            }
            is WidgetNode.AddTile -> Box(
                modifier = GlanceModifier.fillMaxWidth().height((node.heightDp ?: if (node.compact) WidgetStyle.TILE_COMPACT_DP else WidgetStyle.TILE_DP).dp).background(palette.tile.glance()).cornerRadius(if (node.heightDp != null && node.compact) (node.heightDp / 2).dp else if (node.heightDp != null) 14.dp else 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(WidgetIcon.PLUS, palette.accent, WidgetStyle.LABEL_ICON_DP)
                    Spacer(GlanceModifier.width(3.dp))
                    Text(node.label, maxLines = 1, style = TextStyle(color = palette.accent.glance(), fontSize = WidgetStyle.size(WidgetRole.LABEL, false).sp, fontWeight = FontWeight.Bold))
                }
            }
            is WidgetNode.PlaceTile -> Box(
                modifier = GlanceModifier.fillMaxWidth().height(node.heightDp.dp).background(palette.tile.glance()).cornerRadius(if (node.chip) (node.heightDp / 2).dp else 14.dp).padding(horizontal = if (node.chip) 10.dp else 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (node.chip) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(node.icon, palette.accent, WidgetStyle.PLACE_ICON_DP)
                        Spacer(GlanceModifier.width(6.dp))
                        Text(node.name, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = palette.text.glance(), fontSize = WidgetStyle.PLACE_SP.sp, fontWeight = FontWeight.Medium))
                    }
                } else {
                    Column {
                        Icon(node.icon, palette.accent, WidgetStyle.PLACE_ICON_DP)
                        Text(node.name, maxLines = 1, modifier = GlanceModifier.fillMaxWidth(), style = TextStyle(color = palette.text.glance(), fontSize = WidgetStyle.PLACE_SP.sp, fontWeight = FontWeight.Medium))
                    }
                }
            }
            is WidgetNode.Tap -> {
                val context = LocalContext.current
                // "Filled up" and "Undo" run in the background and open nothing; every tap that opens the app goes through InternalEntry.
                val action = when (val target = node.target) {
                    is WidgetTarget.Place -> actionStartActivity(WidgetIntents.goTo(context, target.placeId))
                    WidgetTarget.PlacesPage -> actionStartActivity(WidgetIntents.places(context))
                    WidgetTarget.PlanRide -> actionStartActivity(WidgetIntents.plan(context))
                    WidgetTarget.Garage -> actionStartActivity(WidgetIntents.garage(context))
                    WidgetTarget.TankSize -> actionStartActivity(WidgetIntents.tankSize(context))
                    WidgetTarget.FuelStation -> actionStartActivity(WidgetIntents.fuelStation(context))
                    WidgetTarget.FilledUp -> actionRunCallback<FilledUpAction>()
                    WidgetTarget.UndoFilledUp -> actionRunCallback<UndoFilledUpAction>()
                }
                Box(modifier = GlanceModifier.fillMaxWidth().semantics { contentDescription = node.description }.clickable(action)) { Node(node.child, palette) }
            }
            is WidgetNode.Line -> Row(modifier = GlanceModifier.fillMaxWidth().described(node.description), verticalAlignment = Alignment.CenterVertically) {
                node.icon?.let { Icon(it, palette.subtle, WidgetStyle.LABEL_ICON_DP); Spacer(GlanceModifier.width(4.dp)) }
                // The value keeps its width; the (short) label is the one that gives way (#748).
                Text(node.label, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = palette.subtle.glance(), fontSize = WidgetStyle.size(WidgetRole.LABEL, false).sp, fontWeight = FontWeight.Medium))
                Spacer(GlanceModifier.width(4.dp))
                Text(node.value, maxLines = 1, style = TextStyle(color = if (node.warn) palette.warn.glance() else if (node.muted) palette.subtle.glance() else palette.text.glance(), fontSize = (if (node.muted) 12 else WidgetStyle.LINE_SP).sp, fontWeight = FontWeight.Bold))
            }
            is WidgetNode.Col -> Column(modifier = if (node.fill) GlanceModifier.fillMaxSize() else GlanceModifier.fillMaxWidth()) {
                // On a tall widget the flex items share the free height, so the content fills the widget.
                node.items.forEach { if (it is WidgetNode.Flex) Spacer(GlanceModifier.defaultWeight()) else Node(it, palette) }
            }
            is WidgetNode.Flex -> Unit
            is WidgetNode.Row -> Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                node.items.forEachIndexed { index, item ->
                    Box(modifier = GlanceModifier.defaultWeight().padding(end = if (index < node.items.lastIndex) WidgetStyle.CELL_GAP_DP.dp else 0.dp)) { Node(item, palette) }
                }
            }
        }
    }

    @Composable
    private fun Icon(icon: WidgetIcon, color: WidgetColor, dp: Int) {
        Image(ImageProvider(icon.res), null, GlanceModifier.size(dp.dp), colorFilter = ColorFilter.tint(color.glance()))
    }

    /** A spoken label that differs from what is drawn (a dash that stands for "No service plan"). */
    private fun GlanceModifier.described(description: String?): GlanceModifier =
        if (description == null) this else semantics { contentDescription = description }

    private fun weight(role: WidgetRole, muted: Boolean): FontWeight = when {
        muted || role == WidgetRole.LABEL -> FontWeight.Medium
        role == WidgetRole.NOTE -> FontWeight.Medium
        else -> FontWeight.Bold
    }

    companion object {
        fun setupIntent(context: Context, widgetId: Int): Intent =
            Intent(context, WidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                // A different address per widget: two widgets must not share one pending intent.
                .setData(Uri.parse("rideplan-widget://setup/$widgetId"))

        /** Draws every placed widget again; cheap when none is placed. */
        suspend fun refresh(context: Context) {
            val manager = GlanceAppWidgetManager(context)
            if (manager.getGlanceIds(RidePlanWidget::class.java).isEmpty()) return
            RidePlanWidget().updateAll(context)
        }

        suspend fun refresh(context: Context, widgetId: Int) {
            val manager = GlanceAppWidgetManager(context)
            val id = runCatching { manager.getGlanceIdBy(widgetId) }.getOrNull() ?: return
            RidePlanWidget().update(context, id)
        }
    }
}

/** The receiver the launcher talks to; it also forgets the set-up of a widget taken off the home screen. */
class RidePlanWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RidePlanWidget()

    // The receiver is exported, so any app can send these broadcasts: the ids are checked against
    // what Android says is bound to this provider before anything of the rider's is changed.
    private fun bound(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, RidePlanWidgetReceiver::class.java))

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        // A widget really taken off the home screen is no longer bound: a still-bound id is a spoof.
        val gone = WidgetIds.unbound(appWidgetIds, bound(context))
        if (gone.isEmpty()) return
        super.onDeleted(context, gone)
        WidgetStore(context).remove(gone)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        val pairs = WidgetIds.restorable(oldWidgetIds, newWidgetIds, bound(context))
        if (pairs.first.isEmpty()) return
        super.onRestored(context, pairs.first, pairs.second)
        WidgetStore(context).remap(pairs.first, pairs.second)
    }
}

/** Which widget ids of a broadcast may be believed: pure, so it is tested without a launcher. */
object WidgetIds {
    /** The ids of [claimed] that Android no longer has bound to the provider: the ones really deleted. */
    fun unbound(claimed: IntArray, bound: IntArray): IntArray = claimed.filter { it !in bound.toSet() }.toIntArray()

    /** The (old, new) pairs whose new id is bound to the provider; the rest of a restore is ignored. */
    fun restorable(oldIds: IntArray, newIds: IntArray, bound: IntArray): Pair<IntArray, IntArray> {
        val pairs = oldIds.zip(newIds).filter { (_, new) -> new in bound.toSet() }
        return pairs.map { it.first }.toIntArray() to pairs.map { it.second }.toIntArray()
    }
}

/** What a tap on the widget opens: only screens, never recording, GPS or navigation by itself. */
object WidgetIntents {
    const val ACTION = "io.github.nanunic9379.rideplan.WIDGET_TAP"
    const val EXTRA_TARGET = "widget_target"
    const val EXTRA_RIDE_ID = "widget_ride_id"

    /** The target of a tap on the "Add" tile or the empty state of the Places widget (#755). */
    const val TARGET_PLACES = "places"

    /** The empty-state actions: where a missing fact is added. They reuse [ACTION], so no new internal action is needed. */
    const val TARGET_PLAN = "plan"
    const val TARGET_GARAGE = "garage"

    /** The tank size sheet over the map (#920): the fix of a fuel widget with no tank size. */
    const val TARGET_TANK = "tank"

    /**
     * A tile of the Places widget (#755): the first widget tap that starts something. The intent goes through the
     * non-exported entry activity, carries the place id only and nothing else: no name, no coordinates. The app looks the
     * place up when it is tapped; a place deleted meanwhile is handled there. The address makes every tile its own
     * pending intent.
     */
    fun goTo(context: Context, placeId: String): Intent =
        InternalEntry.wrap(context, Intent())
            .setAction(PlaceShortcut.ACTION)
            .putExtra(PlaceShortcut.EXTRA_PLACE_ID, placeId)
            .setData(Uri.Builder().scheme("rideplan-widget").authority("go").appendPath(placeId).build())

    /** The "Fuel station" button (#878), shown only in reserve. Carries no position: the app reads it when the button is tapped. */
    const val ACTION_FUEL_STATION = "io.github.nanunic9379.rideplan.FUEL_STATION"

    fun fuelStation(context: Context): Intent =
        InternalEntry.wrap(context, Intent())
            .setAction(ACTION_FUEL_STATION)
            .setData(Uri.parse("rideplan-widget://fuel-station"))

    /** Opens the Saved places page, to add the first or one more place. */
    fun places(context: Context): Intent =
        InternalEntry.wrap(context, Intent())
            .setAction(ACTION)
            .putExtra(EXTRA_TARGET, TARGET_PLACES)
            .setData(Uri.parse("rideplan-widget://places"))

    /** Opens the map tab to plan a ride: the action of an empty ride, planned-ride or fuel widget. */
    fun plan(context: Context): Intent =
        InternalEntry.wrap(context, Intent())
            .setAction(ACTION)
            .putExtra(EXTRA_TARGET, TARGET_PLAN)
            .setData(Uri.parse("rideplan-widget://plan"))

    /** Opens the Garage: the action of an empty bike or fuel widget. */
    fun garage(context: Context): Intent =
        InternalEntry.wrap(context, Intent())
            .setAction(ACTION)
            .putExtra(EXTRA_TARGET, TARGET_GARAGE)
            .setData(Uri.parse("rideplan-widget://garage"))

    /** Opens the tank size sheet (#920). */
    fun tankSize(context: Context): Intent =
        InternalEntry.wrap(context, Intent())
            .setAction(ACTION)
            .putExtra(EXTRA_TARGET, TARGET_TANK)
            .setData(Uri.parse("rideplan-widget://tank"))

    /** Goes through the non-exported entry activity: MainActivity ignores [ACTION] from anywhere else. */
    fun open(context: Context, widgetId: Int, tap: WidgetTap, nextRideId: String?): Intent =
        InternalEntry.wrap(context, Intent())
            .setAction(ACTION)
            .putExtra(EXTRA_TARGET, tap.id)
            .apply { if (tap == WidgetTap.NEXT_RIDE && nextRideId != null) putExtra(EXTRA_RIDE_ID, nextRideId) }
            .setData(Uri.parse("rideplan-widget://tap/$widgetId/${tap.id}"))
}
