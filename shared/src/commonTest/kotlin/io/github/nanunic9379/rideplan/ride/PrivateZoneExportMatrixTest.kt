package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.live.FollowLink
import io.github.nanunic9379.rideplan.live.ShareSchedule
import io.github.nanunic9379.rideplan.log.OutingFacts
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.personal.ReportExtras
import io.github.nanunic9379.rideplan.route.ConditionCategory
import io.github.nanunic9379.rideplan.route.ConditionSeverity
import io.github.nanunic9379.rideplan.route.ExportOptions
import io.github.nanunic9379.rideplan.route.RoadCondition
import io.github.nanunic9379.rideplan.route.RoadConditionExchange
import io.github.nanunic9379.rideplan.route.RoadConditionStore
import io.github.nanunic9379.rideplan.social.RideEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * One matrix over every way a ride, a track or a report leaves the phone (#6): whatever the path,
 * no point inside a private zone and no name of a place inside one may come out. A new exporter
 * is added to [exporters]: if it forgets the zones, this test fails for it by name.
 */
class PrivateZoneExportMatrixTest {
    private val secretName = "Casa Rossi"
    private val secretStop = "Garage Segreto"

    // A line heading north, one point every ~111 m.
    private val line = (0..80).map { LatLon(45.0 + it * 0.001, 9.0) }
    private val homeZone = PrivateZone("h", "Home", line.first().lat, line.first().lon, 500)
    private val middleZone = PrivateZone("m", "Friend", line[40].lat, line[40].lon, 300)
    private val zones = listOf(homeZone, middleZone)

    private val ride = Ride(
        "Evening ride",
        line,
        listOf(
            Stop(secretName, line.first()),
            Stop("Bar Roma", line[60]),
            Stop(secretStop, line[40], Stop.Kind.STOP),
            Stop("Finish", line.last()),
        ),
        Ride.Source.GPX,
    )

    private class Out(val points: List<LatLon>, val text: String)

    private fun inZone(p: LatLon, z: List<PrivateZone>) = z.any { it.contains(p) }

    private fun gpxPoints(gpx: String): List<LatLon> =
        Regex("""lat="(-?[0-9.]+)"\s+lon="(-?[0-9.]+)"""").findAll(gpx)
            .map { LatLon(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }.toList()

    private fun rideOut(r: Ride) = Out(r.line + r.stops.map { it.point }, r.stops.mapNotNull { it.name }.joinToString("\n") + (r.name ?: ""))

    private fun preview(z: List<PrivateZone>) = SharePreview.of(ride, z, trimEnds = false)

    private fun trackPoints() = line.mapIndexed { i, p -> TrackPoint(p.lat, p.lon, t = i * 5) }

    private fun reports(): List<RoadCondition> = listOf(line.first(), line[20], line[40], line[60]).mapIndexed { i, p ->
        RoadCondition(
            "c$i", ConditionCategory.POTHOLE, ConditionSeverity.MEDIUM, p.lat, p.lon,
            createdAt = 1_000L + i, expiresAt = 10_000_000_000L,
        )
    }

    private val labels = RideSheet.Labels(
        title = { "" }, distance = { "${it.toInt()} km" }, duration = { "${(it / 60).toInt()} min" },
        totals = { r, t -> "$r $t" }, purpose = { it.code }, pause = { "$it min" }, stop = { "Stop $it" },
        privatePlace = "Private place", start = "Start", finish = "Finish", approx = "~", late = "late",
        updated = { it },
    )

    private val exporters: Map<String, (List<PrivateZone>) -> Out> = mapOf(
        "GPX file" to { z ->
            val gpx = GpxExport.write(preview(z).ride, "Evening ride")
            Out(gpxPoints(gpx), gpx)
        },
        "GPX of the days" to { z ->
            val days = Stages.split(ride.copy(dayCap = DayCap(DayCap.Unit.KM, 3.0)))
            val files = StageExport.files(ride, days, "Evening ride", z) { "Day $it" }
            val all = files.joinToString("\n") { it.second }
            Out(gpxPoints(all), all)
        },
        "ride link and QR" to { z ->
            rideOut(RideLink.decode(RideLink.encode(preview(z).ride)).ride)
        },
        "Nostr share payload" to { z ->
            val draft = RideEvent.draft(preview(z), "ride-1", null)
            rideOut(RideLink.decode(draft.content).ride).let { Out(it.points, it.text + draft.tags.flatten().joinToString("\n")) }
        },
        "follow link" to { z ->
            val group = RideGroup("s1", RideGroupKey.of(ByteArray(32) { it.toByte() }).code, "Anna")
            val link = FollowLink.build(group, listOf("wss://relay.damus.io"), "Ride", line, z)
            val f = link?.let(FollowLink::decode)
            Out(f?.route.orEmpty().flatten(), "")
        },
        "ride sheet text" to { z ->
            Out(emptyList(), RideSheet.text(ride, "Evening ride", labels, km = 9.0, seconds = 1800.0, zones = z))
        },
        "recorded outing GPX" to { z ->
            val r = OutingFacts.exportRide("Outing", trackPoints(), z)
            Out(r?.line.orEmpty(), r?.let { GpxExport.write(it, "Outing") }.orEmpty())
        },
        "ride report extras (GPX and ZIP)" to { z ->
            val extras = ReportExtras.build("report.pdf", "Outing", trackPoints(), z, gpx = true, zip = true)
            Out(gpxPoints(extras.gpx.orEmpty()), extras.gpx.orEmpty())
        },
        "road report export" to { z ->
            val file = RoadConditionExchange.export(reports(), ExportOptions(includeFinished = true), 2_000L, z)
            Out(RoadConditionStore.decode(file.text).conditions.map { LatLon(it.lat, it.lon) }, "")
        },
        "live position sharing" to { z ->
            val schedule = ShareSchedule()
            val sent = line.mapIndexedNotNull { i, p ->
                val now = i * 120_000L
                schedule.next(Fix(p, now, speedMps = 10.0), now, z, connected = true)
            }
            Out(sent.map { LatLon(it.lat, it.lon) }, "")
        },
    )

    @Test
    fun theMatrixIsNotVacuous() {
        // Without zones every exporter does send points of the places the zones will hide.
        for ((name, export) in exporters) {
            val out = export(emptyList())
            val leaking = out.points.count { inZone(it, zones) } + listOf(secretName, secretStop).count { it in out.text }
            if (name == "ride sheet text") assertTrue(secretName in out.text, name) else assertTrue(leaking > 0, "$name sends nothing from the zones even without them")
        }
    }

    @Test
    fun everyExporterDropsThePointsInsideAPrivateZone() {
        for ((name, export) in exporters) {
            val out = export(zones)
            val leaked = out.points.filter { inZone(it, zones) }
            assertEquals(emptyList(), leaked, "$name leaks points inside a private zone")
        }
    }

    @Test
    fun everyExporterDropsTheNamesOfPlacesInsideAPrivateZone() {
        for ((name, export) in exporters) {
            val text = export(zones).text
            assertTrue(secretName !in text, "$name leaks the name of the start inside a zone")
            assertTrue(secretStop !in text, "$name leaks the name of a stop inside a zone")
        }
    }

    @Test
    fun everyExporterStillSendsTheRestOfTheRide() {
        for ((name, export) in exporters) {
            val out = export(zones)
            if (name == "ride sheet text") assertTrue("Bar Roma" in out.text, name) else assertTrue(out.points.any { distanceKm(it, line[60]) < 0.2 }, "$name sends nothing of the ride outside the zones")
        }
    }
}
