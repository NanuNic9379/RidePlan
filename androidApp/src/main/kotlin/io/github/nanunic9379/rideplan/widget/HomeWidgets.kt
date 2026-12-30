package io.github.nanunic9379.rideplan.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.snapshotFlow
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.nanunic9379.rideplan.RideDetectionRuntime
import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.unitsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Keeps the summary the launcher widgets read up to date (#643). It works only while the rider
 * allowed it in Settings, and only when a widget is placed: with no widget there is nothing to
 * write. It never starts location, GPS or network work. The widgets draw again only when the
 * saved summary really changed.
 */
object HomeWidgets {
    /** Watches the profile while the activity lives; changes are gathered for a few seconds before one write. */
    @OptIn(FlowPreview::class)
    fun watch(context: Context, profile: ProfileStore, scope: CoroutineScope): Job {
        val app = context.applicationContext
        return scope.launch(Dispatchers.Default) {
            snapshotFlow { profile.data }.debounce(DEBOUNCE_MS).collect { sync(app, profile) }
        }
    }

    /** Writes the summary now (the set-up screen just turned it on); [force] also when no widget is placed yet. */
    fun writeNow(context: Context, profile: ProfileStore) {
        val app = context.applicationContext
        CoroutineScopeHolder.scope.launch(Dispatchers.Default) { sync(app, profile, force = true) }
    }

    /** The profile changed with no activity to [watch] it (a ride recorded in the background): the widgets follow. */
    fun update(context: Context) {
        val app = context.applicationContext
        CoroutineScopeHolder.scope.launch(Dispatchers.Default) { sync(app, RideDetectionRuntime.store(app)) }
    }

    /** A new day began: the days to a service, the next ride, "Today" and "Tomorrow" are others, also with the app never opened. */
    internal suspend fun newDay(context: Context) {
        val app = context.applicationContext
        if (placed(app) == 0) return
        sync(app, RideDetectionRuntime.store(app))
        RidePlanWidget.refresh(app)
    }

    /** Queues [newDay] for shortly after the next midnight, one at a time and only while a widget is placed; it wakes nothing up. */
    internal fun scheduleNewDay(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP) {
        if (placed(context) == 0) return
        val wait = WidgetSummaries.untilNextDay(System.currentTimeMillis(), ::localUtcOffsetMinutes) + NEW_DAY_MARGIN_MS
        WorkManager.getInstance(context).enqueueUniqueWork(
            NEW_DAY, policy, OneTimeWorkRequestBuilder<WidgetNewDayWorker>().setInitialDelay(wait, TimeUnit.MILLISECONDS).build(),
        )
    }

    /**
     * Writes the summary now and returns when it is saved and the widgets are asked to draw again. For a widget button
     * (#916): its callback may be the only thing running in the process, so the work must finish before the callback
     * returns, not in a scope the system can freeze right after.
     */
    suspend fun writeAndWait(context: Context, profile: ProfileStore) = sync(context.applicationContext, profile, force = true)

    /** One at a time, and the profile is read inside: a slower write never puts older figures back. */
    private val syncing = Mutex()

    private suspend fun sync(context: Context, profile: ProfileStore, force: Boolean = false) = syncing.withLock {
        val data = profile.data
        val store = WidgetStore(context)
        val allowed = data.settings.widgetSummary
        var changed = store.summaryAllowed != allowed
        store.summaryAllowed = allowed
        if (!allowed) {
            // Turned off: what was saved goes, and the widgets say how to turn it on again.
            if (store.savedSummaryText() != null) {
                store.saveSummary(null)
                changed = true
            }
        } else if (force || placed(context) > 0) {
            val now = System.currentTimeMillis()
            val miles = data.settings.unitsFor(Locale.getDefault().country) == Units.MILES
            val summary = WidgetSummaries.from(data, now, ::localUtcOffsetMinutes, miles)
            // The time of the write alone is no change: it would draw every widget again for nothing.
            val saved = WidgetSummary.decode(store.savedSummaryText())
            if (saved == null || summary.copy(updatedAt = saved.updatedAt) != saved) {
                store.saveSummary(summary)
                changed = true
            }
        }
        if (syncPlaces(context, store, data, force)) changed = true
        if (changed) RidePlanWidget.refresh(context)
        scheduleNewDay(context)
    }

    /**
     * Saves the places the "Go to" tiles read (#755): the names, pins and ids, never the coordinates. They depend on the
     * "Go to" switch (Saved places on the map), not on the widget summary; with no widget placed nothing is kept.
     */
    private fun syncPlaces(context: Context, store: WidgetStore, data: io.github.nanunic9379.rideplan.profile.ProfileData, force: Boolean): Boolean {
        val wanted = if (force || placed(context) > 0) WidgetPlaces.from(data) else null
        if (store.savedPlacesText() == wanted?.encode()) return false
        store.savePlaces(wanted)
        return true
    }

    /** How many RidePlan widgets are on the home screen. */
    fun placed(context: Context): Int =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, RidePlanWidgetReceiver::class.java)).size

    private const val DEBOUNCE_MS = 3_000L
    private const val NEW_DAY = "widget-new-day"
    private const val NEW_DAY_MARGIN_MS = 60_000L

    private object CoroutineScopeHolder {
        val scope = CoroutineScope(Dispatchers.Default + kotlinx.coroutines.SupervisorJob())
    }
}

/** Counts the days of the widgets again after midnight, then queues itself for the next one. */
class WidgetNewDayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            HomeWidgets.newDay(applicationContext)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Not a failure of the work: the next night, queued behind this one, would fail with it.
            android.util.Log.w("HomeWidgets", "The widgets were not updated for the new day", e)
        }
        // After this one: replacing it would stop it.
        HomeWidgets.scheduleNewDay(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}
