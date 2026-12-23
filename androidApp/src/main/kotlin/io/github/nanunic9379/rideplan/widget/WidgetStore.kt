package io.github.nanunic9379.rideplan.widget

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the launcher widgets read (#643): a private preferences file, outside every backup, with
 * one [WidgetConfig] per Android widget id and the one [WidgetSummary] the app saves. The widget
 * never reads the app's own profile, so a widget refresh never loads the rides.
 */
class WidgetStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** null: this widget was never set up (or it was restored on a new phone): it asks to be set up. */
    fun config(widgetId: Int): WidgetConfig? = WidgetConfig.decode(prefs.getString(configKey(widgetId), null))

    fun saveConfig(widgetId: Int, config: WidgetConfig) {
        prefs.edit().putString(configKey(widgetId), config.encode()).apply()
        changed()
    }

    /** The widgets were removed from the home screen: their set-up goes with them. */
    fun remove(widgetIds: IntArray) {
        prefs.edit().apply { widgetIds.forEach { remove(configKey(it)) } }.apply()
    }

    /** The launcher restored widgets under new ids: each keeps its set-up. */
    fun remap(oldIds: IntArray, newIds: IntArray) {
        val edit = prefs.edit()
        oldIds.zip(newIds).forEach { (old, new) ->
            prefs.getString(configKey(old), null)?.let { edit.putString(configKey(new), it).remove(configKey(old)) }
        }
        edit.apply()
        changed()
    }

    fun summary(): WidgetSummary? = WidgetSummary.decode(prefs.getString(SUMMARY, null))

    /** Whether the rider allowed the summary (Settings): without it the widgets say how to turn it on. */
    var summaryAllowed: Boolean
        get() = prefs.getBoolean(ALLOWED, false)
        set(value) { prefs.edit().putBoolean(ALLOWED, value).apply() }

    /** The text of the summary just saved, to skip a write when nothing changed. */
    fun savedSummaryText(): String? = prefs.getString(SUMMARY, null)

    fun saveSummary(summary: WidgetSummary?) {
        prefs.edit().apply { if (summary == null) remove(SUMMARY) else putString(SUMMARY, summary.encode()) }.apply()
        changed()
    }

    /** The saved places the "Go to" tiles read (#755): null until the app wrote them. */
    fun places(): WidgetPlaces? = WidgetPlaces.decode(prefs.getString(PLACES, null))

    /** The text of the places just saved, to skip a write when nothing changed. */
    fun savedPlacesText(): String? = prefs.getString(PLACES, null)

    /** [places] null: no widget needs them (or none is placed), so no name is kept. */
    fun savePlaces(places: WidgetPlaces?) {
        prefs.edit().apply { if (places == null) remove(PLACES) else putString(PLACES, places.encode()) }.apply()
        changed()
    }

    private fun changed() { version.value += 1 }

    companion object {
        private const val FILE = "home_widgets"
        private const val SUMMARY = "summary"
        private const val ALLOWED = "summary_allowed"
        private const val PLACES = "places"
        private fun configKey(id: Int) = "config_$id"

        /** Counts every change: a widget being drawn collects it and draws again. */
        private val version = MutableStateFlow(0)
        val changes: StateFlow<Int> get() = version
    }
}
