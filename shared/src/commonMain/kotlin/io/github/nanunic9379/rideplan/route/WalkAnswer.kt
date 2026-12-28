package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * One `trace_attributes` answer, read once for all who look for something in it (#989): limits, surfaces, tolls and
 * bans each took it apart again, and on a long ride that is most of the time of the walk.
 */
internal class WalkAnswer(json: String) {
    private val root = Json.parseToJsonElement(json).jsonObject

    /** The roads walked, in order; none when the engine matched nothing. */
    val edges: List<JsonObject> = (root["edges"] as? JsonArray).orEmpty().map { it.jsonObject }

    /** For each point of the matched shape, to which the edges refer, how many metres into the piece it is. */
    val along: DoubleArray = Polyline.decode(root.getValue("shape").jsonPrimitive.content, 6).let { shape ->
        DoubleArray(shape.size).also { a -> for (i in 1 until shape.size) a[i] = a[i - 1] + distanceKm(shape[i - 1], shape[i]) * 1000 }
    }
}
