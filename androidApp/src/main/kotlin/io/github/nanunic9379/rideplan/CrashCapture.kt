package io.github.nanunic9379.rideplan

import android.content.Context
import android.os.Build
import io.github.nanunic9379.rideplan.personal.CrashReport
import io.github.nanunic9379.rideplan.personal.ProblemReport
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Local crash capture (#388). The last uncaught exception goes to one private file (stack trace,
 * app version, Android version, phone model; ride data stripped by [CrashReport]). Nothing is
 * sent: the rider chooses whether to share it. Off with the switch in Info.
 */
object CrashCapture {
    private const val FILE = "crash-report.txt"
    private const val PREFS = "crash_capture"
    private const val KEY_ENABLED = "enabled"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { if (enabled(app)) write(app, error) }
            if (previous != null) previous.uncaughtException(thread, error) else throw error
        }
    }

    private fun write(context: Context, error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val text = CrashReport.format(
            BuildConfig.VERSION_NAME,
            "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            ProblemReport.model(Build.MANUFACTURER, Build.MODEL),
            trace,
        )
        // Overwritten: only the last crash is kept.
        file(context).writeText(text)
    }

    private fun file(context: Context) = File(context.filesDir, FILE)

    fun report(context: Context): String? = file(context).takeIf { it.isFile }?.let { runCatching { it.readText() }.getOrNull() }

    fun delete(context: Context) {
        file(context).delete()
    }

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
        if (!value) delete(context)
    }
}
