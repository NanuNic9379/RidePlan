package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.social.LiveRelay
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
    internal class Relays : RelayTransport {
        private val lock = Any()
        private val conns = mutableListOf<Conn>()

        /** The kind of every event forwarded so far. */
        val forwarded = java.util.concurrent.CopyOnWriteArrayList<Int>()

        inner class Conn(val url: String, val listener: RelayListener) : RelaySocket {
            val subs = mutableMapOf<String, JsonObject>()
            @Volatile var dead = false
            override fun send(text: String): Boolean {
                if (dead) return false
                val out = mutableListOf<Pair<RelayListener, String>>()
                var kind: Int? = null
                synchronized(lock) {
                    val a = Json.parseToJsonElement(text).jsonArray
                    when (a[0].jsonPrimitive.content) {
                        "EVENT" -> {
                            val e = NostrEvent.from(a[1])!!
                            kind = e.kind
                            conns.filter { it.url == url }.forEach { c ->
                                c.subs.filterValues { matches(it, e) }.keys.forEach { s -> out += c.listener to """["EVENT","$s",${e.toJson()}]""" }
                            }
                        }
                        "REQ" -> subs[a[1].jsonPrimitive.content] = a[2] as JsonObject
                        "CLOSE" -> subs.remove(a[1].jsonPrimitive.content)
                    }
                }
                out.forEach { (l, m) -> l.onMessage(m) }
                kind?.let { forwarded += it }
                return true
            }
            override fun close() { synchronized(lock) { conns.remove(this) } }
        }

        /** Every socket opened so far goes dead: it takes no message and delivers none, and never says it closed (a half-open connection). */
        fun breakSockets() = synchronized(lock) { conns.forEach { it.dead = true }; conns.clear() }

        /** A relay that silently stops forwarding on the subscriptions it holds, as a real one may after a long time. */
        fun forgetSubscriptions() = synchronized(lock) { conns.forEach { it.subs.clear() } }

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
    private inner class Phone(val nickname: String, val skewSeconds: Long = 0, refreshMs: Long = LiveRelay.REFRESH_MS) {
        var saved: String? = null
        val groups = RideGroups(SocialStore({ saved }, { saved = it }), { 1L })
        /** Ids of the groups this phone opened a connection for, one entry per connection. */
        val opened = java.util.Collections.synchronizedList(mutableListOf<String>())
        val ownKeys = OwnKeys()
        val hub = LiveShareHub(
            relays, scope, sendContext = Dispatchers.Default, ownKeys = ownKeys,
            open = { group, urls, t, sc ->
                opened += group.id
                LivePositions(group.secret, group.nickname, urls, t, sc, clock = { System.currentTimeMillis() / 1000 + skewSeconds }, relayRefreshMs = refreshMs, keyStore = ownKeys, slot = group.id)
            },
        ).apply {
            source = LiveShareSource(
                groupFor = { id -> groups.resolve(id) },
                relays = { listOf("wss://one.example.org", "wss://two.example.org") },
                zones = { emptyList() },
            )
        }
        var fix = Fix(LatLon(41.3, 16.3), 0, speedMps = 40.0, bearing = 0.0)

        /** The nicknames this phone hears in [groupId], as its group page does. */
        fun listen(groupId: String): Channel<List<FriendPosition>> {
            val ch = Channel<List<FriendPosition>>(Channel.UNLIMITED)
            scope.launch(start = CoroutineStart.UNDISPATCHED) { hub.positionsOf(groupId).collect { ch.send(it) } }
            return ch
        }

        fun share(groupId: String) = hub.startRoomSharing(groupId, "x", 3_600_000L, SharePrecision.EXACT)

        suspend fun sendUntilHeard(by: Channel<List<FriendPosition>>, who: String, timeoutMs: Long = 20_000) {
            withTimeout(timeoutMs) {
                while (true) {
                    // The position changes each time: a rider who stands still is rightly sent only now and then.
                    fix = fix.copy(point = LatLon(fix.point.lat + 0.0005, fix.point.lon), timeMs = System.currentTimeMillis())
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
    fun aRelayThatSilentlyForgetsTheSubscriptionIsAskedAgain() = runBlocking {
        val gory = Phone("Gory", refreshMs = 300)
        val nico = Phone("Nico", refreshMs = 300)
        val made = gory.groups.create("Barletta", "Gory")
        val joined = nico.groups.joinStandalone(made.groupKey, "Barletta", "Nico")
        val nicoHears = nico.listen(joined.groupId)
        gory.share(made.groupId)
        delay(500)
        gory.sendUntilHeard(nicoHears, "Gory")
        relays.forgetSubscriptions()
        while (nicoHears.tryReceive().getOrNull() != null) { /* drain */ }
        // Without asking again nothing more would ever arrive.
        gory.sendUntilHeard(nicoHears, "Gory")
    }

    @Test
    fun aDeadSocketThatNeverSaidItClosedIsReplaced() = runBlocking {
        val gory = Phone("Gory", refreshMs = 300)
        val nico = Phone("Nico", refreshMs = 300)
        val made = gory.groups.create("Barletta", "Gory")
        val joined = nico.groups.joinStandalone(made.groupKey, "Barletta", "Nico")
        val nicoHears = nico.listen(joined.groupId)
        gory.share(made.groupId)
        delay(500)
        gory.sendUntilHeard(nicoHears, "Gory")
        relays.breakSockets()
        while (nicoHears.tryReceive().getOrNull() != null) { /* drain */ }
        gory.sendUntilHeard(nicoHears, "Gory", timeoutMs = 30_000)
    }

    @Test
    fun aPhoneThreeMinutesFastIsStillHeard() = runBlocking {
        val gory = Phone("Gory", skewSeconds = 180)
        val nico = Phone("Nico")
        val made = gory.groups.create("Barletta", "Gory")
        val joined = nico.groups.joinStandalone(made.groupKey, "Barletta", "Nico")
        val nicoHears = nico.listen(joined.groupId)
        val goryHears = gory.listen(made.groupId)
        gory.share(made.groupId)
        nico.share(joined.groupId)
        delay(500)
        gory.sendUntilHeard(nicoHears, "Gory")
        nico.sendUntilHeard(goryHears, "Nico")
    }

    @Test
    fun aListenerOpenedBeforeTheGroupsAreReadStartsHearingWhenTheyAre() = runBlocking {
        val gory = Phone("Gory")
        val nico = Phone("Nico")
        val made = gory.groups.create("Barletta", "Gory")
        val joined = nico.groups.joinStandalone(made.groupKey, "Barletta", "Nico")
        val source = nico.hub.source
        nico.hub.source = null
        // The map listens from the start, before the stores are open: the listener must not end for good.
        val nicoHears = nico.listen(joined.groupId)
        delay(300)
        nico.hub.source = source
        gory.share(made.groupId)
        gory.sendUntilHeard(nicoHears, "Gory", timeoutMs = 30_000)
    }

    @Test
    fun aMemberOnTheOldLinkHearsTheRenewalAndNothingElse() = runBlocking {
        val gory = Phone("Gory")
        val nico = Phone("Nico")
        val made = gory.groups.create("Barletta", "Gory")
        val joined = nico.groups.joinStandalone(made.groupKey, "Barletta", "Nico")
        val renewedFlag = Channel<Boolean>(Channel.UNLIMITED)
        // The group page listens to the positions too, and only then does the connection read anything.
        val nicoHears = nico.listen(joined.groupId)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { nico.hub.renewedOf(joined.groupId).collect { renewedFlag.send(it) } }
        val goryHears = gory.listen(made.groupId)
        delay(300)
        // The organiser renews the link: the notice goes out on the old key, then the new key replaces it.
        val old = gory.groups.byId(made.groupId)!!
        val announce = scope.launch { gory.hub.announceRenewal(old) }
        delay(100)
        gory.groups.renewGroup(made.groupId)
        announce.join()
        withTimeout(10_000) { while (renewedFlag.receive() != true) { /* wait */ } }
        // The member still on the old link never reaches the organiser, who listens on the new one: that is what the page now says.
        assertTrue(nico.share(joined.groupId))
        delay(1_500)
        assertTrue(goryHears.tryReceive().getOrNull().isNullOrEmpty())
        assertTrue(nicoHears.tryReceive().getOrNull().isNullOrEmpty())
    }

    /** #864: sharing with one group must not blind the map to that group, nor show the rider as a member of it. */
    @Test
    fun sharingWithAGroupKeepsItsMembersOnTheMapAndNotTheRiderThemself() = runBlocking {
        val a = Phone("Claude")
        val b = Phone("Gory")
        val g1 = a.groups.create("LogTest", "Claude")
        val g2 = a.groups.create("Barletta", "Claude")
        val bg1 = b.groups.joinStandalone(g1.groupKey, "LogTest", "Gory")
        val bg2 = b.groups.joinStandalone(g2.groupKey, "Barletta", "Gory")
        // The map listens to every group, the group pages listen to the same ones again.
        val mapG1 = a.listen(g1.groupId)
        val mapG2 = a.listen(g2.groupId)
        val pageG1 = a.listen(g1.groupId)
        val pageG2 = a.listen(g2.groupId)
        val bHearsG1 = b.listen(bg1.groupId)
        val bHearsG2 = b.listen(bg2.groupId)
        val seenByA = java.util.Collections.synchronizedList(mutableListOf<FriendPosition>())
        val seenByB = java.util.Collections.synchronizedList(mutableListOf<FriendPosition>())
        for (ch in listOf(mapG1, mapG2, pageG1, pageG2)) scope.launch { for (l in ch) seenByA += l }
        for (ch in listOf(bHearsG1)) scope.launch { for (l in ch) seenByB += l }
        delay(300)
        for (target in listOf(g1.groupId, g2.groupId, g1.groupId)) {
            assertTrue(a.share(target))
            delay(300)
            a.fix = a.fix.copy(point = LatLon(a.fix.point.lat + 0.001, a.fix.point.lon), timeMs = System.currentTimeMillis())
            a.hub.onFix(a.fix)
            delay(300)
        }
        // B shares in each group; A, sharing with G1 right now, must hear B in both.
        assertTrue(b.share(bg1.groupId))
        withTimeout(20_000) {
            while (seenByA.none { it.nickname == "Gory" }) {
                for (p in listOf(a, b)) {
                    p.fix = p.fix.copy(point = LatLon(p.fix.point.lat + 0.0005, p.fix.point.lon), timeMs = System.currentTimeMillis())
                    p.hub.onFix(p.fix)
                }
                delay(150)
            }
        }
        assertTrue(seenByA.none { it.nickname == "Claude" }, "A heard itself: $seenByA")
        // B counts one rider from A: the sharing in G1 used one throwaway key the whole time it was open.
        delay(500)
        assertEquals(listOf(g1.id, g2.id).sorted(), a.opened.sorted(), "one connection per group on A")
        val riders = seenByB.filter { it.nickname == "Claude" }.map { it.id }.distinct()
        assertEquals(1, riders.size, "B saw A as ${riders.size} riders: $riders")
    }

    /** #864: stopping and sharing again, with nobody listening in between, must not make the others count a second rider. */
    @Test
    fun sharingAgainWithTheSameGroupIsTheSameRiderForTheOthers() = runBlocking {
        val a = Phone("Claude")
        val b = Phone("Gory")
        val g1 = a.groups.create("LogTest", "Claude")
        val g2 = a.groups.create("Barletta", "Claude")
        val bg1 = b.groups.joinStandalone(g1.groupKey, "LogTest", "Gory")
        val seenByB = java.util.Collections.synchronizedList(mutableListOf<FriendPosition>())
        val bHears = b.listen(bg1.groupId)
        scope.launch { for (l in bHears) seenByB += l }
        delay(300)
        for (target in listOf(g1.groupId, g2.groupId, g1.groupId)) {
            assertTrue(a.share(target))
            delay(300)
            if (target == g1.groupId) {
                val before = seenByB.size
                withTimeout(10_000) {
                    while (seenByB.size == before) {
                        a.fix = a.fix.copy(point = LatLon(a.fix.point.lat + 0.0005, a.fix.point.lon), timeMs = System.currentTimeMillis())
                        a.hub.onFix(a.fix)
                        delay(150)
                    }
                }
            }
        }
        val riders = seenByB.filter { it.nickname == "Claude" }.map { it.id }.distinct()
        assertEquals(1, riders.size, "B saw A as ${riders.size} riders: $riders")
    }

    /** #864: a position signed by any key of this phone is dropped by every connection of it, not only by the one that sent it. */
    @Test
    fun aPhoneNeverHearsItsOwnKeysOnAnotherConnection() = runBlocking {
        val a = Phone("Claude")
        val g1 = a.groups.create("LogTest", "Claude")
        val urls = listOf("wss://one.example.org")
        val sender = LivePositions(g1.secret, "Claude", urls, relays, scope, keyStore = a.ownKeys, slot = g1.id)
        val listener = LivePositions(g1.secret, "Claude", urls, relays, scope)
        listener.ownKeys = a.ownKeys
        val other = LivePositions(g1.secret, "Gory", urls, relays, scope)
        val heard = java.util.Collections.synchronizedList(mutableListOf<String>())
        scope.launch(start = CoroutineStart.UNDISPATCHED) { listener.received.collect { heard += it.nickname } }
        withTimeout(10_000) { while (listener.relayCollectors.value == 0 || listener.connected.value.isEmpty() || sender.connected.value.isEmpty() || other.connected.value.isEmpty()) delay(50) }
        withTimeout(10_000) {
            while ("Gory" !in heard) {
                sender.send(LiveFix(41.3, 16.3))
                other.send(LiveFix(41.4, 16.4))
                delay(150)
            }
        }
        assertFalse("Claude" in heard, "heard itself: $heard")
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
