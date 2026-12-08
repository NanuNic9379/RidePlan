package io.github.nanunic9379.rideplan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Brings the always-on ride and crash detection back after a reboot or an app update (#391), only
 * when the rider left one of them on. Android 14+ does not let a location foreground service start
 * from here without "Allow all the time": then a notification asks for one tap instead
 * ([AutomaticRideService.restoreAfterRestart]).
 */
class DetectionBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                runCatching { AutomaticRideService.restoreAfterRestart(context) }
        }
    }
}
