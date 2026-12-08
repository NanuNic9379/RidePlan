package io.github.nanunic9379.rideplan

import android.app.Application

class RidePlanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashCapture.install(this)
    }
}
