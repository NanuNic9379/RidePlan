package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.RideDate
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.ride.Stop
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The ride day goes to the engine as a departure time (#150). */
class RideDateRoutingTest {
    private val stops = listOf(Stop("A", LatLon(40.0, 16.0)), Stop("B", LatLon(40.5, 16.5)))

    // 2026-12-24 was a Thursday.
    private val day = RideDate.parse("2026-12-24")!!

    private fun request(options: RouteOptions = RouteOptions(), day: Int? = this.day) =
        Json.parseToJsonElement(ValhallaRoute.request(stops, options, day = day)).jsonObject

    @Test
    fun aRideWithADateDepartsThatDayInTheMorning() {
        val dateTime = assertNotNull(request()["date_time"]).jsonObject
        assertEquals(1, dateTime["type"]!!.jsonPrimitive.int)
        assertEquals("2026-12-24T09:00", dateTime["value"]!!.jsonPrimitive.content)
        assertEquals(4, RideDate.weekday(day))
    }

    @Test
    fun differentDaysGiveDifferentRequests() {
        val thursday = ValhallaRoute.request(stops, day = day)
        val sunday = ValhallaRoute.request(stops, day = day + 3)
        assertTrue("2026-12-27T09:00" in sunday)
        assertFalse(thursday == sunday)
    }

    @Test
    fun noDateOrTheSwitchOffSendsNoTime() {
        assertNull(request(day = null)["date_time"])
        assertNull(request(RouteOptions(byRideDate = false))["date_time"])
    }

    @Test
    fun theRestOfTheRequestIsUnchangedByTheDate() {
        val without: Map<String, Any?> = Json.parseToJsonElement(ValhallaRoute.request(stops)).jsonObject.toMap()
        val with: Map<String, Any?> = request().toMap() - "date_time"
        assertEquals(without, with)
    }

    @Test
    fun theSwitchSurvivesALink() {
        val off = RouteOptions(byRideDate = false)
        assertFalse(RideLink.parseOptions(RideLink.optionsCode(off))!!.byRideDate)
        assertTrue(RideLink.parseOptions(RideLink.optionsCode(RouteOptions()))!!.byRideDate)
    }

    @Test
    fun theSwitchDoesNotMakeAModeCustom() {
        val mode = RidingMode.DEFAULT
        assertFalse(mode.options.copy(byRideDate = false).custom)
    }
}
