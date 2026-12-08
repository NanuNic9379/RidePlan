package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.social.NostrEvent
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The test vector of the follow page (#453): a follow link and a position event made by this code,
 * kept in docs/follow/test/vector.json, which the page's own test (docs/follow/test/follow-crypto.test.mjs, run by the Docs workflow)
 * decrypts with the browser code. This test fails when the Kotlin side no longer matches the file,
 * so the two cannot drift apart.
 *
 * To write the file again (after a deliberate format change): RIDEPLAN_WRITE_FOLLOW_VECTOR=1.
 */
class FollowVectorTest {
    private val file = File("../docs/follow/test/vector.json")
    private val secret = ByteArray(32) { (it * 7 + 3).toByte() }
    private val name = "Lago di Como"
    private val relays = listOf("wss://relay.damus.io", "wss://nos.lol")
    private val route = listOf(LatLon(45.81, 9.08), LatLon(45.85, 9.12), LatLon(45.9, 9.2), LatLon(46.0, 9.25))
    private val now = 1_765_000_000L
    private val fix = LiveFix(lat = 45.86123, lon = 9.13456, speedKmh = 57.0, headingDeg = 93.0)
    private val pretty = Json { prettyPrint = true }

    private fun link(): String = FollowLink.encode(FollowLink.Follow(LiveGroupKeys(secret).followKey(), relays, name, listOf(route)))

    private fun write() {
        val keys = LiveGroupKeys(secret)
        val event = PositionCodec(keys, ThrowawayKey(), "Anna 🏍").seal(fix, 7, now)
        val w = LiveGroupKeys.windowOf(now)
        val json = buildJsonObject {
            put("about", "Made by FollowVectorTest.kt (#453): a follow link and a position event the page must decrypt.")
            put("link", link())
            put("now", now)
            put("topics", buildJsonArray { add(JsonPrimitive(keys.topic(w))); add(JsonPrimitive(keys.topic(w - 1))) })
            put("event", Json.parseToJsonElement(event.toJson()))
            put(
                "expected",
                buildJsonObject {
                    put("rider", event.pubkey)
                    put("nickname", "Anna 🏍")
                    put("lat", 45.8612)
                    put("lon", 9.1346)
                    put("speedKmh", 50)
                    put("headingDeg", 90.0)
                    put("stopped", false)
                    put("sequence", 7)
                    put("sentAt", now)
                },
            )
        }
        file.parentFile.mkdirs()
        file.writeText(pretty.encodeToString(JsonObject.serializer(), json) + "\n")
    }

    @Test
    fun vectorMatchesTheKotlinCode() {
        if (System.getenv("RIDEPLAN_WRITE_FOLLOW_VECTOR") == "1" || !file.exists()) write()
        val v = Json.parseToJsonElement(file.readText()).jsonObject
        // The link is deterministic: the same inputs give the same text.
        assertEquals(link(), v["link"]!!.jsonPrimitive.content)
        val follow = assertNotNull(FollowLink.decode(v["link"]!!.jsonPrimitive.content))
        val keys = LiveGroupKeys.of(follow.key)
        val at = v["now"]!!.jsonPrimitive.long
        val w = LiveGroupKeys.windowOf(at)
        assertEquals(listOf(keys.topic(w), keys.topic(w - 1)), v["topics"]!!.jsonArray.map { it.jsonPrimitive.content })

        val e = v["event"]!!.jsonObject
        val event = NostrEvent(
            id = e["id"]!!.jsonPrimitive.content,
            pubkey = e["pubkey"]!!.jsonPrimitive.content,
            createdAt = e["created_at"]!!.jsonPrimitive.long,
            kind = e["kind"]!!.jsonPrimitive.int,
            tags = e["tags"]!!.jsonArray.map { t -> t.jsonArray.map { it.jsonPrimitive.content } },
            content = e["content"]!!.jsonPrimitive.content,
            sig = e["sig"]!!.jsonPrimitive.content,
        )
        // A follower (keys from the link only) opens what a rider sealed with the group secret.
        val p = assertNotNull(PositionCodec(keys, ThrowawayKey(), "").open(event, at, ReplayGuard(), Secp256k1Verifier))
        val x = v["expected"]!!.jsonObject
        assertEquals(x["rider"]!!.jsonPrimitive.content, p.rider)
        assertEquals(x["nickname"]!!.jsonPrimitive.content, p.nickname)
        assertEquals(x["lat"]!!.jsonPrimitive.double, p.lat, 1e-9)
        assertEquals(x["lon"]!!.jsonPrimitive.double, p.lon, 1e-9)
        assertEquals(x["speedKmh"]!!.jsonPrimitive.int, p.speedKmh)
        assertEquals(x["headingDeg"]!!.jsonPrimitive.double, assertNotNull(p.headingDeg), 1e-9)
        assertEquals(x["stopped"]!!.jsonPrimitive.boolean, p.stopped)
        assertEquals(x["sequence"]!!.jsonPrimitive.long, p.sequence)
        assertEquals(x["sentAt"]!!.jsonPrimitive.long, p.sentAt)
        // The group's own keys read it too, and a stranger's do not.
        assertNotNull(PositionCodec(LiveGroupKeys(secret), ThrowawayKey(), "").open(event, at, ReplayGuard(), Secp256k1Verifier))
        assertNull(PositionCodec(LiveGroupKeys(ByteArray(32)), ThrowawayKey(), "").open(event, at, ReplayGuard(), Secp256k1Verifier))
        assertTrue(follow.route.single().size == route.size)
    }
}
