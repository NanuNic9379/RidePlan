package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileTest {
    private val stops = listOf(
        Stop("Matera", LatLon(40.66665, 16.6043)),
        Stop("Grassano", LatLon(40.63, 16.28), Stop.Kind.PASS),
        Stop("Potenza", LatLon(40.64005, 15.80507)),
    )
    private val ride = Ride("Saturday ride", emptyList(), stops, Ride.Source.GOOGLE_LINK)
    private val gpx = Ride(null, listOf(LatLon(45.0, 9.0), LatLon(45.1, 9.1), LatLon(45.2, 9.0)), emptyList(), Ride.Source.GPX)

    private class Disk(var text: String? = null) { var backups = 0 }

    private fun store(disk: Disk, t: Long = 1000) =
        ProfileStore(read = { disk.text }, write = { disk.text = it }, backup = { disk.backups++ }, now = { t })

    @Test
    fun aFailedWriteIsRetriedByTheNextFlush() {
        val disk = Disk()
        var failures = 0
        val queue = ArrayDeque<() -> Unit>()
        val store = ProfileStore(
            read = { disk.text },
            write = { if (failures > 0) { failures--; error("disk full") } else disk.text = it },
            now = { 1000 },
            executor = { queue.add(it) },
        )
        failures = 1
        store.update { it.copy(bikes = it.bikes + Bike(id = "late", name = "late")) }
        queue.removeFirst()()
        assertTrue(store.writeFailed)
        assertTrue(disk.text?.contains("late") != true)
        store.flush()
        assertTrue(!store.writeFailed)
        assertTrue(disk.text!!.contains("late"))
    }

    @Test
    fun aFailedWriteDoesNotOverwriteANewerChange() {
        val disk = Disk()
        var failing = false
        lateinit var store: ProfileStore
        var ready = false
        store = ProfileStore(
            read = { disk.text },
            write = {
                if (ready && failing) {
                    failing = false
                    // A newer change arrives while this write is failing.
                    store.update { d -> d.copy(bikes = d.bikes + Bike(id = "newer", name = "newer")) }
                    error("disk full")
                } else disk.text = it
            },
            now = { 1000 },
            executor = { },
        )
        ready = true
        failing = true
        store.update { it.copy(bikes = it.bikes + Bike(id = "older", name = "older")) }
        store.flush()
        store.flush()
        val text = disk.text!!
        assertTrue(text.contains("newer") && text.contains("older"), text)
    }

    @Test
    fun aRoutedRideKeepsTheShapeOfItsRoad() {
        // The road bends between the stops: the saved ride draws it, not straight lines.
        val road = (0..400).map { i -> LatLon(40.66 + i * 0.0001, 16.6 - i * 0.002 + kotlin.math.sin(i / 10.0) * 0.003) }
        val routed = ride.copy(track = road, route = io.github.nanunic9379.rideplan.route.RouteInfo(70.0, 4000.0, "it", "2026-11-01", "test"))
        val (d, id) = ProfileData.fresh(1).save(routed, null, 1)
        val saved = d.rides.single { it.id == id }
        assertTrue(saved.track.isEmpty())
        assertTrue(saved.shape.size > ride.stops.size)
        assertEquals(road.first().lat, saved.shape.first().lat, 1e-5)
        assertEquals(road.last().lon, saved.shape.last().lon, 1e-5)
        // Reopened and not routed again yet: the shape stays.
        val (again, _) = d.save(ride, id, 2)
        assertEquals(saved.routeShape, again.rides.single { it.id == id }.routeShape)
        // Different stops: the old shape would be wrong, it goes.
        val (moved, _) = d.save(ride.copy(stops = ride.stops.dropLast(1)), id, 3)
        assertNull(moved.rides.single { it.id == id }.routeShape)
    }

    @Test
    fun latLonCodecRoundTrip() {
        val pts = listOf(LatLon(45.12345, 9.54321), LatLon(-33.9, 151.2), LatLon(0.0, -0.00001))
        val back = io.github.nanunic9379.rideplan.log.TrackCodec.decodeLatLon(io.github.nanunic9379.rideplan.log.TrackCodec.encodeLatLon(pts))
        assertEquals(pts, back)
    }

    @Test
    fun fieldsFromANewerVersionSurviveAnOlderOne() {
        // A newer build wrote a setting and a list this build does not know.
        val disk = Disk()
        store(disk).update { it.copy(settings = it.settings.copy(leanStats = true)) }
        disk.text = disk.text!!
            .replaceFirst("\"settings\":{", "\"settings\":{\"futureSetting\":true,")
            .replaceFirst("{", "{\"futureList\":[1,2],")
        val older = store(disk)
        // Opening it writes nothing back, and a change keeps what this build does not know.
        assertTrue("futureSetting" in disk.text!!)
        older.update { it.copy(settings = it.settings.copy(wifiOnly = false)) }
        assertTrue("\"futureSetting\":true" in disk.text!!)
        assertTrue("\"futureList\":[1,2]" in disk.text!!)
        val again = store(disk).data.settings
        assertEquals(true, again.leanStats)
        assertEquals(false, again.wifiOnly)
    }

    @Test
    fun wipeDropsUnknownFieldsToo() {
        val disk = Disk()
        store(disk)
        disk.text = disk.text!!.replaceFirst("{", "{\"futureList\":[1],")
        store(disk).wipe()
        assertTrue("futureList" !in disk.text!!)
    }

    @Test
    fun keepUnknownMergesObjectsOnly() {
        val json = kotlinx.serialization.json.Json
        val old = json.parseToJsonElement("""{"a":{"x":1,"y":2},"l":[1,2],"z":3}""").let { it as kotlinx.serialization.json.JsonObject }
        val known = json.parseToJsonElement("""{"a":{"x":5},"l":[9]}""").let { it as kotlinx.serialization.json.JsonObject }
        assertEquals(
            json.parseToJsonElement("""{"a":{"x":5,"y":2},"l":[9],"z":3}"""),
            ProfileStore.keepUnknown(old, known),
        )
    }

    @Test
    fun firstLaunch() {
        val disk = Disk()
        val a = store(disk)
        assertEquals(32, a.data.profile.id.length)
        assertEquals("", a.data.profile.name)
        // On the second launch it is the same person.
        assertEquals(a.data.profile.id, store(disk).data.profile.id)
        assertNotEquals(a.data.profile.id, store(Disk()).data.profile.id)
    }

    @Test
    fun saveAndReopen() {
        val disk = Disk()
        val s = store(disk)
        var id: String? = null
        s.update { d -> d.save(ride, null, 5).also { id = it.second }.first }
        s.update { it.copy(profile = it.profile.copy(name = "Nico", bike = "Tracer 9")) }
        val back = store(disk).data
        assertEquals("Nico", back.profile.name)
        assertEquals(1, back.rides.size)
        assertEquals(stops, back.rides[0].toRide().stops)
        assertEquals(Ride.Source.GOOGLE_LINK, back.rides[0].toRide().source)
        // Saving the same ride again updates it, it does not duplicate it.
        s.update { it.save(ride.copy(name = "New name"), id, 9).first }
        assertEquals(1, s.data.rides.size)
        assertEquals("New name", s.data.rides[0].name)
    }

    @Test
    fun gpxTrack() {
        val (d, id) = ProfileData.fresh(0).save(gpx, null, 1)
        val back = d.rides.first { it.id == id }.toRide()
        assertEquals(gpx.track, back.track)
        assertEquals(gpx.lengthKm, d.rides[0].km, 1e-9)
    }

    @Test
    fun statistics() {
        var d = ProfileData.fresh(0)
        val (d1, a) = d.save(ride, null, 1)
        val (d2, b) = d1.save(gpx, null, 2)
        d = d2.markRidden(a, 10).markRidden(a, 20).markRidden(b, 30)
        val s = d.stats
        assertEquals(2, s.saved)
        assertEquals(3, s.ridden)
        assertEquals(ride.lengthKm * 2 + gpx.lengthKm, s.kmRidden, 1e-9)
        assertEquals(maxOf(ride.lengthKm, gpx.lengthKm), s.longestKm!!, 1e-9)
        assertEquals(30L, s.lastRidden)
        assertEquals(1, d.undoRidden(a).rides.first { it.id == a }.ridden.size)
        assertEquals(1, d.delete(a).stats.saved)
        assertNull(ProfileData.fresh(0).stats.longestKm)
        // The last one saved is at the top.
        assertEquals(b, d.rides[0].id)
    }

    @Test
    fun corruptedFile() {
        val disk = Disk("{this is not json")
        val s = store(disk)
        assertEquals(1, disk.backups)
        assertTrue(s.data.rides.isEmpty())
        // Unknown fields (future versions) break nothing.
        val future = ProfileStore.encode(s.data).replaceFirst("{", """{"new":42,""")
        assertEquals(s.data, ProfileStore.decode(future))
    }


    @Test
    fun backupAndRestore() {
        // Old phone: a ride ridden twice, name and bike.
        val oldDisk = Disk()
        val old = store(oldDisk)
        var a = ""
        old.update { d -> d.save(ride, null, 5).also { a = it.second }.first.markRidden(a, 10).markRidden(a, 20) }
        old.update { it.copy(profile = it.profile.copy(name = "Nico", bike = "Tracer 9")) }
        val copy = old.backupText()

        // New phone: a ride of its own, then the restore, twice.
        val fresh = store(Disk())
        fresh.update { it.save(gpx, null, 7).first }
        assertEquals(1, fresh.restore(copy))
        assertEquals(0, fresh.restore(copy))
        assertEquals(2, fresh.data.rides.size)
        assertEquals(2, fresh.data.stats.ridden)
        assertEquals("Nico", fresh.data.profile.name)
        assertNotEquals(old.data.profile.id, fresh.data.profile.id)

        // Outings marked on both phones add up without duplicates.
        val newer = old.data.markRidden(a, 30)
        fresh.restore(ProfileStore.encode(newer))
        assertEquals(listOf(10L, 20L, 30L), fresh.data.rides.first { it.id == a }.ridden)

        // The picture and the colour come too, but nothing chosen here is replaced.
        fresh.restore(ProfileStore.encode(newer.copy(profile = newer.profile.copy(color = 3, picture = "a", showPicture = true))))
        assertEquals(3, fresh.data.profile.color)
        assertEquals("a", fresh.data.profile.picture)
        assertFalse(fresh.data.profile.showPicture)
        fresh.restore(ProfileStore.encode(newer.copy(profile = newer.profile.copy(color = 4, picture = "b"))))
        assertEquals(3, fresh.data.profile.color)
        assertEquals("a", fresh.data.profile.picture)

        // Any other file touches nothing.
        val before = fresh.data
        assertTrue(runCatching { fresh.restore("""{"hello":1}""") }.isFailure)
        assertEquals(before, fresh.data)
    }
    @Test
    fun theDayIsTheOneOfThePhone() {
        val hour = 3_600_000L
        val newYear = epochDay(2027, 1, 1) * 24 * hour
        val losAngeles = { _: Long -> -8 * 60 }
        val rome = { _: Long -> 60 }
        // Five in the afternoon of 31 December in Los Angeles is already 2027 in UTC.
        assertEquals(Triple(31, 12, 2026), localDate(newYear + hour, losAngeles))
        // Half past midnight of 1 January in Rome is still 2026 in UTC.
        assertEquals(Triple(1, 1, 2027), localDate(newYear - hour / 2, rome))
        // A day picked in the calendar is that day everywhere.
        assertEquals(Triple(1, 1, 2027), localDate(newYear, losAngeles))
        assertEquals(newYear, localDay(newYear, losAngeles))
        assertEquals(newYear, localDay(newYear - hour / 2, rome))
    }

    @Test
    fun date() {
        assertEquals(Triple(1, 1, 1970), civilDate(0))
        assertEquals(Triple(29, 2, 2024), civilDate(1_709_164_800_000))
        assertEquals(Triple(23, 11, 2026), civilDate(1_795_392_000_000))
        assertEquals(Triple(31, 12, 1969), civilDate(-1))
    }
}
