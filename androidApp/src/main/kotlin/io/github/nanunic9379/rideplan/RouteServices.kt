package io.github.nanunic9379.rideplan

import android.content.Context

/** One [RouteService] per process: the screen and the background download share its locks and its ledger. */
object RouteServices {
    @Volatile private var instance: RouteService? = null

    fun shared(context: Context): RouteService = instance ?: synchronized(this) {
        instance ?: RouteService(context.applicationContext).also { instance = it }
    }
}
