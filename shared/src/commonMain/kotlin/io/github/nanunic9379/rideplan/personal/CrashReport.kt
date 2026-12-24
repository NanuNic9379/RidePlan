package io.github.nanunic9379.rideplan.personal

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The crash report kept on the phone after an uncaught exception (#388). It holds the stack
 * trace and the app, Android and phone model, nothing else. [clean] removes whatever a
 * message could carry from a ride: links, ride payloads, coordinates, long encoded blobs.
 */
object CrashReport {
    private const val MAX_LINE = 300
    private const val MAX_LINES = 120

    private val url = Regex("""[A-Za-z][A-Za-z0-9+.-]*://\S*""")
    private val payloadParam = Regex("""\b[dq]=\S*""")
    private val blob = Regex("""[A-Za-z0-9_+/=-]{40,}""")
    private val decimal = Regex("""-?\d+\.\d{4,}""")
    private val email = Regex("""[\w.+-]+@[\w-]+\.[\w.-]+""")

    /** One line of a stack trace or exception message, without links, payloads or coordinates. */
    fun cleanLine(line: String): String =
        line.replace(url, "<url>")
            .replace(payloadParam, "<param>")
            .replace(email, "<email>")
            .replace(decimal, "<num>")
            .replace(blob, "<data>")
            .take(MAX_LINE)

    /** The whole trace, line by line. */
    fun clean(trace: String): String =
        trace.lineSequence().take(MAX_LINES).joinToString("\n") { cleanLine(it) }

    fun format(version: String, android: String, phone: String, trace: String): String = buildString {
        appendLine("RidePlan crash report")
        appendLine("App version: $version")
        appendLine("Android: $android")
        appendLine("Phone: $phone")
        appendLine()
        append(clean(trace))
    }
}

/** Android's side of the crash report: the saved file and the switch; nothing is sent by itself. */
@Stable
class CrashReportActions(
    pending: Boolean,
    enabled: Boolean,
    private val shareAction: () -> Unit,
    private val dismissAction: () -> Unit,
    private val enabledAction: (Boolean) -> Unit,
) {
    /** A report from the last crash is waiting. */
    var pending by mutableStateOf(pending)
        private set
    var enabled by mutableStateOf(enabled)
        private set

    /** Hands the text to the share sheet; the rider picks where it goes. */
    fun share() = shareAction()

    /** Deletes the report. */
    fun dismiss() {
        dismissAction()
        pending = false
    }

    /** The report file was removed behind this object ("Delete all data"): no entry stays. */
    fun forget() {
        pending = false
    }

    fun switchTo(value: Boolean) {
        enabled = value
        enabledAction(value)
        if (!value) pending = false
    }
}
