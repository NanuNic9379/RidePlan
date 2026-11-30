package io.github.nanunic9379.rideplan.profile

import kotlinx.serialization.Serializable

/** Someone to warn after a crash (#310): kept only in the profile on this phone and in its backup. */
@Serializable
data class EmergencyContact(val name: String, val phone: String)

/** What happens when a crash is detected (#310). */
@Serializable
enum class EmergencyMode { SMS_AND_CALL, SMS, CALL }

/**
 * Crash detection with emergency contacts (#229, #310): off until the rider turns it on. It runs
 * only while navigating; never shared, never sent anywhere but to the contacts after a crash.
 */
@Serializable
data class EmergencySettings(
    val enabled: Boolean = false,
    val contacts: List<EmergencyContact> = emptyList(),
    val mode: EmergencyMode = EmergencyMode.SMS_AND_CALL,
    /** Seconds to answer "I'm OK" before the contacts are warned. */
    val countdownS: Int = 60,
    /** Blood group, allergies: only in the message. */
    val medicalNote: String = "",
) {
    /** On and with someone to warn. */
    val active: Boolean get() = enabled && contacts.isNotEmpty()
    val sms: Boolean get() = mode != EmergencyMode.CALL
    val call: Boolean get() = mode != EmergencyMode.SMS

    companion object {
        const val MAX_CONTACTS = 3
        const val MAX_NOTE = 120
        val COUNTDOWNS = listOf(30, 60, 90)
    }
}

/**
 * A phone number as typed or read from the contacts: digits and a leading +, spaces, dots,
 * dashes and brackets dropped. Null when it cannot be a number to call.
 */
fun normalizePhone(text: String): String? {
    val t = text.trim()
    val plus = t.startsWith("+") || t.startsWith("00")
    val digits = t.filter { it.isDigit() }.let { if (t.startsWith("00")) it.drop(2) else it }
    if (t.any { !it.isDigit() && it !in "+ -.()/" }) return null
    if (digits.length !in 3..15) return null
    return if (plus) "+$digits" else digits
}

/** OpenStreetMap link and plain coordinates, for the message: no account, no tracking. */
fun emergencyPlace(lat: Double, lon: Double): String {
    fun f(x: Double): String {
        val scaled = kotlin.math.round(x * 100000).toLong()
        val sign = if (scaled < 0) "-" else ""
        val a = kotlin.math.abs(scaled)
        return "$sign${a / 100000}.${(a % 100000).toString().padStart(5, '0')}"
    }
    val la = f(lat)
    val lo = f(lon)
    return "https://www.openstreetmap.org/?mlat=$la&mlon=$lo#map=17/$la/$lo ($la, $lo)"
}
