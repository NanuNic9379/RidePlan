package io.github.nanunic9379.rideplan.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.nanunic9379.rideplan.RideDetectionRuntime
import io.github.nanunic9379.rideplan.profile.REFUEL_UNDO_MS
import io.github.nanunic9379.rideplan.profile.markRefuelled
import io.github.nanunic9379.rideplan.profile.undoRefuel
import java.util.concurrent.TimeUnit

/**
 * What the buttons of the fuel widget do (#878). They run in the background and open nothing: the profile is updated
 * through its store with the file written before they return ([update] with `durable`), then the widgets are drawn
 * again from the new summary. The widget carries no bike id: the default bike, as in the summary the widget shows.
 */
object FuelWidgetActions {
    /** "Filled up": the tank is full now. */
    suspend fun filledUp(context: Context) {
        val app = context.applicationContext
        val store = RideDetectionRuntime.store(app)
        store.update(durable = true) { it.markRefuelled(null, store.time()) }
        // The Undo button goes after 2 minutes; the widget is not drawn again by itself, so a worker does it.
        // Queued before the redraw, so a failed redraw cannot leave the Undo button on the widget for good.
        WorkManager.getInstance(app).enqueueUniqueWork(
            UNDO_EXPIRY,
            androidx.work.ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UndoExpiryWorker>().setInitialDelay(REFUEL_UNDO_MS + 1_000L, TimeUnit.MILLISECONDS).build(),
        )
        HomeWidgets.writeAndWait(app, store)
    }

    /** "Undo": back to what the bike held before the fill-up, only within 2 minutes of it. */
    suspend fun undo(context: Context) {
        val app = context.applicationContext
        val store = RideDetectionRuntime.store(app)
        store.update(durable = true) { it.undoRefuel(null, store.time()) }
        HomeWidgets.writeAndWait(app, store)
    }

    private const val UNDO_EXPIRY = "fuel-widget-undo-expiry"
}

class FilledUpAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = FuelWidgetActions.filledUp(context)
}

class UndoFilledUpAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = FuelWidgetActions.undo(context)
}

/** Draws the widgets again when the Undo window is over: the summary then no longer offers it. */
class UndoExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // The summary did not change, only the time did: draw the widgets again.
        RidePlanWidget.refresh(applicationContext)
        return Result.success()
    }
}
