package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.social.SocialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #892: pictures received from group members are kept on the phone between connections. */
class GroupPictureStoreTest {
    private fun jpeg(fill: Int) = RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { (it * fill).toByte() })!!
    private fun got(rider: String, seq: Long, p: RiderPicture?) = ReceivedPicture(rider, seq, 1_000, p)

    private val NOW = 1_000L
    private val files = mutableMapOf<String, String>()
    private val store = GroupPictureStore({ files[it] }, { id, text -> if (text == null) files.remove(id) else files[id] = text }, { held -> files.keys.retainAll(held) })

    private fun GroupPictureStore.allowSave(id: String) = allow(id)

    private suspend fun reopen(group: String) = store.load(group, 1_000).fold(PictureCache()) { c, r -> c.with(r) }

    @Test fun picturesComeBackAfterAClose() = runTest {
        val a = jpeg(1)
        store.allowSave("g1"); store.save("g1", listOf(got("k1", 1, a)), NOW)
        assertEquals(mapOf("k1" to a), reopen("g1").pictures)
        assertTrue(reopen("other").pictures.isEmpty(), "per group")
    }

    @Test fun aNewerSequenceReplacesTheKeptPicture() = runTest {
        val a = jpeg(1)
        val b = jpeg(2)
        store.allowSave("g1"); store.save("g1", listOf(got("k1", 1, a)), NOW)
        assertEquals(mapOf("k1" to b), reopen("g1").with(got("k1", 2, b)).pictures)
        assertEquals(mapOf("k1" to a), reopen("g1").with(got("k1", 1, b)).pictures, "an old one does not")
    }

    @Test fun aRemovalReplacesTheKeptPictureAndKeepsItFromComingBack() = runTest {
        val a = jpeg(1)
        store.allowSave("g1"); store.save("g1", listOf(got("k1", 1, a)), NOW)
        val removed = reopen("g1").with(got("k1", 2, null))
        assertTrue(removed.pictures.isEmpty())
        store.allowSave("g1"); store.save("g1", removed.all(), NOW)
        val again = reopen("g1")
        assertTrue(again.pictures.isEmpty())
        assertTrue(again.with(got("k1", 1, a)).pictures.isEmpty(), "the removal is kept with its sequence")
    }

    @Test fun leavingTheGroupClearsIt() = runTest {
        var saved: String? = null
        val groups = RideGroups(SocialStore({ saved }, { saved = it }), { 1L })
        val made = groups.create("Barletta", "Gory")
        store.allowSave(made.groupId); store.save(made.groupId, listOf(got("k1", 1, jpeg(1))), NOW)
        store.allowSave("kept"); store.save("kept", listOf(got("k2", 1, jpeg(2))), NOW)
        groups.leaveGroup(made.groupId)
        // Nothing goes at the moment of leaving (an Undo may follow); the next prune drops it.
        assertTrue(files.containsKey(made.groupId))
        store.retain(groups.all().mapTo(HashSet()) { it.groupId } + "kept")
        assertNull(files[made.groupId])
        assertTrue(files.containsKey("kept"))
    }

    @Test fun anUndoOfLeavingKeepsThePicturesAndTheSaves() = runTest {
        var saved: String? = null
        val groups = RideGroups(SocialStore({ saved }, { saved = it }), { 1L })
        val made = groups.create("Barletta", "Gory")
        store.allow(made.groupId)
        store.save(made.groupId, listOf(got("k1", 1, jpeg(1))), NOW)
        val left = groups.leaveGroups(setOf(made.groupId))!!
        groups.restore(left)
        store.retain(groups.all().mapTo(HashSet()) { it.groupId })
        assertTrue(files.containsKey(made.groupId))
        store.save(made.groupId, listOf(got("k2", 1, jpeg(2))), NOW)
        assertEquals(setOf("k1", "k2"), store.load(made.groupId, NOW).map { it.rider }.toSet())
    }

    @Test fun aLoadWaitsForTheSaveOfTheConnectionThatJustClosed() = runTest {
        store.allow("g1")
        store.saveLater(this, "g1", listOf(got("k1", 1, jpeg(1))), NOW)
        // The save runs on a real thread: wait for it on the real clock, not on runTest's virtual one (which would skip the 5 s wait at once).
        assertEquals(listOf("k1"), withContext(Dispatchers.Default) { store.load("g1", NOW) }.map { it.rider })
    }

    @Test fun savingDropsEntriesOlderThanTheLimitFromTheFile() = runTest {
        store.allow("g1")
        store.save("g1", listOf(got("stale", 1, jpeg(1))), NOW)
        val later = NOW + GroupPictureStore.MAX_AGE_SECONDS + 1
        store.save("g1", listOf(got("fresh", 1, jpeg(2)).copy(sentAt = later)), later)
        assertEquals(listOf("fresh"), store.load("g1", NOW).map { it.rider })
    }

    @Test fun brokenTextIsIgnored() = runTest {
        files["g1"] = "{not json"
        assertTrue(store.load("g1", 1_000).isEmpty())
    }

    @Test fun oldKeptPicturesAreDroppedOnLoad() = runTest {
        store.allowSave("g1")
        store.save("g1", listOf(got("fresh", 1, jpeg(1)).copy(sentAt = 1_000_000), got("stale", 1, jpeg(2)).copy(sentAt = 1_000)), NOW)
        val now = 1_000 + GroupPictureStore.MAX_AGE_SECONDS + 1
        assertEquals(setOf("fresh"), store.load("g1", now).map { it.rider }.toSet())
    }

    @Test fun aSaveAfterLeavingOrWipingNeverBringsTheFileBack() = runTest {
        store.allowSave("g1")
        store.retain(emptySet())
        store.save("g1", listOf(got("k1", 1, jpeg(1))), NOW)
        assertNull(files["g1"])
        store.allowSave("g2")
        store.save("g2", listOf(got("k1", 1, jpeg(1))), NOW)
        assertTrue(files.containsKey("g2"))
        store.forgetAll()
        store.save("g2", listOf(got("k1", 2, jpeg(1))), NOW)
        assertEquals(1, store.load("g2", 1_000).single().sequence.toInt())
    }

    @Test fun twoConnectionsOfOneGroupLoseNeitherPicture() = runTest {
        store.allow("g1")
        val a = jpeg(1)
        val b = jpeg(2)
        // Two instances, each knowing only its own picture, and an older snapshot arriving last.
        listOf(
            async { store.save("g1", listOf(got("k1", 5, a)), NOW) },
            async { store.save("g1", listOf(got("k2", 1, b)), NOW) },
            async { store.save("g1", listOf(got("k1", 4, b)), NOW) },
        ).awaitAll()
        assertEquals(mapOf("k1" to a, "k2" to b), reopen("g1").pictures)
    }
}
