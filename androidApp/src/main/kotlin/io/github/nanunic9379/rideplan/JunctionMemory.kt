package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.AreaLeg
import io.github.nanunic9379.rideplan.ride.Stop
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Where a ride passed from one area of road data to the next, kept in [file] (#989): looking for a good place takes
 * seconds and the same ride is calculated many times. A place is known by the stops before and after it, the
 * preferences and the data on the phone, all in one hash. The places themselves are near the borders of the areas, up
 * to a few hundred km from any stop; "Delete all data" removes them ([clear]).
 */
internal class JunctionMemory(private val file: File) {
    private val known: LinkedHashMap<String, LatLon> by lazy {
        val all = LinkedHashMap<String, LatLon>()
        runCatching {
            val json = JSONObject(file.readText())
            for (key in json.keys()) json.getJSONArray(key).let { all[key] = LatLon(it.getDouble(0), it.getDouble(1)) }
        }
        all
    }

    /** For each change of area of [legs], by the position of the leg before it, the place found before. */
    @Synchronized
    fun settled(legs: List<AreaLeg>, stops: List<Stop>, data: List<String>, options: String): Map<Int, LatLon> =
        (0 until legs.lastIndex).mapNotNull { k -> known[key(legs, stops, data, options, k)]?.let { k to it } }.toMap()

    /** The search for [legs] ended with the places of [found]. */
    @Synchronized
    fun keep(legs: List<AreaLeg>, stops: List<Stop>, data: List<String>, options: String, found: List<AreaLeg>) {
        var changed = false
        for (k in 0 until legs.lastIndex) {
            val at = found[k].after ?: continue
            val key = key(legs, stops, data, options, k)
            if (known.remove(key) != at) changed = true
            known[key] = at
        }
        if (!changed) return
        while (known.size > MAX) known.remove(known.keys.first())
        runCatching {
            val part = File(file.path + ".part")
            part.writeText(JSONObject().apply { known.forEach { (key, at) -> put(key, JSONArray(listOf(at.lat, at.lon))) } }.toString())
            part.renameTo(file)
        }
    }

    /** Forgets everything, also what is only in memory. */
    @Synchronized
    fun clear() {
        known.clear()
        file.delete()
    }

    private fun key(legs: List<AreaLeg>, stops: List<Stop>, data: List<String>, options: String, k: Int): String {
        fun own(leg: AreaLeg) = leg.stops(stops).map { it.point }.filter { it != leg.before && it != leg.after }
        val before = (k downTo 0).firstNotNullOfOrNull { own(legs[it]).lastOrNull() }
        val after = (k + 1..legs.lastIndex).firstNotNullOfOrNull { own(legs[it]).firstOrNull() }
        val text = listOf(data[k], data[k + 1], options, before, after, legs[k].after).joinToString("|")
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX = 500
    }
}
