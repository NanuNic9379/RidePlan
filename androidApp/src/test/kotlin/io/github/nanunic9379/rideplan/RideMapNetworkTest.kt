package io.github.nanunic9379.rideplan

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.maplibre.compose.resource.MapResourceError
import org.maplibre.compose.resource.MapResourceLoad
import java.net.InetSocketAddress
import kotlin.time.ExperimentalTime

/** #129: every HTTP outcome of a map download request maps to the right [MapResourceLoad]. */
@OptIn(ExperimentalTime::class)
class RideMapNetworkTest {
    private lateinit var server: HttpServer
    private val seenHeaders = mutableMapOf<String, String?>()

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun respond(path: String, code: Int, body: ByteArray = ByteArray(0), headers: Map<String, String> = emptyMap()) {
            server.createContext(path) { ex ->
                seenHeaders["If-None-Match"] = ex.requestHeaders.getFirst("If-None-Match")
                seenHeaders["Range"] = ex.requestHeaders.getFirst("Range")
                headers.forEach { (k, v) -> ex.responseHeaders.add(k, v) }
                if (code == 204 || code == 304 || body.isEmpty()) {
                    ex.sendResponseHeaders(code, -1)
                } else {
                    ex.sendResponseHeaders(code, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                }
                ex.close()
            }
        }
        respond("/ok", 200, "tile".toByteArray(), mapOf("ETag" to "\"abc\"", "Cache-Control" to "max-age=60"))
        respond("/notmodified", 304)
        respond("/empty", 204)
        respond("/missing", 404)
        respond("/limited", 429, headers = mapOf("Retry-After" to "30"))
        respond("/limited-bad", 429, headers = mapOf("Retry-After" to "tomorrow"))
        respond("/boom", 503)
        respond("/teapot", 418)
        server.createContext("/go") { ex ->
            ex.responseHeaders.add("Location", "/ok")
            ex.sendResponseHeaders(302, -1)
            ex.close()
        }
        server.createContext("/loop") { ex ->
            ex.responseHeaders.add("Location", "/loop")
            ex.sendResponseHeaders(302, -1)
            ex.close()
        }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun url(path: String) = "http://127.0.0.1:${server.address.port}$path"

    private fun fetch(path: String, etag: String? = null, range: LongRange? = null) =
        RideMapNetwork.fetch(url(path), etag, range)

    @Test
    fun `a good answer gives its bytes, etag and expiry`() {
        val r = fetch("/ok") as MapResourceLoad.Bytes
        assertArrayEquals("tile".toByteArray(), r.bytes)
        assertEquals("\"abc\"", r.etag)
        assertNotNull(r.expires)
    }

    @Test
    fun `the etag and the range are sent`() {
        fetch("/ok", etag = "\"old\"", range = 10L..19L)
        assertEquals("\"old\"", seenHeaders["If-None-Match"])
        assertEquals("bytes=10-19", seenHeaders["Range"])
    }

    @Test
    fun `not modified and no content have their own results`() {
        assertTrue(fetch("/notmodified") is MapResourceLoad.NotModified)
        assertTrue(fetch("/empty") is MapResourceLoad.NoContent)
    }

    @Test
    fun `a missing file is NotFound`() {
        assertEquals(MapResourceError.NotFound, (fetch("/missing") as MapResourceLoad.Failed).reason)
    }

    @Test
    fun `too many requests is RateLimit with the wait the server asks`() {
        val r = fetch("/limited") as MapResourceLoad.Failed
        assertEquals(MapResourceError.RateLimit, r.reason)
        assertNotNull(r.retryAfter)
        assertNull((fetch("/limited-bad") as MapResourceLoad.Failed).retryAfter)
    }

    @Test
    fun `a server error is Server and any other status is Other`() {
        assertEquals(MapResourceError.Server, (fetch("/boom") as MapResourceLoad.Failed).reason)
        assertEquals(MapResourceError.Other, (fetch("/teapot") as MapResourceLoad.Failed).reason)
    }

    @Test
    fun `a redirect is followed`() {
        assertTrue(fetch("/go") is MapResourceLoad.Bytes)
    }

    @Test
    fun `a redirect loop fails as a connection error instead of hanging`() {
        assertEquals(MapResourceError.Connection, (fetch("/loop") as MapResourceLoad.Failed).reason)
    }

    @Test
    fun `an unreachable server is a connection error`() {
        val dead = url("/ok")
        server.stop(0)
        assertEquals(MapResourceError.Connection, (RideMapNetwork.fetch(dead, null, null) as MapResourceLoad.Failed).reason)
    }
}
