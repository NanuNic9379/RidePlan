package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RideBundleTest {
    private val empty = ProfileData(profile = Profile(id = "me", createdAt = 0L))

    private fun ride(name: String, lat: Double, id: String? = null, extraStops: Int = 0, number: Int = 1): Ride {
        val stops = (0 until 2 + extraStops).map { Stop("S$it", LatLon(lat + it * 0.0137, 16.0 + it * 0.0291)) }
        return Ride(name, emptyList(), stops, Ride.Source.RIDEPLAN_LINK, version = id?.let { RideVersion(it, number, "", 1000) })
    }

    private fun entries(vararg rides: Ride) = rides.map { RideBundle.Entry(it) }

    @Test
    fun smallBundleIsALinkThatRoundTrips() {
        val a = ride("Gargano loop", 41.0, "id-a")
        val b = ride("Sila", 39.0, "id-b")
        val plan = assertNotNull(RideBundle.plan(entries(a, b)))
        assertEquals(RideBundle.Method.LINK, plan.method)
        val link = assertNotNull(plan.link)
        assertTrue(link.length <= RideBundle.MAX_LINK_CHARS)
        val back = assertNotNull(RideBundle.decodeLink("Look: $link thanks."))
        assertEquals(listOf("Gargano loop", "Sila"), back.rides.map { it.name })
        assertEquals(a.stops, back.rides[0].stops)
        assertEquals("id-b", back.rides[1].version?.rideId)
        assertEquals(0, back.leftOut)
    }

    @Test
    fun bigBundleBecomesAFileAtTheThreshold() {
        val rides = (1..40).map { ride("Ride $it", 40.0 + it * 0.1, "id$it", extraStops = 6) }
        val all = entries(*rides.toTypedArray())
        val plan = assertNotNull(RideBundle.plan(all))
        assertEquals(RideBundle.Method.FILE, plan.method)
        assertNull(plan.link)
        val exact = RideBundle.encodeLink(all).length
        assertEquals(RideBundle.Method.LINK, RideBundle.plan(all, exact)?.method)
        assertEquals(RideBundle.Method.FILE, RideBundle.plan(all, exact - 1)?.method)
    }

    @Test
    fun fileRoundTripsAndHidesTheGpxFromOlderApps() {
        val rides = listOf(ride("One", 41.0, "id-1", 2), ride("Two", 39.0, "id-2"))
        val text = RideBundle.encodeFile(rides)
        assertTrue(RideBundle.isFile(text))
        // An older app searches for "<gpx" to import a file: it must find none.
        assertFalse(text.contains("<gpx", ignoreCase = true))
        assertFalse(text.contains("<kml", ignoreCase = true))
        assertFailsWith<ImportException> { RideImportCompat.parseWithoutBundles(text) }
        val back = RideBundle.decodeFile(text)
        assertEquals(listOf("One", "Two"), back.rides.map { it.name })
        assertEquals(4, back.rides[0].stops.size)
        assertEquals("id-1", back.rides[0].version?.rideId)
    }

    @Test
    fun noNameOfTheSenderTravels() {
        val link = assertNotNull(RideBundle.plan(entries(ride("A", 41.0), ride("B", 40.0)))?.link)
        val data = link.substringAfter('#')
        assertTrue(data.startsWith("B."))
        assertEquals(3, data.split('.').size)
    }

    @Test
    fun oneRideStaysAPlainLinkOlderAppsRead() {
        val link = assertNotNull(RideBundle.plan(entries(ride("Solo", 41.0)))?.link)
        assertFalse(RideBundle.isLink(link))
        assertNull(RideBundle.decodeLink(link))
        assertEquals("Solo", RideLink.decode(link).ride.name)
    }

    @Test
    fun aBundleLinkIsBrokenForTheSingleRideReader() {
        val link = assertNotNull(RideBundle.plan(entries(ride("A", 41.0), ride("B", 40.0)))?.link)
        assertEquals(ImportError.LINK_BROKEN, assertFailsWith<ImportException> { RideLink.decode(link) }.error)
    }

    @Test
    fun everyWayInReachesTheBundle() {
        val link = assertNotNull(RideBundle.plan(entries(ride("A", 41.0), ride("B", 40.0)))?.link)
        // A link pasted in Import > Link, with the text around it, and a file opened from the picker.
        val fromLink = assertFailsWith<BundleInput> { RideImport.parse("see $link please") }
        assertEquals(2, fromLink.received.rides.size)
        val fromFile = assertFailsWith<BundleInput> { RideImport.parse("\uFEFF" + RideBundle.encodeFile(listOf(ride("A", 41.0), ride("B", 40.0)))) }
        assertEquals(listOf("A", "B"), fromFile.received.rides.map { it.name })
        // A GPX that merely mentions a bundle link stays a GPX.
        val gpx = GpxExport.write(ride("Mention", 41.0), "x").replace("</metadata>", "<desc>$link</desc></metadata>")
        assertEquals("Mention", RideImport.parse(gpx).name)
    }

    @Test
    fun brokenInputIsRefused() {
        assertEquals(ImportError.LINK_BROKEN, assertFailsWith<ImportException> { RideBundle.decodeLink(RideLink.PREFIX + "B.AAAA") }.error)
        assertEquals(ImportError.LINK_BROKEN, assertFailsWith<ImportException> { RideBundle.decodeLink(RideLink.PREFIX + "B.") }.error)
        assertEquals(ImportError.LINK_BROKEN, assertFailsWith<ImportException> { RideBundle.decodeLink(RideLink.PREFIX + "B." + "A".repeat(RideBundle.MAX_LINK_INPUT + 1)) }.error)
        assertFailsWith<ImportException> { RideBundle.decodeFile("not a bundle") }
        assertFailsWith<ImportException> { RideBundle.decodeFile("RIDEPLAN-BUNDLE/1\n\u001e!!!not base64") }
        val ok = RideBundle.decodeFile(RideBundle.encodeFile(listOf(ride("Ok", 41.0))) + "\u001egarbage")
        assertEquals(1, ok.rides.size)
        assertEquals(1, ok.leftOut)
    }

    @Test
    fun tooManyRidesAreCappedOnBothSides() {
        val many = (1..RideBundle.MAX_RIDES + 5).map { ride("R$it", 40.0 + it * 0.001, "id$it") }
        assertEquals(RideBundle.MAX_RIDES, RideBundle.capped(many).size)
        assertEquals(RideBundle.MAX_RIDES, RideBundle.plan(entries(*many.toTypedArray()))?.count)
        // A crafted file or link with more than the cap: the first ones are read, the rest counted.
        val file = "RIDEPLAN-BUNDLE/1\n" + many.joinToString("") { "\u001e" + kotlin.io.encoding.Base64.encode(GpxExport.write(it, "x").encodeToByteArray()) }
        val back = RideBundle.decodeFile(file)
        assertEquals(RideBundle.MAX_RIDES, back.rides.size)
        assertEquals(5, back.leftOut)
        val link = RideLink.PREFIX + "B." + many.joinToString(".") { RideLink.encode(it).removePrefix(RideLink.PREFIX) }
        val fromLink = assertNotNull(RideBundle.decodeLink(link))
        assertEquals(RideBundle.MAX_RIDES, fromLink.rides.size)
        assertEquals(5, fromLink.leftOut)
    }

    @Test
    fun partialImportKeepsSavedOnesUnticked() {
        val saved = SavedRide.from(ride("Gargano loop", 41.0, "id-a"), "x1", 5)
        val sameContentOtherId = SavedRide.from(ride("Sila", 39.0), "x2", 5)
        val received = RideBundle.Received(
            listOf(ride("Gargano loop", 41.0, "id-a"), ride("Sila", 39.0, "other"), ride("New one", 38.0, "id-n"), ride("Gargano loop", 30.0, "id-z")),
        )
        val ticks = RideBundle.defaultTicks(received, listOf(saved, sameContentOtherId))
        // Same id; same name and stops; new; same name but another road.
        assertEquals(listOf(false, false, true, true), ticks)
    }

    @Test
    fun aNewerVersionIsAnUpdateNotAlreadySaved() {
        val saved = SavedRide.from(ride("Loop", 41.0, "id-a", number = 2), "x1", 5)
        assertEquals(RideBundle.Status.UPDATE, RideBundle.status(ride("Loop", 41.0, "id-a", number = 3), listOf(saved)))
        assertEquals(RideBundle.Status.SAVED, RideBundle.status(ride("Loop", 41.0, "id-a", number = 2), listOf(saved)))
        assertEquals(RideBundle.Status.SAVED, RideBundle.status(ride("Loop", 41.0, "id-a", number = 1), listOf(saved)))
        val received = RideBundle.Received(listOf(ride("Loop edited", 41.0, "id-a", number = 3)))
        assertEquals(listOf(true), RideBundle.defaultTicks(received, listOf(saved)))
        // Importing it adopts the new version, like the single link does (#11).
        val data = empty.copy(rides = listOf(saved))
        val (after, id) = data.receive(received.rides[0], 10)
        assertEquals("x1", id)
        assertEquals(1, after.rides.size)
        assertEquals(3, after.rides[0].version?.number)
    }

    @Test
    fun aReceivedRideWithoutRoadKeepsTheSendersKmAndCheck() {
        val sent = RideLink.SenderRoute(212.4, "it-sud", noMotorways = true)
        val r = ride("Far", 41.0, "id-f", extraStops = 1)
        val link = RideLink.encode(r, null, null, sent)
        val decoded = RideLink.decode(link).ride
        assertNotNull(decoded.sent)
        val (data, id) = empty.receive(decoded, 10)
        val savedRide = data.rides.first { it.id == id }
        assertEquals(212.4, savedRide.km)
        val back = savedRide.toRide().sent
        assertEquals(212.4, back?.route?.km)
        assertEquals("it-sud", back?.route?.dataId)
        assertTrue(back?.route?.noMotorways == true)
        assertEquals(decoded.stops.map { it.point to it.kind }, back?.stops)
    }
}

/** What an app without bundles does with a file: it has no bundle branch. */
private object RideImportCompat {
    fun parseWithoutBundles(text: String): Ride {
        val t = text.trim()
        if (t.contains("<gpx", true) || t.contains("<kml", true) || RideLink.isLink(t)) return Ride(null, emptyList(), emptyList(), Ride.Source.GPX)
        throw ImportException(ImportError.UNKNOWN_FORMAT)
    }
}
