package io.github.nanunic9379.rideplan

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import java.security.MessageDigest
import java.util.UUID

/**
 * Entry points only the app itself may use: launcher shortcuts, widget taps (and the widget place
 * shortcuts to come). [MainActivity] is exported, so any app could send it these actions; an action
 * here starts or opens something only when it arrives through [InternalEntryActivity], which is not
 * exported, and carries this process's secret.
 *
 * To add an internal action: put its name in [ACTIONS], build the shortcut or widget intent with
 * [wrap] (never `Intent(context, MainActivity::class.java)`), and handle it in `MainActivity.handle`.
 */
object InternalEntry {
    /** Actions MainActivity honors only from [InternalEntryActivity]. */
    val ACTIONS: Set<String> = setOf(
        "io.github.nanunic9379.rideplan.START_AUTOMATIC_RIDE",
        "io.github.nanunic9379.rideplan.OPEN_RIDE",
        "io.github.nanunic9379.rideplan.WIDGET_TAP",
        // Saved places (#755): a widget tile or a place shortcut starts a quick trip, so only the app may send it.
        "io.github.nanunic9379.rideplan.GO_TO_PLACE",
        // The widget's "Fuel station" button (#878): looks for a station and starts a quick trip, so only the app may send it.
        "io.github.nanunic9379.rideplan.FUEL_STATION",
    )

    private const val EXTRA_TOKEN = "internal_entry_token"

    /** Random per process: another app cannot read or guess it, and a restarted process has a new one. */
    private val token: String by lazy { UUID.randomUUID().toString() }

    /** [intent] (action, data and extras) sent through the non-exported entry activity. */
    fun wrap(context: Context, intent: Intent): Intent =
        Intent(intent).setComponent(android.content.ComponentName(context, InternalEntryActivity::class.java))

    /** Whether MainActivity may act on [intent]: any other action, or an internal one that came through here. */
    fun allowed(intent: Intent?): Boolean {
        val action = intent?.action ?: return true
        if (action !in ACTIONS) return true
        val given = intent.getStringExtra(EXTRA_TOKEN) ?: return false
        return MessageDigest.isEqual(given.toByteArray(), token.toByteArray())
    }

    internal fun stamp(intent: Intent): Intent = intent.putExtra(EXTRA_TOKEN, token)
}

/**
 * Not exported: only the app (its shortcuts and widget, which Android runs with the app's identity)
 * can start it. It hands the intent to MainActivity with the process secret and finishes at once.
 */
class InternalEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incoming = intent
        val action = incoming?.action
        if (savedInstanceState == null && action != null && action in InternalEntry.ACTIONS) {
            val forward = Intent(incoming)
                .setComponent(android.content.ComponentName(this, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            runCatching { startActivity(InternalEntry.stamp(forward)) }
        }
        finish()
    }
}
