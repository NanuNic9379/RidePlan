package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.forBike
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Motorways banned only where a crossed country forbids the bike (#148). */
class MotorwayByCountryTest {
    private val small = Bike("s", "SH 125", engine = Engine.UP_TO_150)
    private val big = Bike("b", "Tracer", engine = Engine.OVER_150)

    private val milan = LatLon(45.4642, 9.1900)
    private val rome = LatLon(41.9028, 12.4964)
    private val munich = LatLon(48.1351, 11.5820)
    private val berlin = LatLon(52.5200, 13.4050)
    private val vienna = LatLon(48.2082, 16.3738)
    private val salzburg = LatLon(47.8095, 13.0550)
    private val zurich = LatLon(47.3769, 8.5417)
    private val bern = LatLon(46.9480, 7.4474)
    private val paris = LatLon(48.8566, 2.3522)
    private val lyon = LatLon(45.7640, 4.8357)

    private fun banned(a: LatLon, b: LatLon, bike: Bike = small, options: RouteOptions = RouteOptions()): Boolean =
        options.forBike(bike, MotorwayCountries.of(listOf(a, b))).noMotorways

    @Test
    fun italyForbidsTheSmallBike() {
        assertTrue(banned(milan, rome))
    }

    @Test
    fun speedRuleCountriesLetA125In() {
        // DE and AT only close motorways to vehicles under 60 km/h, CH under 80 (see docs/ROUTING.md).
        assertFalse(banned(munich, berlin), "DE")
        assertFalse(banned(vienna, salzburg), "AT")
        assertFalse(banned(zurich, bern), "CH")
        assertEquals("DE", MotorwayCountries.of(listOf(munich, berlin))?.first())
    }

    @Test
    fun franceHasNoRuleForA125() {
        assertFalse(banned(paris, lyon))
    }

    @Test
    fun a125FromItalyIntoGermanyAvoidsMotorways() {
        assertEquals(listOf("IT", "DE"), MotorwayCountries.of(listOf(milan, munich))?.take(2))
        val options = RouteOptions().forBike(small, MotorwayCountries.of(listOf(milan, munich)))
        assertTrue(options.noMotorways)
        assertTrue(options.avoidHighways)
        val request = ValhallaRoute.request(listOf(Stop("Milan", milan), Stop("Munich", munich)), options)
        assertTrue(request.contains("\"use_highways\":0.0"), request)
        assertTrue(request.contains("\"exclude_highways\":true"), request)
        // A ride in Germany alone goes back to the normal motorway preference.
        val germany = RouteOptions().forBike(small, MotorwayCountries.of(listOf(munich, berlin)))
        assertFalse(ValhallaRoute.request(listOf(Stop("A", munich), Stop("B", berlin)), germany).contains("exclude_highways"))
    }

    @Test
    fun bigBikeAndSwitchOff() {
        assertFalse(banned(milan, rome, big))
        // Switch off: the old rule, motorways banned everywhere for a bike under 150 cc.
        assertTrue(banned(munich, berlin, options = RouteOptions(motorwaysByCountry = false)))
    }

    @Test
    fun unknownCountriesKeepTheSafeRule() {
        val sea = LatLon(40.0, 5.0)
        assertNull(MotorwayCountries.of(listOf(munich, sea)))
        assertNull(MotorwayCountries.of(emptyList()))
        assertTrue(RouteOptions().forBike(small, null).noMotorways)
        assertTrue(RouteOptions().forBike(small).noMotorways)
        assertTrue(RouteOptions().forBike(small, emptyList()).noMotorways)
    }

    @Test
    fun rulesPerCountry() {
        for (code in listOf("IT")) assertTrue(CountryRules.of(code)!!.forbidsSmallBike, code)
        for (code in listOf("DE", "AT", "CH", "FR", "ES", "SI", "LU")) assertFalse(CountryRules.of(code)!!.forbidsSmallBike, code)
        assertEquals(60, CountryRules.of("DE")!!.motorwayMinSpeedKmh)
        assertEquals(60, CountryRules.of("AT")!!.motorwayMinSpeedKmh)
        assertEquals(80, CountryRules.of("CH")!!.motorwayMinSpeedKmh)
        assertTrue(CountryRules.anyForbidsSmallBike(listOf("DE", "IT")))
        assertFalse(CountryRules.anyForbidsSmallBike(listOf("DE", "AT", "XX")))
    }

    @Test
    fun theWarningNamesTheCountryThatForbidsIt() {
        val w = CountryWarnings.of(listOf("DE", "IT"), home = "DE", smallBike = true)
        val note = assertNotNull(w.notices.single { it.country == "IT" })
        assertTrue(CountryNote.MotorwaysAvoidedForBike in note.notes)
        assertTrue(CountryWarnings.of(listOf("DE", "IT"), home = "DE").notices.single().notes.none { it == CountryNote.MotorwaysAvoidedForBike })
    }

    @Test
    fun theSwitchTravelsWithTheRide() {
        assertEquals(false, RideLink.parseOptions(RideLink.optionsCode(RouteOptions(motorwaysByCountry = false)))?.motorwaysByCountry)
        assertEquals(true, RideLink.parseOptions(RideLink.optionsCode(RouteOptions()))?.motorwaysByCountry)
    }
}
