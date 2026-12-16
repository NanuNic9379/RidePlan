package io.github.nanunic9379.rideplan.place

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaceLookupTest {
    @Test fun tagsBecomeInfo() {
        val info = PlaceLookup.fromTags(
            mapOf(
                "tourism" to "viewpoint", "name" to "Belvedere", "description" to "Lake view",
                "ele" to "1,234.5 m", "direction" to "90", "opening_hours" to "24/7",
                "website" to "https://example.org", "wikipedia" to "it:Passo dello Stelvio",
            ),
        )
        assertEquals("Belvedere", info.name)
        assertEquals("viewpoint", info.kind)
        assertEquals(1234.5, info.elevationM)
        assertEquals("90", info.direction)
        assertEquals("24/7", info.openingHours)
        assertEquals("https://it.wikipedia.org/wiki/Passo_dello_Stelvio", info.wikipediaUrl)
        assertTrue(!info.isEmpty)
    }

    @Test fun cameraDirectionIsUsedWithoutDirection() =
        assertEquals("NE", PlaceLookup.fromTags(mapOf("camera:direction" to "NE")).direction)

    @Test fun unsafeWebsiteAndBadElevationAreDropped() {
        val info = PlaceLookup.fromTags(mapOf("website" to "javascript:alert(1)", "ele" to "high", "wikipedia" to "NoLanguage"))
        assertNull(info.website)
        assertNull(info.elevationM)
        assertNull(info.wikipediaUrl)
        assertTrue(info.isEmpty)
    }

    @Test fun commonsTagGivesTheFile() =
        assertEquals("Lago di Como.jpg", PlaceLookup.commonsFileOf("File:Lago di Como.jpg", null))

    @Test fun commonsCategoryGivesNoFile() = assertNull(PlaceLookup.commonsFileOf("Category:Lago di Como", null))

    @Test fun imageTagOnCommonsGivesTheFile() {
        assertEquals(
            "Lago di Como.jpg",
            PlaceLookup.commonsFileOf(null, "https://commons.wikimedia.org/wiki/File:Lago_di_Como.jpg"),
        )
        assertEquals(
            "Passo d'oro.jpg",
            PlaceLookup.commonsFileOf(null, "https://commons.wikimedia.org/wiki/Special:FilePath/Passo_d%27oro.jpg?width=300"),
        )
    }

    @Test fun imageTagOnAnotherSiteGivesNoFile() =
        assertNull(PlaceLookup.commonsFileOf(null, "https://example.com/photo.jpg"))

    @Test fun answerWithTheRichestElement() {
        val body = """{"elements":[
            {"type":"node","id":1,"tags":{"tourism":"viewpoint"}},
            {"type":"node","id":2,"tags":{"tourism":"viewpoint","name":"Sasso","wikidata":"Q42"}}]}"""
        val info = assertNotNull(PlaceLookup.parse(body))
        assertEquals("Sasso", info.name)
        assertEquals("Q42", info.wikidata)
    }

    @Test fun nearestElementWinsWhenThePositionIsKnown() {
        val body = """{"elements":[
            {"type":"node","id":1,"lat":46.0001,"lon":11.0,"tags":{"tourism":"viewpoint","name":"Far","description":"d","ele":"1"}},
            {"type":"way","id":2,"center":{"lat":46.00001,"lon":11.0},"tags":{"tourism":"attraction","name":"Near"}}]}"""
        assertEquals("Near", PlaceLookup.parse(body, LatLon(46.0, 11.0))?.name)
    }

    @Test fun emptyOrBrokenAnswerIsNull() {
        assertNull(PlaceLookup.parse("""{"elements":[]}"""))
        assertNull(PlaceLookup.parse("not json"))
    }

    @Test fun wikidataImageIsRead() {
        val body = """{"claims":{"P18":[{"mainsnak":{"datavalue":{"value":"Stelvio Pass.jpg","type":"string"}}}]}}"""
        assertEquals("Stelvio Pass.jpg", PlaceLookup.parseWikidata(body))
        assertNull(PlaceLookup.parseWikidata("""{"claims":{}}"""))
    }

    @Test fun commonsAnswerGivesPhotoAuthorAndLicence() {
        val body = """{"query":{"pages":{"123":{"imageinfo":[{
            "thumburl":"https://upload.wikimedia.org/thumb/x.jpg","url":"https://upload.wikimedia.org/x.jpg",
            "descriptionurl":"https://commons.wikimedia.org/wiki/File:X.jpg",
            "extmetadata":{"Artist":{"value":"<a href=\"//commons.wikimedia.org/wiki/User:Ann\">Ann &amp; Bob</a>"},
            "LicenseShortName":{"value":"CC BY-SA 4.0"}}}]}}}}"""
        val photo = assertNotNull(PlaceLookup.parseCommons(body))
        assertEquals("https://upload.wikimedia.org/thumb/x.jpg", photo.thumbUrl)
        assertEquals("https://commons.wikimedia.org/wiki/File:X.jpg", photo.pageUrl)
        assertEquals("Ann & Bob", photo.author)
        assertEquals("CC BY-SA 4.0", photo.license)
    }

    @Test fun missingFileOnCommonsIsNull() =
        assertNull(PlaceLookup.parseCommons("""{"query":{"pages":{"-1":{"title":"File:Nope.jpg","missing":""}}}}"""))

    @Test fun plainTextStripsTagsAndSpaces() =
        assertEquals("Jane Doe", PlaceLookup.plainText("<span>Jane</span>\n  <b>Doe</b>"))

    @Test fun requestSendsOnlyTheRoundedPosition() {
        val url = PlaceLookup.url(LatLon(46.123456789, 11.987654321))
        assertTrue(url.startsWith(PlaceLookup.OVERPASS + "?data="))
        assertTrue(url.contains("46.12346"))
        assertTrue(url.contains("11.98765"))
        assertTrue(!url.contains("123456789"))
    }

    @Test fun mirrorIsAskedWithTheSameQuery() {
        val at = LatLon(45.82608, 9.10039)
        val mirror = PlaceLookup.OVERPASS_SERVERS[1]
        val url = PlaceLookup.url(at, mirror)
        assertTrue(url.startsWith("$mirror?data="))
        assertEquals(PlaceLookup.url(at).substringAfter("?data="), url.substringAfter("?data="))
    }

    @Test fun coordinatesAreRoundedWithoutNoise() {
        assertEquals("46.00001", PlaceLookup.coord(46.000012))
        assertEquals("-0.50000", PlaceLookup.coord(-0.5))
    }

    private val pin = LatLon(45.0, 9.0)

    @Test fun mapAnswerGivesTheNodeTags() {
        val body = """{"elements":[
            {"type":"node","id":1,"lat":45.0001,"lon":9.0001,"tags":{"tourism":"viewpoint","name":"Belvedere","ele":"512 m"}},
            {"type":"node","id":2,"lat":45.0001,"lon":9.0002,"tags":{"amenity":"bench"}}]}"""
        val info = assertNotNull(PlaceLookup.parseMap(body, pin))
        assertEquals("Belvedere", info.name)
        assertEquals(512.0, info.elevationM)
    }

    @Test fun mapAnswerPlacesAWayAtTheCentreOfItsNodes() {
        val body = """{"elements":[
            {"type":"node","id":10,"lat":45.0002,"lon":9.0},
            {"type":"node","id":11,"lat":45.0004,"lon":9.0},
            {"type":"way","id":5,"nodes":[10,11],"tags":{"tourism":"attraction","name":"Faro"}},
            {"type":"way","id":6,"nodes":[99],"tags":{"tourism":"viewpoint","name":"No nodes"}}]}"""
        assertEquals("Faro", PlaceLookup.parseMap(body, pin)?.name)
    }

    @Test fun mapAnswerNearestElementWinsAndFarOnesAreIgnored() {
        val body = """{"elements":[
            {"type":"node","id":1,"lat":45.0005,"lon":9.0,"tags":{"tourism":"viewpoint","name":"Far"}},
            {"type":"node","id":2,"lat":45.0001,"lon":9.0,"tags":{"tourism":"viewpoint","name":"Near"}},
            {"type":"node","id":3,"lat":45.01,"lon":9.0,"tags":{"tourism":"viewpoint","name":"Outside"}}]}"""
        assertEquals("Near", PlaceLookup.parseMap(body, pin)?.name)
        assertNull(PlaceLookup.parseMap("""{"elements":[{"type":"node","id":3,"lat":45.01,"lon":9.0,"tags":{"tourism":"viewpoint"}}]}""", pin))
        assertNull(PlaceLookup.parseMap("not json", pin))
    }

    @Test fun mapUrlIsASmallBox() {
        val url = PlaceLookup.mapUrl(pin)
        assertTrue(url.startsWith("https://api.openstreetmap.org/api/0.6/map.json?bbox=8.99"))
        val v = url.substringAfter("bbox=").split(",").map { it.toDouble() }
        assertTrue(v[2] - v[0] < 0.005 && v[3] - v[1] < 0.005)
    }
}
