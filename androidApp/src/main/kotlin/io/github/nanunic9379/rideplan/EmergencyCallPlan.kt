package io.github.nanunic9379.rideplan

/** Which contacts the crash alert may call in turn (#907). */
object EmergencyCallPlan {
    /**
     * Moving on to the next contact needs to know when a call ends. Without that ([canWatch] false) a call that
     * may be answered would be cut off after a few seconds, so only the first contact is called.
     */
    fun numbers(all: List<String>, canWatch: Boolean): List<String> = if (canWatch) all else all.take(1)
}
