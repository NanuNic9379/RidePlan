package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.social.NostrEvent
import io.github.nanunic9379.rideplan.social.RelayListener
import io.github.nanunic9379.rideplan.social.RelaySocket
import io.github.nanunic9379.rideplan.social.RelayTransport
import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.social.SocialStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * #856: two phones in one group, the creator and a joiner, both sharing through the same relays.
 * Each must hear the other, also after the creator made a new link and the joiner joined with it.
 */
class GroupSharingBothWaysTest {
    /** Relays in memory that forward events to matching subscriptions, like real ones do with ephemeral events. */
    private class Relays : RelayTransport {
        private val lock = Any()
        private val conns = mutableListOf<Conn>()

        inner class Conn(val url: String, val listener: RelayListener) : RelaySocket {
            val subs = mutableMapOf<String, JsonObject>()
            override fun send(text: String): Boolean {
                val out = mutableListOf<Pair<RelayListener, String>>()
                synchronized(lock) {
                    val a = Json.parseToJsonElement(text).jsonArray
                    when (a[0].jsonPrimitive.content) {
                        "EVENT" -> {
                            val e = NostrEvent.from(a[1])!!
                            conns.filter { it.url == url }.forEach { c ->
                                c.subs.filterValues { matches(it, e) }.keys.forEach { s -> out += c.listener to """["EVENT","$s",${e.toJson()}]""" }
                            }
                        }
                        "REQ" -> subs[a[1].jsonPrimitive.content] = a[2] as JsonObject
                        "CLOSE" -> subs.remove(a[1].jsonPrimitive.content)
                    }
                }
                out.forEach { (l, m) -> l.onMessage(m) }
                return true
            }
            override fun close() { synchronized(lock) { conns.remove(this) } }
        }

        private fun matches(f: JsonObject, e: NostrEvent): Boolean {
            val kinds = (f["kinds"] as? JsonArray)?.map { it.jsonPrimitive.content.toInt() }
            val topics = (f["#t"] as? JsonArray)?.map { it.jsonPrimitive.content }
            return (kinds == null || e.kind in kinds) && (topics == null || e.tag("t") in topics)
        }

        override fun connect(url: String, listener: RelayListener): RelaySocket {
            val c = Conn(url, listener)
            synchronized(lock) { conns += c }
            listener.onOpen()
            return c
        }
    }

    /** One phone: its own group store and hub, like the app builds them. */
    private inner class Phone(val nickname: String) {
        var saved: String? = null
        val groups = RideGroups(SocialStore({ saved }, { saved = it }), { 1L })
        val hub = LiveShareHub(relays, scope, sendContext = Dispatchers.Default).apply {
            source = LiveShareSource(
                groupFor = { id -> groups.resolve(id) },
                relays = { listOf("wss://one.example.org", "wss://two.example.org") },
                zones = { emptyList() },
            )
        }
        var fix = Fix(LatLon(41.3, 16.3), 0, speedMps = 14.0, bearing = 0.0)

        /** The nicknames this phone hears in [groupId], as its group page does. */
        fun listen(groupId: String): Channel<List<FriendPosition>> {
            val ch = Channel<List<FriendPosition>>(Channel.UNLIMITED)
            scope.launch(start = CoroutineStart.UNDISPATCHED) { hub.positionsOf(groupId).collect { ch.send(it) } }
            return ch
        }

        fun share(groupId: String) = hub.startRoomSharing(groupId, "x", 3_600_000L, SharePrecision.EXACT)

        suspend fun sendUntilHeard(by: Channel<List<FriendPosition>>, who: String) {
            withTimeout(20_000) {
                while (true) {
                    fix = fix.copy(timeMs = System.currentTimeMillis())
                    hub.onFix(fix)
                    delay(150)
                    val got = by.tryReceive().getOrNull()
                    if (got != null && got.any { it.nickname == who }) return@withTimeout
                }
            }
        }
    }

    private val relays = Relays()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    @Test
    fun creatorAndJoinerHearEachOther() = runBlocking {
        val gory = Phone("Gory")
        val nico = Phone("Nico")
        val made = gory.groups.create("Barletta", "Gory")
        val joined = nico.groups.joinStandalone(made.groupKey, "Barletta", "Nico")
        val lines = java.util.Collections.synchronizedList(mutableListOf<String>())
        gory.hub.diagnostics = { lines += it }
        val goryHears = gory.listen(made.groupId)
        val nicoHears = nico.listen(joined.groupId)
        assertTrue(gory.share(made.groupId))
        assertTrue(nico.share(joined.groupId))
        delay(500)
        gory.sendUntilHeard(nicoHears, "Gory")
        nico.sendUntilHeard(goryHears, "Nico")
        // The diagnostics tell what happened without giving away a position, a nickname or a key.
        assertTrue(lines.any { it.contains("opened") }, lines.toString())
        assertFalse(lines.any { it.contains(made.key) || it.contains("Nico") || it.contains("Gory") || it.contains("41.3") }, lines.toString())
    }

    @Test
    fun aNewLinkChangesWhatTheListenersMustFollowAndThenBothHearEachOther() = runBlocking {
        val gory = Phone("Gory")
        val nico = Phone("Nico")
        val made = gory.groups.create("Barletta", "Gory")
        // The creator's group page is open (it listens) when the link is renewed, as in the app.
        val before = gory.hub.keyIdOf(made.groupId)
        gory.listen(made.groupId)
        val renewed = gory.groups.renewGroup(made.groupId)!!
        // What the pages key their listening on: it must change with the link, or they go on listening to the old key.
        assertNotEquals(before, gory.hub.keyIdOf(made.groupId))
        val goryHears = gory.listen(made.groupId)
        val joined = nico.groups.joinStandalone(renewed.groupKey, "Barletta", "Nico")
        val nicoHears = nico.listen(joined.groupId)
        assertTrue(gory.share(made.groupId))
        assertTrue(nico.share(joined.groupId))
        delay(500)
        gory.sendUntilHeard(nicoHears, "Gory")
        nico.sendUntilHeard(goryHears, "Nico")
    }
}

/** The own row of the group page (#856). */
class OwnMemberRowTest {
    private fun status(group: String?, zone: Boolean = false, offline: Boolean = false) =
        ShareStatus("g", 0, inPrivateZone = zone, offline = offline, room = true, groupId = group)

    @Test
    fun ownRowSharesWhenSharingWithThisGroup() {
        val row = ownMemberRow("Nico", status("g-1"), "g-1")
        assertTrue(row.you && row.sharing)
        assertEquals(ShareLiveState.SENDING, row.ownState)
    }

    @Test
    fun ownRowDoesNotShareWhenNotSharingOrSharingWithAnotherGroup() {
        assertFalse(ownMemberRow("Nico", null, "g-1").sharing)
        assertFalse(ownMemberRow("Nico", status("g-2"), "g-1").sharing)
    }

    @Test
    fun ownRowSaysHeldAndWaiting() {
        assertEquals(ShareLiveState.HELD_BACK, ownMemberRow("Nico", status("g-1", zone = true), "g-1").ownState)
        assertEquals(ShareLiveState.WAITING, ownMemberRow("Nico", status("g-1", offline = true), "g-1").ownState)
    }
}
