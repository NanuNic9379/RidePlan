package io.github.nanunic9379.rideplan.personal

/**
 * The email draft of "Report a problem" (#308). It holds only the app version and the phone model:
 * no location, no routes, no logs.
 */
object ProblemReport {
    data class Device(val androidVersion: String, val model: String)

    fun subject(version: String): String = "RidePlan $version - problem report"

    fun body(version: String, device: Device?): String = buildString {
        appendLine("App version: $version")
        if (device != null) {
            appendLine("Android: ${device.androidVersion}")
            appendLine("Phone: ${device.model}")
        }
        appendLine()
        appendLine("What happened / Steps:")
        appendLine()
    }

    fun suggestionSubject(version: String): String = "RidePlan $version - feature suggestion"

    /** The email of "Suggest this feature" (#559): the words the rider searched for, nothing else. */
    fun suggestionBody(version: String, wanted: String): String = buildString {
        appendLine("App version: $version")
        appendLine()
        appendLine("I looked for this setting and did not find it:")
        appendLine(wanted)
        appendLine()
        appendLine("What would you like RidePlan to do?")
        appendLine()
    }

    /** "Google Pixel 8": the model, with the maker in front unless the model already starts with it. */
    fun model(manufacturer: String, model: String): String {
        val maker = manufacturer.trim()
        val name = model.trim()
        return when {
            maker.isEmpty() -> name
            name.startsWith(maker, ignoreCase = true) -> name
            else -> "${maker.replaceFirstChar { it.uppercase() }} $name"
        }
    }
}
