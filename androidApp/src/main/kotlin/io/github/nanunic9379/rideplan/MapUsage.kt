package io.github.nanunic9379.rideplan

import android.content.Context

/**
 * When each piece of downloaded map data was last used (#266), for the automatic cleanup. The
 * key is a ride map's key or a road data item's id. Kept in its own small file, never in the
 * backup; losing it only makes the data look as old as its download, which is the safe side
 * for nothing but the cleanup of data that can be downloaded again.
 */
class MapUsage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun lastUsed(key: String): Long? = prefs.getLong(key, 0L).takeIf { it > 0 }

    /** Records a use now; at most once an hour per key, so routing does not rewrite the file. */
    fun touch(key: String, now: Long = System.currentTimeMillis()) {
        val last = prefs.getLong(key, 0L)
        if (now - last < HOUR_MS) return
        prefs.edit().putLong(key, now).apply()
    }

    fun forget(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val FILE = "map_usage"
        private const val HOUR_MS = 60L * 60 * 1000
    }
}
