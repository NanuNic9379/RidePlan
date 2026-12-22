package io.github.nanunic9379.rideplan.place

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PlaceCacheTest {
    private val body = """{"elements":[{"type":"node","id":1,"lat":10.0,"lon":10.0,"tags":{"tourism":"viewpoint","name":"Belvedere"}}]}"""
    private val noBytes: suspend (String) -> ByteArray = { ByteArray(0) }

    @Test fun slowServerDoesNotHoldBackTheFastOne() = runTest {
        val at = LatLon(10.0, 10.0)
        val fetch = PlaceFetch(text = { url ->
            if (url.startsWith(PlaceLookup.OVERPASS_SERVERS[0])) { delay(100_000); "" } else { delay(500); body }
        }, bytes = noBytes)
        val out = PlaceCache.load(at, fetch)
        assertEquals("Belvedere", assertIs<PlaceCache.Outcome.Found>(out).info.name)
        assertTrue(currentTime < 2_000, "took $currentTime ms")
    }

    @Test fun everySourceHangingEndsQuicklyAsUnreachable() = runTest {
        val fetch = PlaceFetch(text = { delay(1_000_000); "" }, bytes = noBytes)
        val out = PlaceCache.load(LatLon(11.0, 11.0), fetch, attemptMs = 5_000, rounds = 2, pauseMs = 1_000)
        assertIs<PlaceCache.Outcome.Unreachable>(out)
        assertEquals(11_000, currentTime)
    }

    @Test fun errorPageIsNotMistakenForNothingThere() = runTest {
        val fetch = PlaceFetch(text = { "<html>Too many requests</html>" }, bytes = noBytes)
        assertIs<PlaceCache.Outcome.Unreachable>(PlaceCache.load(LatLon(12.0, 12.0), fetch, rounds = 1))
    }

    @Test fun emptyAnswerMeansNothingThereAndIsRemembered() = runTest {
        var calls = 0
        val fetch = PlaceFetch(text = { calls++; """{"elements":[]}""" }, bytes = noBytes)
        val at = LatLon(13.0, 13.0)
        assertIs<PlaceCache.Outcome.NothingThere>(PlaceCache.load(at, fetch))
        val before = calls
        assertIs<PlaceCache.Outcome.NothingThere>(PlaceCache.load(at, fetch))
        assertEquals(before, calls)
    }

    @Test fun failureIsNotRememberedSoNextTapRetries() = runTest {
        val at = LatLon(14.0, 14.0)
        val down = PlaceFetch(text = { error("offline") }, bytes = noBytes)
        assertIs<PlaceCache.Outcome.Unreachable>(PlaceCache.load(at, down, rounds = 1))
        val up = PlaceFetch(text = { body }, bytes = noBytes)
        assertIs<PlaceCache.Outcome.Found>(PlaceCache.load(at, up, rounds = 1))
    }

    @Test fun aMirrorThatTakesEightSecondsStillAnswersWithTheDefaultLimit() = runTest {
        // Measured near Bari: the main server hangs and the VK mirror needs about 7.5 s.
        val fetch = PlaceFetch(text = { url ->
            when {
                url.startsWith(PlaceLookup.OVERPASS_SERVERS[0]) -> { delay(1_000_000); "" }
                url.startsWith(PlaceLookup.OVERPASS_SERVERS[1]) -> { delay(8_000); body }
                else -> error("too big")
            }
        }, bytes = noBytes)
        assertIs<PlaceCache.Outcome.Found>(PlaceCache.load(LatLon(15.0, 15.0), fetch))
    }

    @Test fun aViewpointWithOnlyAPinIsFoundButHasNoDetails() = runTest {
        val bare = """{"elements":[{"type":"node","id":2,"lat":16.0,"lon":16.0,"tags":{"tourism":"viewpoint"}}]}"""
        val out = PlaceCache.load(LatLon(16.0, 16.0), PlaceFetch(text = { bare }, bytes = noBytes), rounds = 1)
        assertTrue(assertIs<PlaceCache.Outcome.Found>(out).info.isEmpty)
    }

    @Test fun theOsmApiAnswerOfADenseBlockIsUsedWhenOverpassIsBusy() = runTest {
        val filler = (1..3000).joinToString(",") { """{"type":"node","id":${1000 + it},"lat":17.0,"lon":17.0,"tags":{"shop":"yes"}}""" }
        val map = """{"elements":[$filler,{"type":"node","id":9,"lat":17.0,"lon":17.0,"tags":{"tourism":"viewpoint","name":"Lungomare"}}]}"""
        val fetch = PlaceFetch(text = { url -> if (url.startsWith(PlaceLookup.OSM_MAP)) map else error("HTTP 502") }, bytes = noBytes)
        assertEquals("Lungomare", assertIs<PlaceCache.Outcome.Found>(PlaceCache.load(LatLon(17.0, 17.0), fetch, rounds = 1)).info.name)
    }

    @Test fun overpassAnswerDetection() {
        assertTrue(PlaceLookup.isAnswer("""{"elements":[]}"""))
        assertTrue(!PlaceLookup.isAnswer("<html></html>"))
    }
}
