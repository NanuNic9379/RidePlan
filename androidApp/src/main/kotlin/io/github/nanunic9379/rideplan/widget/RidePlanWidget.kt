package io.github.nanunic9379.rideplan.widget

import android.appwidget.AppWidgetManager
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
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.nanunic9379.rideplan.MainActivity
import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes

/**
 * The one RidePlan launcher widget (#643). It draws the summary the app saved ([WidgetStore]) and
 * its own set-up: no GPS, no location, no network, never the app's profile. It draws again only
 * when the app saves a new summary, when the rider changes its set-up, or on the slow system
 * interval (a day).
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
        val model = remember(version, size) { current(context, widgetId, WidgetSize.ofDp(size.width.value.toInt(), size.height.value.toInt())) }
        val palette = WidgetPalette.of(model.model.theme)
        val click = clickAction(context, widgetId, model.config, model.summary, model.model.needsSetup)
        Box(
            modifier = GlanceModifier.fillMaxSize().background(palette.surface.glance()).cornerRadius(20.dp).padding(10.dp).clickable(click),
            contentAlignment = Alignment.CenterStart,
        ) {
            Node(model.model.root, palette)
        }
    }

    private class Current(val model: WidgetModel, val config: WidgetConfig?, val summary: WidgetSummary?)

    private fun current(context: Context, widgetId: Int, size: WidgetSize): Current {
        val store = WidgetStore(context)
        val config = store.config(widgetId)
        val summary = store.summary()
        val now = System.currentTimeMillis()
        val today = ((now + localUtcOffsetMinutes(now) * 60_000L).floorDiv(86_400_000L)).toInt()
        val text = WidgetText(context, summary?.miles == true)
        return Current(WidgetModels.build(text, context, config, summary, store.summaryAllowed, size, today), config, summary)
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
                    color = if (node.muted || node.role == WidgetRole.LABEL || node.role == WidgetRole.NOTE) palette.subtle.glance() else palette.text.glance(),
                    fontSize = when (node.role) {
                        WidgetRole.HERO -> 26.sp
                        WidgetRole.TITLE -> 20.sp
                WidgetRole.COMPACT -> 17.sp
                        WidgetRole.VALUE -> if (node.muted) 12.sp else 14.sp
                        WidgetRole.LABEL -> 10.sp
                        WidgetRole.NOTE -> 13.sp
                    },
                    fontWeight = if (node.role == WidgetRole.LABEL || node.role == WidgetRole.NOTE || node.muted) FontWeight.Normal else FontWeight.Bold,
                ),
            )
            is WidgetNode.Gap -> Spacer(GlanceModifier.height(node.dp.dp))
            is WidgetNode.Button -> Box(
                modifier = GlanceModifier.background(palette.accent.glance()).cornerRadius(18.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(node.text, maxLines = 1, style = TextStyle(color = palette.onAccent.glance(), fontSize = 13.sp, fontWeight = FontWeight.Bold))
            }
            is WidgetNode.Col -> Column(modifier = GlanceModifier.fillMaxWidth()) { node.items.forEach { Node(it, palette) } }
            is WidgetNode.Row -> Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                node.items.forEach { item -> Box(modifier = GlanceModifier.defaultWeight()) { Node(item, palette) } }
            }
        }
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

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetStore(context).remove(appWidgetIds)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        WidgetStore(context).remap(oldWidgetIds, newWidgetIds)
    }
}

/** What a tap on the widget opens: only screens, never recording, GPS or navigation by itself. */
object WidgetIntents {
    const val ACTION = "io.github.nanunic9379.rideplan.WIDGET_TAP"
    const val EXTRA_TARGET = "widget_target"
    const val EXTRA_RIDE_ID = "widget_ride_id"

    fun open(context: Context, widgetId: Int, tap: WidgetTap, nextRideId: String?): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION)
            .putExtra(EXTRA_TARGET, tap.id)
            .apply { if (tap == WidgetTap.NEXT_RIDE && nextRideId != null) putExtra(EXTRA_RIDE_ID, nextRideId) }
            .setData(Uri.parse("rideplan-widget://tap/$widgetId/${tap.id}"))
}
