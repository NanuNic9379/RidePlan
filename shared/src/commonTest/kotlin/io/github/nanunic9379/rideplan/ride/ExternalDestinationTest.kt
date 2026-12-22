package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.ride.ExternalDestination.Address
import io.github.nanunic9379.rideplan.ride.ExternalDestination.Place
import io.github.nanunic9379.rideplan.ride.ExternalDestination.ShortLink
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExternalDestinationTest {
    private fun parse(text: String) = ExternalDestinations.parse(text)

    private fun place(text: String): Place = assertIs(parse(text))

    private inline fun <reified T> assertIs(value: Any?): T {
        assertTrue(value is T, "Expected ${T::class.simpleName} but was $value")
        return value as T
    }

    private fun assertNear(expected: LatLon, actual: LatLon, tolerance: Double = 0.00001) {
        assertTrue(abs(expected.lat - actual.lat) < tolerance && abs(expected.lon - actual.lon) < tolerance, "$expected != $actual")
    }

    // geo: URIs

    @Test
    fun geoWithCoordinatesOnly() {
        val p = place("geo:45.4642,9.1900")
        assertEquals(LatLon(45.4642, 9.19), p.point)
        assertNull(p.label)
        assertEquals(false, p.navigate)
    }

    @Test
    fun geoWithAltitudeAndUncertainty() {
        assertEquals(LatLon(46.5, 11.35), place("geo:46.5,11.35,1200;u=35").point)
    }

    @Test
    fun geoZeroZeroWithCoordinatesAndLabelFromWhatsApp() {
        val p = place("geo:0,0?q=45.4642,9.19(Duomo di Milano)")
        assertEquals(LatLon(45.4642, 9.19), p.point)
        assertEquals("Duomo di Milano", p.label)
    }

    @Test
    fun geoLabelCanBeUrlEncoded() {
        val p = place("geo:0,0?q=43.7696,11.2558(Piazza%20del%20Duomo%2C%20Firenze)")
        assertEquals("Piazza del Duomo, Firenze", p.label)
        assertEquals(LatLon(43.7696, 11.2558), p.point)
    }

    @Test
    fun geoWithNegativeCoordinates() {
        assertEquals(LatLon(-33.8688, 151.2093), place("geo:-33.8688,151.2093").point)
        assertEquals(LatLon(40.7128, -74.006), place("geo:0,0?q=40.7128,-74.0060").point)
    }

    @Test
    fun geoZeroZeroWithAnAddressNeedsTheSearch() {
        val a = assertIs<Address>(parse("geo:0,0?q=Via%20Roma%201%2C%2010121%20Torino"))
        assertEquals("Via Roma 1, 10121 Torino", a.query)
        assertEquals(false, a.navigate)
    }

    @Test
    fun geoAddressWithPlusSigns() {
        assertEquals("Corso Italia 5 Cortina", assertIs<Address>(parse("geo:0,0?q=Corso+Italia+5+Cortina")).query)
    }

    @Test
    fun geoWithPositionAndNameMeansThatPlace() {
        val p = place("geo:46.0,11.0?q=Rifugio%20Rosetta")
        assertEquals(LatLon(46.0, 11.0), p.point)
        assertEquals("Rifugio Rosetta", p.label)
    }

    @Test
    fun geoWithoutAnythingUsefulIsNothing() {
        assertNull(parse("geo:0,0"))
        assertNull(parse("geo:"))
        assertNull(parse("geo:abc,def"))
        assertNull(parse("geo:0,0?q="))
    }

    @Test
    fun geoWithOutOfRangeCoordinatesIsNothing() {
        assertNull(parse("geo:91.0,10.0"))
        assertNull(parse("geo:0,0?q=45.0,181.0(x)"))
    }

    @Test
    fun geoSchemeIsCaseInsensitive() {
        assertEquals(LatLon(45.0, 9.0), place("GEO:45.0,9.0").point)
    }

    // google.navigation:

    @Test
    fun navigationToCoordinatesStartsNavigation() {
        val p = place("google.navigation:q=45.4642,9.19")
        assertEquals(LatLon(45.4642, 9.19), p.point)
        assertTrue(p.navigate)
    }

    @Test
    fun navigationKeepsWorkingWithAMode() {
        assertEquals(LatLon(45.4642, 9.19), place("google.navigation:q=45.4642,9.19&mode=l").point)
        assertEquals(LatLon(45.4642, 9.19), place("google.navigation:q=45.4642,9.19&mode=d&avoid=tf").point)
    }

    @Test
    fun navigationToAnAddress() {
        val a = assertIs<Address>(parse("google.navigation:q=Via+Roma+1,+Milano&mode=d"))
        assertEquals("Via Roma 1, Milano", a.query)
        assertTrue(a.navigate)
    }

    @Test
    fun navigationToAnEncodedAddressWithAccents() {
        val a = assertIs<Address>(parse("google.navigation:q=Passo+dello+Stelvio%2C+Bormio+%C3%A8"))
        assertEquals("Passo dello Stelvio, Bormio è", a.query)
    }

    @Test
    fun navigationWithPositionAndName() {
        val p = place("google.navigation:ll=46.5,10.45&q=Passo+Stelvio&mode=l")
        assertEquals(LatLon(46.5, 10.45), p.point)
        assertEquals("Passo Stelvio", p.label)
        assertTrue(p.navigate)
    }

    @Test
    fun navigationWithoutDestinationIsNothing() {
        assertNull(parse("google.navigation:mode=d"))
        assertNull(parse("google.navigation:"))
    }

    // Google Maps links

    @Test
    fun googlePlaceLinkUsesThePinNotTheViewport() {
        val p = place("https://www.google.com/maps/place/Duomo+di+Milano/@45.4640976,9.1919265,17z/data=!3m1!4b1!4m6!3m5!1s0x4786c6aec9a6a9b5:0x8d0c0b1d1c0e2c8e!8m2!3d45.4641943!4d9.1896346!16zL20vMDE4OXI")
        assertEquals(LatLon(45.4641943, 9.1896346), p.point)
        assertEquals("Duomo di Milano", p.label)
    }

    @Test
    fun googlePlaceLinkWithOnlyTheViewport() {
        val p = place("https://www.google.com/maps/place/Colosseo/@41.8902102,12.4922309,17z")
        assertEquals(LatLon(41.8902102, 12.4922309), p.point)
        assertEquals("Colosseo", p.label)
    }

    @Test
    fun googlePlaceNameWithEncodedCharacters() {
        val p = place("https://www.google.com/maps/place/Caff%C3%A8+Pedrocchi/@45.4081,11.8774,17z")
        assertEquals("Caffè Pedrocchi", p.label)
    }

    @Test
    fun googlePlaceLinkWithoutCoordinatesNeedsTheSearch() {
        assertEquals("Trattoria da Mario", assertIs<Address>(parse("https://www.google.com/maps/place/Trattoria+da+Mario")).query)
    }

    @Test
    fun googlePlaceWithCoordinatesAsTheName() {
        val p = place("https://www.google.com/maps/place/45.4642,9.19/@45.4642,9.19,15z")
        assertEquals(LatLon(45.4642, 9.19), p.point)
        assertNull(p.label)
    }

    @Test
    fun googleQueryLinkWithCoordinates() {
        assertEquals(LatLon(45.4642, 9.19), place("https://maps.google.com/?q=45.4642,9.19").point)
        assertEquals(LatLon(45.4642, 9.19), place("https://www.google.com/maps?q=45.4642,9.19").point)
        assertEquals(LatLon(45.4642, 9.19), place("https://maps.google.com/maps?ll=45.4642,9.19&z=14").point)
    }

    @Test
    fun googleQueryLinkWithText() {
        assertEquals("pizzeria Bologna", assertIs<Address>(parse("https://www.google.com/maps?q=pizzeria+Bologna")).query)
    }

    @Test
    fun googleSearchApiLink() {
        assertEquals(LatLon(45.4642, 9.19), place("https://www.google.com/maps/search/?api=1&query=45.4642%2C9.19").point)
        assertEquals("Stelvio", assertIs<Address>(parse("https://www.google.com/maps/search/?api=1&query=Stelvio")).query)
    }

    @Test
    fun googleSearchPathLink() {
        assertEquals("distributore Aosta", assertIs<Address>(parse("https://www.google.com/maps/search/distributore+Aosta/@45.73,7.31,13z")).query)
    }

    @Test
    fun googleDirectionsApiToADestinationOnly() {
        val p = place("https://www.google.com/maps/dir/?api=1&destination=44.4056%2C8.9463&travelmode=driving&dir_action=navigate")
        assertEquals(LatLon(44.4056, 8.9463), p.point)
        assertTrue(p.navigate)
    }

    @Test
    fun googleDirectionsApiWithAnOriginIsARide() {
        assertNull(parse("https://www.google.com/maps/dir/?api=1&origin=45.0,9.0&destination=44.4056,8.9463"))
    }

    @Test
    fun googleDirectionsWithEmptyOriginAndOneDestination() {
        val p = place("https://www.google.com/maps/dir//Passo+Gavia/@46.34,10.49,13z/data=!4m8!4m7!1m0!1m5!1m1!1s0x0:0x1!2m2!1d10.4947!2d46.3438")
        assertEquals("Passo Gavia", p.label)
        assertEquals(LatLon(46.34, 10.49), p.point)
    }

    @Test
    fun googleDirectionsWithTwoStopsIsARide() {
        assertNull(parse("https://www.google.com/maps/dir/Milano/Torino/@45.2,8.5,9z"))
        assertNull(parse("https://www.google.com/maps/dir/45.0,9.0/44.0,8.0"))
    }

    @Test
    fun googleOldDestinationLink() {
        assertEquals(LatLon(45.0, 9.0), place("https://maps.google.com/maps?daddr=45.0,9.0").point)
        assertNull(parse("https://maps.google.com/maps?saddr=44.0,8.0&daddr=45.0,9.0"))
    }

    @Test
    fun googleViewportLink() {
        assertEquals(LatLon(45.5, 9.25), place("https://www.google.com/maps/@45.5,9.25,14z").point)
    }

    @Test
    fun googleLinkOnOtherCountryDomain() {
        assertEquals(LatLon(45.4642, 9.19), place("https://www.google.it/maps?q=45.4642,9.19").point)
    }

    @Test
    fun otherGooglePagesAreNotPlaces() {
        assertNull(parse("https://www.google.com/search?q=45.0,9.0"))
        assertNull(parse("https://www.example.com/maps/place/Foo/@45.0,9.0,17z"))
    }

    @Test
    fun googleShortLinksNeedToBeOpenedFirst() {
        assertEquals(ShortLink("https://maps.app.goo.gl/AbCdEf123"), parse("https://maps.app.goo.gl/AbCdEf123"))
        assertEquals(ShortLink("https://goo.gl/maps/xyz"), parse("https://goo.gl/maps/xyz"))
    }

    @Test
    fun sharedTextWithAPlaceNameAndAShortLink() {
        val shared = "Rifugio Auronzo\nhttps://maps.app.goo.gl/Qw12Er34Ty56"
        assertEquals(ShortLink("https://maps.app.goo.gl/Qw12Er34Ty56"), parse(shared))
    }

    @Test
    fun sharedTextWithAFullLinkAndAName() {
        val shared = "Bar Sport · Via Garibaldi 3\nhttps://www.google.com/maps/place/Bar+Sport/@45.1,9.2,17z/data=!3d45.1001!4d9.2002"
        assertEquals(LatLon(45.1001, 9.2002), place(shared).point)
    }

    // Other apps and plain text

    @Test
    fun openStreetMapLinks() {
        assertEquals(LatLon(45.1, 9.2), place("https://www.openstreetmap.org/?mlat=45.1&mlon=9.2#map=16/45.1/9.2").point)
        assertEquals(LatLon(45.1, 9.2), place("https://www.openstreetmap.org/#map=16/45.1/9.2").point)
    }

    @Test
    fun appleMapsLinks() {
        val p = place("https://maps.apple.com/?ll=45.4642,9.19&q=Duomo")
        assertEquals(LatLon(45.4642, 9.19), p.point)
        assertEquals("Duomo", p.label)
    }

    @Test
    fun plainCoordinatesShared() {
        assertEquals(LatLon(45.4642, 9.19), place("45.4642, 9.1900").point)
        assertEquals(LatLon(45.4642, 9.19), place("45.4642,9.1900").point)
        assertEquals(LatLon(-33.8688, 151.2093), place("  -33.8688 151.2093 ").point)
    }

    @Test
    fun ordinaryNumbersAndTextAreNotAPlace() {
        assertNull(parse("12, 34"))
        assertNull(parse("Ci vediamo alle 18.30"))
        assertNull(parse(""))
        assertNull(parse("   "))
        assertNull(parse("https://example.com/page"))
    }

    // Plus codes

    @Test
    fun fullPlusCodeInAGeoQuery() {
        val p = place("geo:0,0?q=8FVC9G8F%2B6W")
        assertNear(LatLon(47.3655, 8.5247), p.point, 0.001)
    }

    @Test
    fun fullPlusCodeAsSharedText() {
        assertNear(LatLon(47.3655, 8.5247), place("8FVC9G8F+6W").point, 0.001)
    }

    @Test
    fun plusCodeDecodingMatchesTheReferenceValues() {
        // Worked by hand from the specification: pairs 7FG49QCJ2V, then the grid digit X (row 4, column 3).
        assertNear(LatLon(20.3701125, 2.782234375), OpenLocationCode.decode("7FG49QCJ+2VX")!!, 0.0000001)
        assertNear(LatLon(47.0000625, 8.0000625), OpenLocationCode.decode("8FVC2222+22")!!, 0.0000001)
    }

    @Test
    fun shortPlusCodeWithATownGoesToTheSearch() {
        assertEquals("9G8F+6W Zurich", assertIs<Address>(parse("geo:0,0?q=9G8F%2B6W%20Zurich")).query)
    }

    @Test
    fun invalidPlusCodesAreNotDecoded() {
        assertNull(OpenLocationCode.decode("8FVC9G8F6W"))
        assertNull(OpenLocationCode.decode("1111AAAA+22"))
        assertNull(OpenLocationCode.decode("Milano"))
    }
}
