package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.Polyline
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Ride as GPX 1.1, to send to Garmin, TomTom, Calimoto, Kurviger or a friend (#5).
 *
 * - `wpt`: the stops, with their names (only when there is also a track).
 * - `rte`: the same stops in order. Motorcycle navigators (Garmin Zūmo, TomTom Rider) recalculate
 *   the road through them, so the route also gets shaping points along the road (#93): marked
 *   with the Garmin TripExtensions (`trp:ViaPoint`, `trp:ShapingPoint`) and carrying the road in
 *   `gpxx:rpt`. Apps that skip extensions see a plain GPX 1.1 route.
 * - `trk`: the actual road, when there is one (imported GPX/KML or route calculated on the phone).
 *   For those who want to follow exactly that road.
 * - [GpxMode] picks route, track or both.
 * - Stop plans (#10) and overnights (#12) on `wpt` and `rtept`, the ride version (#11), the
 *   daily cap (#12), the ride day and the roads to avoid (#79) in the metadata: see [planTags].
 */
object GpxExport {
    fun write(ride: Ride, fallbackName: String, mode: GpxMode = GpxMode.BOTH): String {
        val name = ride.name ?: fallbackName
        // Without a road there is no track to write: the stops go in the route, as always.
        val withTrack = !ride.straightLines && mode != GpxMode.ROUTE
        val withRoute = ride.stops.size >= 2 && (ride.straightLines || mode != GpxMode.TRACK)
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<gpx version="1.1" creator="RidePlan" xmlns="http://www.topografix.com/GPX/1/1" xmlns:rideplan="$NAMESPACE"""")
            .append(""" xmlns:gpxx="$GPXX" xmlns:trp="$TRP" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"""")
            .append(""" xsi:schemaLocation="$SCHEMAS">""").append('\n')
        sb.append("  <metadata><name>").append(escape(name)).append("</name>")
        ride.version?.let { v ->
            if (v.note.isNotBlank()) sb.append("<desc>").append(escape("v${v.number}: ${v.note}")).append("</desc>")
        }
        // A road computed on the phone comes from OpenStreetMap data (ODbL, #130).
        if (OsmCredit.applies(ride)) {
            sb.append("<copyright author=\"").append(OsmCredit.AUTHOR).append("\"><license>")
                .append(OsmCredit.LICENSE_URL).append("</license></copyright>")
        }
        val cap = ride.dayCap?.takeIf { it.valid }
        val avoid = RideLink.avoidCode(ride.avoid)
        val creator = RiderRef.of(ride.creator?.nickname, ride.creator?.key)
        val sender = RiderRef.of(ride.receivedFrom?.nickname, ride.receivedFrom?.key)
        if (ride.version != null || cap != null || ride.date != null || avoid.isNotEmpty() || creator != null || sender != null) {
            sb.append("<extensions>")
            ride.version?.let { v ->
                sb.append("<rideplan:version id=\"").append(escape(v.rideId)).append("\" number=\"").append(v.number)
                    .append("\" updated=\"").append(v.updatedAt).append("\"/>")
            }
            // Daily cap of a multi-day trip (#12), in the same form as the ride link.
            cap?.let { sb.append("<rideplan:days cap=\"").append(RideLink.dayCapCode(it)).append("\"/>") }
            // The ride day and the roads to avoid (#79), as in the ride link.
            ride.date?.let { sb.append("<rideplan:ride date=\"").append(RideDate.iso(it)).append("\"/>") }
            // Who made the ride and who sends it (#847): the nickname and the public key, nothing else.
            if (creator != null || sender != null) {
                sb.append("<rideplan:origin")
                creator?.let { c ->
                    if (c.nickname.isNotEmpty()) sb.append(" creator=\"").append(escape(c.nickname)).append('"')
                    c.key?.let { sb.append(" creatorKey=\"").append(it).append('"') }
                }
                sender?.let { s ->
                    if (s.nickname.isNotEmpty()) sb.append(" sender=\"").append(escape(s.nickname)).append('"')
                    s.key?.let { sb.append(" senderKey=\"").append(it).append('"') }
                }
                sb.append("/>")
            }
            RideLink.parseAvoid(avoid).forEach { a ->
                sb.append("<rideplan:avoid id=\"").append(escape(a.id)).append('"')
                a.name?.let { sb.append(" name=\"").append(escape(it)).append('"') }
                sb.append(" area=\"").append(escape(Polyline.encode(a.area, 5))).append("\"/>")
            }
            sb.append("</extensions>")
        }
        sb.append("</metadata>\n")
        // Stops as wpt only next to a track: without a track the route points are enough
        // (and whoever reads the file back does not mistake the route for the road).
        if (withTrack) ride.stops.forEachIndexed { i, stop ->
            val tags = planTags(stop, overnight(ride, i), i == 0 || i == ride.stops.lastIndex)
            sb.append("  <wpt ").append(attrs(stop.point)).append("><name>")
                .append(escape(stopName(ride, i))).append("</name>").append(tags.elements)
            tags.extension?.let { sb.append("<extensions>").append(it).append("</extensions>") }
            sb.append("</wpt>\n")
        }
        if (withRoute) {
            writeRoute(sb, ride, name)
            Variant.sanitize(ride.variants, ride.stops.size).forEach { writeVariant(sb, it, name) }
        }
        if (withTrack) {
            sb.append("  <trk>\n    <name>").append(escape(name)).append("</name>\n    <trkseg>\n")
            ride.track.forEach { p -> sb.append("      <trkpt ").append(attrs(p)).append("/>\n") }
            sb.append("    </trkseg>\n  </trk>\n")
        }
        sb.append("</gpx>\n")
        return sb.toString()
    }

    /** File name: no characters that file systems or chat apps reject. */
    fun fileName(ride: Ride, fallbackName: String): String {
        val base = (ride.name ?: fallbackName)
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ")
            .replace("→", "-")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(60)
            .trimEnd('.', ' ')
        return (base.ifEmpty { "RidePlan" }) + ".gpx"
    }

    /** The name of stop [i], or the sign it has on the map. */
    private fun stopName(ride: Ride, i: Int) = ride.stops[i].name ?: stopTags(ride.stops)[i].text

    /** The rider sleeps at stop [i] (#12): only intermediate stops count. */
    private fun overnight(ride: Ride, i: Int) = i != 0 && i != ride.stops.lastIndex && ride.stops[i].overnight

    /** Namespace of the RidePlan extensions (#10, #11): other apps skip them. */
    const val NAMESPACE = "https://nanunic9379.github.io/RidePlan/gpx/1"

    /**
     * The route for satnavs (#93): stops and shaping points in road order. Start, finish and real
     * stops are Garmin via points (the satnav announces them); pass-by stops and the points along
     * the road are shaping points. Each point carries the road up to the next one in `gpxx:rpt`.
     */
    private fun writeRoute(sb: StringBuilder, ride: Ride, name: String) {
        sb.append("  <rte>\n    <name>").append(escape(name)).append("</name>\n")
        sb.append("    <extensions><gpxx:RouteExtension><gpxx:IsAutoNamed>false</gpxx:IsAutoNamed>")
            .append("<gpxx:DisplayColor>Magenta</gpxx:DisplayColor></gpxx:RouteExtension>")
            .append("<trp:Trip><trp:TransportationMode>Motorcycling</trp:TransportationMode></trp:Trip></extensions>\n")
        for (p in routePoints(ride)) {
            val index = p.stop
            val stop = index?.let { ride.stops[it] }
            sb.append("    <rtept ").append(attrs(p.point)).append("><name>")
            val tags = if (stop != null && index != null) {
                sb.append(escape(stopName(ride, index)))
                planTags(stop, overnight(ride, index), index == 0 || index == ride.stops.lastIndex)
            } else {
                // A shaping point: its place along the ride, readable in every language.
                sb.append("km ").append(p.km.roundToLong())
                PlanTags("", null)
            }
            sb.append("</name>").append(tags.elements).append("<extensions>")
            if (p.via) {
                sb.append("<trp:ViaPoint>")
                stop?.plan?.normalized()?.pauseMinutes?.takeIf { it > 0 }?.let {
                    sb.append("<trp:StopDuration>PT").append(it).append("M</trp:StopDuration>")
                }
                sb.append("<trp:CalculationMode>FasterTime</trp:CalculationMode><trp:ElevationMode>Standard</trp:ElevationMode></trp:ViaPoint>")
            } else {
                sb.append("<trp:ShapingPoint/>")
            }
            if (p.road.isNotEmpty()) {
                sb.append("<gpxx:RoutePointExtension><gpxx:Subclass>").append(SUBCLASS).append("</gpxx:Subclass>")
                p.road.forEach { r -> sb.append("<gpxx:rpt ").append(attrs(r)).append("/>") }
                sb.append("</gpxx:RoutePointExtension>")
            }
            tags.extension?.let { sb.append(it) }
            sb.append("</extensions></rtept>\n")
        }
        sb.append("  </rte>\n")
    }

    /**
     * A variant (#88) as a second route, "Ride name - Short": other apps show it as one, and the
     * `rideplan:variant` extension, before the points, lets RidePlan put it back as a variant.
     */
    private fun writeVariant(sb: StringBuilder, v: Variant, rideName: String) {
        sb.append("  <rte>\n    <name>").append(escape("$rideName - ${v.label.ifBlank { v.id }}")).append("</name>\n")
        sb.append("    <extensions><rideplan:variant id=\"").append(escape(v.id)).append("\" from=\"").append(v.fromStop)
            .append("\" to=\"").append(v.toStop).append("\" label=\"").append(escape(v.label)).append("\"/></extensions>\n")
        v.stops.forEach { s ->
            sb.append("    <rtept ").append(attrs(s.point)).append('>')
            s.name?.let { sb.append("<name>").append(escape(it)).append("</name>") }
            sb.append("</rtept>\n")
        }
        sb.append("  </rte>\n")
    }

    /** A point of the satnav route: a stop ([stop] is its index) or a shaping point on the road. */
    internal class RoutePoint(val point: LatLon, val km: Double, val stop: Int?, val via: Boolean, val road: List<LatLon>)

    /** Stops and shaping points in road order, each with the stretch of road up to the next one. */
    internal fun routePoints(ride: Ride): List<RoutePoint> {
        val stops = ride.stops
        // The satnav needs a via point at both ends; pass-by stops (#29) only shape the road.
        fun via(i: Int) = i == 0 || i == stops.lastIndex || stops[i].kind == Stop.Kind.STOP
        if (ride.straightLines) return stops.mapIndexed { i, s -> RoutePoint(s.point, 0.0, i, via(i), emptyList()) }
        val track = ride.track
        val cum = GpxShaping.cumulativeKm(track)
        val stopKm = Stages.stopPositions(ride)
        val shaping = GpxShaping.indices(track, stopKm, ride.maneuvers)
        class Item(val km: Double, val stop: Int?, val index: Int?)
        // Road order; a stop goes before a shaping point at the same place.
        val items = (stops.indices.map { Item(stopKm[it], it, null) } + shaping.map { Item(cum[it], null, it) })
            .sortedWith(compareBy<Item> { it.km }.thenBy { if (it.stop != null) 0 else 1 })
        // Where the road of each point starts: together the stretches are the whole track.
        val starts = IntArray(items.size)
        items.forEachIndexed { k, item ->
            starts[k] = if (k == 0) 0 else maxOf(starts[k - 1], item.index ?: GpxShaping.indexAt(cum, item.km))
        }
        return items.mapIndexed { k, item ->
            val end = if (k == items.lastIndex) track.size else starts[k + 1]
            RoutePoint(
                point = item.stop?.let { stops[it].point } ?: track[item.index ?: 0],
                km = item.km,
                stop = item.stop,
                via = item.stop?.let { via(it) } ?: false,
                road = track.subList(starts[k], end),
            )
        }
    }

    /** GPX elements of a stop after its name, and its RidePlan extension (without the wrapper). */
    private class PlanTags(val elements: String, val extension: String?)

    /**
     * The plan of a stop (#10), in GPX order after the name: the note in `cmt`, a readable
     * line in `desc` for other apps, the purpose in `type`, time and pause in an extension.
     * A pass-by stop (#93) says so in the extension, unless it is the start or the finish ([ends]).
     */
    private fun planTags(stop: Stop, overnight: Boolean, ends: Boolean): PlanTags {
        val p = stop.plan?.normalized()
        val kind = when (stop.kind) {
            Stop.Kind.VIA -> "via"
            Stop.Kind.PASS -> "pass"
            Stop.Kind.STOP -> null
        }?.takeIf { !ends }
        val sb = StringBuilder()
        if (p != null) {
            if (p.note.isNotBlank()) sb.append("<cmt>").append(escape(p.note)).append("</cmt>")
            val desc = listOfNotNull(
                p.time?.let(StopPlan::timeText),
                p.pauseMinutes.takeIf { it > 0 }?.let { "$it min" },
                p.note.ifBlank { null },
            ).joinToString(" · ")
            if (desc.isNotEmpty()) sb.append("<desc>").append(escape(desc)).append("</desc>")
            p.purpose?.let { sb.append("<type>").append(it.code).append("</type>") }
        }
        val time = p?.time
        val pause = p?.pauseMinutes ?: 0
        val ext = if (time != null || pause > 0 || overnight || kind != null) buildString {
            append("<rideplan:stop")
            time?.let { append(" time=\"").append(StopPlan.timeText(it)).append('"') }
            if (pause > 0) append(" pause=\"").append(pause).append('"')
            if (overnight) append(" overnight=\"1\"")
            kind?.let { append(" kind=\"").append(it).append('"') }
            append("/>")
        } else null
        return PlanTags(sb.toString(), ext)
    }

    /** Garmin GPX extensions v3: route color and the road between route points. */
    const val GPXX = "http://www.garmin.com/xmlschemas/GpxExtensions/v3"

    /** Garmin TripExtensions v1: via and shaping points, transport mode. */
    const val TRP = "http://www.garmin.com/xmlschemas/TripExtensions/v1"

    private const val SCHEMAS = "http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd " +
        "$GPXX http://www8.garmin.com/xmlschemas/GpxExtensionsv3.xsd " +
        "$TRP http://www8.garmin.com/xmlschemas/TripExtensionsv1.xsd"

    /** Route point subclass for a road not matched to a Garmin map: the device computes its own road. */
    private const val SUBCLASS = "000000000000FFFFFFFFFFFFFFFFFFFFFFFF"

    private fun attrs(p: LatLon) = """lat="${coord(p.lat)}" lon="${coord(p.lon)}""""

    /** 7 decimals (about 1 cm), no exponential notation and independent of the locale. */
    internal fun coord(d: Double): String {
        val n = (d * 10_000_000).roundToLong()
        val sign = if (n < 0) "-" else ""
        val a = abs(n)
        val frac = (a % 10_000_000).toString().padStart(7, '0').trimEnd('0')
        return sign + (a / 10_000_000) + if (frac.isEmpty()) "" else ".$frac"
    }

    private fun escape(s: String) = buildString {
        for (c in s) when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> if (c.code < 0x20 && c != '\t' && c != '\n') append(' ') else append(c)
        }
    }
}
