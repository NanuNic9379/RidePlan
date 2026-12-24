package io.github.nanunic9379.rideplan.profile

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfilePersistenceTest {
    private val dir: File = Files.createTempDirectory("profile-test").toFile()

    @AfterTest
    fun clean() { dir.deleteRecursively() }

    private fun open(executor: ((() -> Unit) -> Unit)? = null): ProfileStore {
        val files = ProfileFiles(dir)
        return ProfileStore(
            read = files::read,
            write = files::write,
            backup = { files.setAside(it) },
            now = { 5L },
            fallbacks = files::fallbacks,
            executor = executor,
        )
    }

    private fun addBike(store: ProfileStore, id: String) =
        store.update { it.copy(bikes = it.bikes + Bike(id = id, name = id)) }

    @Test
    fun aFirstLaunchIsNotARecovery() {
        assertNull(open().recovery)
    }

    @Test
    fun anEmptyFileRestoresTheLastGoodCopy() {
        val store = open()
        addBike(store, "one")
        addBike(store, "two")
        File(dir, "profile.json").writeText("")

        val again = open()
        assertEquals(ProfileRecovery.RESTORED_FROM_COPY, again.recovery)
        assertTrue(again.data.bikes.isNotEmpty(), "the copy is used, not a fresh profile")
        // And the file is whole again for the next start.
        assertNull(open().recovery)
    }

    @Test
    fun aCorruptFileIsSetAsideAndTheBackupIsUsed() {
        val store = open()
        addBike(store, "one")
        addBike(store, "two")
        File(dir, "profile.json").writeText("{ this is not json")

        val again = open()
        assertEquals(ProfileRecovery.RESTORED_FROM_COPY, again.recovery)
        assertEquals(listOf("one"), again.data.bikes.map { it.id })
        val aside = ProfileFiles(dir).rovinato().single()
        assertEquals("{ this is not json", aside.readText())
    }

    @Test
    fun withNoCopyAtAllAFreshProfileStartsAndTheBadFileStaysAside() {
        File(dir, "profile.json").writeText("garbage")
        val store = open()
        assertEquals(ProfileRecovery.STARTED_FRESH, store.recovery)
        assertEquals("garbage", ProfileFiles(dir).rovinato().single().readText())
    }

    @Test
    fun aFailedReplaceNeverDeletesTheOriginal() {
        val file = DurableFile(File(dir, "x.json"), keepBackup = true)
        file.write("good")
        // A directory where the new file should go makes the write fail before the move.
        File(dir, "x.json.new").delete()
        File(dir, "x.json.new").mkdir()
        check(runCatching { file.write("newer") }.isFailure)
        assertEquals("good", file.readText())
    }

    @Test
    fun wipeLeavesNoOldCopyOnTheDisk() {
        val files = ProfileFiles(dir)
        val store = ProfileStore(
            read = files::read, write = files::write, backup = { files.setAside(it) }, now = { 5L },
            fallbacks = files::fallbacks, afterWipe = files::deleteCopies,
        )
        addBike(store, "secret-bike")
        addBike(store, "other")
        files.setAside("damaged secret-bike", time = 1)
        File(dir, "profile.json.new").writeText("secret-bike")
        assertTrue(File(dir, "profile.json.bak").exists())
        store.wipe()
        assertTrue(File(dir, "profile.json.bak").exists().not())
        assertTrue(File(dir, "profile.json.new").exists().not())
        assertTrue(files.rovinato().isEmpty())
        val left = dir.listFiles().orEmpty().map { it.name }
        assertEquals(listOf("profile.json"), left)
        assertTrue(!File(dir, "profile.json").readText().contains("secret-bike"))
    }

    @Test
    fun wipeWithAFailingWriteCleansUpAfterTheNextGoodWrite() {
        val files = ProfileFiles(dir)
        var failing = false
        val store = ProfileStore(
            read = files::read, write = { if (failing) error("disk full") else files.write(it) },
            backup = { files.setAside(it) }, now = { 5L }, fallbacks = files::fallbacks, afterWipe = files::deleteCopies,
            executor = { it() },
        )
        addBike(store, "secret-bike")
        addBike(store, "other")
        files.setAside("damaged secret-bike", time = 1)
        failing = true
        store.wipe()
        assertTrue(store.writeFailed)
        failing = false
        store.flush()
        assertTrue(!store.writeFailed)
        assertEquals(listOf("profile.json"), dir.listFiles().orEmpty().map { it.name })
        assertTrue(!File(dir, "profile.json").readText().contains("secret-bike"))
    }

    @Test
    fun anInterruptedWipeIsFinishedAtTheNextStart() {
        val files = ProfileFiles(dir)
        var extras = 0
        fun open2() = ProfileStore(
            read = files::read, write = files::write, backup = { files.setAside(it) }, now = { 5L },
            fallbacks = files::fallbacks, afterWipe = files::deleteCopies,
            wipePending = files::wipePending, markWipe = files::markWipe, wipeExtras = { extras++ },
            extrasMarked = files::extrasPending, markExtras = files::markExtras,
        )
        val first = open2()
        addBike(first, "secret-bike")
        addBike(first, "other")
        files.setAside("damaged secret-bike", time = 1)
        // The process died after the marker, before the wiped profile reached the disk.
        files.markWipe(true)
        val second = open2()
        assertTrue(second.data.bikes.none { it.id == "secret-bike" })
        assertTrue(!File(dir, "profile.json").readText().contains("secret-bike"))
        // The store ran the extras by itself when it was opened (no executor here: on this thread), and both markers are gone.
        assertEquals(1, extras)
        assertTrue(!files.wipePending())
        assertTrue(!files.extrasPending())
        second.finishInterruptedWipe()
        assertEquals(1, extras)
        assertEquals(listOf("profile.json"), dir.listFiles().orEmpty().map { it.name })
    }

    @Test
    fun theExtrasRunInTheWipeButNotInTheDeferredCleanup() {
        val files = ProfileFiles(dir)
        var failing = false
        var extras = 0
        val store = ProfileStore(
            read = files::read, write = { if (failing) error("disk full") else files.write(it) },
            now = { 5L }, afterWipe = files::deleteCopies, wipeExtras = { extras++ },
            wipePending = files::wipePending, markWipe = files::markWipe, executor = { it() },
            extrasMarked = files::extrasPending, markExtras = files::markExtras,
        )
        addBike(store, "x")
        failing = true
        store.wipe()
        assertEquals(1, extras)
        assertTrue(files.wipePending())
        failing = false
        store.flush()
        // The rider may have started again by now: the deferred cleanup must not run the extras a second time.
        assertEquals(1, extras)
        assertTrue(!files.wipePending())
    }

    @Test
    fun aFailedExtrasStepKeepsTheMarkerAndTheNextStartRunsIt() {
        val files = ProfileFiles(dir)
        var fail = true
        var extras = 0
        fun open() = ProfileStore(
            read = files::read, write = files::write, now = { 5L }, afterWipe = files::deleteCopies,
            wipeExtras = { extras++; if (fail) error("keystore") },
            wipePending = files::wipePending, markWipe = files::markWipe,
            extrasMarked = files::extrasPending, markExtras = files::markExtras,
        )
        val first = open()
        first.wipe()
        // The profile part is done, the extras are not: their marker alone stays.
        assertTrue(!files.wipePending())
        assertTrue(files.extrasPending())
        fail = false
        val second = open()
        assertEquals(2, extras)
        assertTrue(!files.extrasPending())
        second.finishInterruptedWipe()
        assertEquals(2, extras)
    }

    @Test
    fun theExtrasOfAWipeRunOffTheCallerAndANewerWipeSupersedesAnOlderOne() {
        val files = ProfileFiles(dir)
        val queue = ArrayDeque<() -> Unit>()
        var extras = 0
        val store = ProfileStore(
            read = files::read, write = files::write, now = { 5L }, afterWipe = files::deleteCopies,
            wipeExtras = { extras++ }, executor = { queue.addLast(it) },
            extrasMarked = files::extrasPending, markExtras = files::markExtras,
        )
        store.wipe()
        store.wipe()
        // Nothing ran on the caller's thread; the marker waits for the extras.
        assertEquals(0, extras)
        assertTrue(files.extrasPending())
        while (queue.isNotEmpty()) queue.removeFirst()()
        // The first wipe's task found a newer wipe and did nothing: one run, then the marker is gone.
        assertEquals(1, extras)
        assertTrue(!files.extrasPending())
    }

    @Test
    fun anExtrasMarkerAloneIsEnoughToRunThemAtTheNextStart() {
        val files = ProfileFiles(dir)
        var extras = 0
        files.markExtras(true)
        ProfileStore(
            read = files::read, write = files::write, now = { 5L }, wipeExtras = { extras++ },
            extrasMarked = files::extrasPending, markExtras = files::markExtras,
        )
        assertEquals(1, extras)
        assertTrue(!files.extrasPending())
    }

    @Test
    fun anOlderExtrasRunFinishingAfterANewerWipeLeavesTheNewerOnesMarker() {
        val files = ProfileFiles(dir)
        val queue = ArrayDeque<() -> Unit>()
        var extras = 0
        lateinit var store: ProfileStore
        store = ProfileStore(
            read = files::read, write = files::write, now = { 5L }, afterWipe = files::deleteCopies,
            // The first run is still going when the rider wipes again.
            wipeExtras = { extras++; if (extras == 1) store.wipe() },
            executor = { queue.addLast(it) },
            extrasMarked = files::extrasPending, markExtras = files::markExtras,
        )
        store.wipe()
        // The queue holds profile writes before the extras task.
        while (extras == 0) queue.removeFirst()()
        assertEquals(1, extras)
        assertTrue(files.extrasPending())
        while (queue.isNotEmpty()) queue.removeFirst()()
        assertEquals(2, extras)
        assertTrue(!files.extrasPending())
    }

    @Test
    fun anInterruptedWipeMarksTheExtrasBeforeItClearsTheProfileMarker() {
        val files = ProfileFiles(dir)
        val events = mutableListOf<String>()
        files.markWipe(true)
        ProfileStore(
            read = files::read, write = files::write, now = { 5L }, afterWipe = files::deleteCopies,
            wipePending = files::wipePending,
            markWipe = { events += "profile:$it"; files.markWipe(it) },
            extrasMarked = files::extrasPending,
            markExtras = { events += "extras:$it"; files.markExtras(it) },
        )
        assertTrue(events.indexOf("extras:true") in 0 until events.indexOf("profile:false"))
    }

    @Test
    fun theExtrasRunOutsideTheIoLock() {
        val files = ProfileFiles(dir)
        val flushed = java.util.concurrent.atomic.AtomicBoolean(false)
        lateinit var store: ProfileStore
        store = ProfileStore(
            read = files::read, write = files::write, now = { 5L },
            // A flush from another thread (the main thread in onStop) must not wait for the extras.
            wipeExtras = { val t = thread { store.flush(); flushed.set(true) }; t.join(5000) },
            extrasMarked = files::extrasPending, markExtras = files::markExtras,
        )
        store.wipe()
        assertTrue(flushed.get())
    }
    @Test
    fun aCompletedWipeLeavesNoMarker() {
        val files = ProfileFiles(dir)
        val store = ProfileStore(
            read = files::read, write = files::write, now = { 5L }, afterWipe = files::deleteCopies,
            wipePending = files::wipePending, markWipe = files::markWipe,
        )
        addBike(store, "x")
        store.wipe()
        assertEquals(listOf("profile.json"), dir.listFiles().orEmpty().map { it.name })
    }

    @Test
    fun onlyTheThreeNewestRovinatoFilesAreKept() {
        val files = ProfileFiles(dir)
        (1L..6L).forEach { files.setAside("bad $it", time = 1000 + it) }
        val kept = files.rovinato().map { it.readText() }.sorted()
        assertEquals(listOf("bad 4", "bad 5", "bad 6"), kept)
    }

    @Test
    fun twoThreadsUpdatingDoNotLoseWrites() {
        val writer = Executors.newSingleThreadExecutor()
        val store = open { task -> writer.execute(task) }
        val start = CountDownLatch(1)
        val workers = listOf("a", "b").map { tag ->
            thread {
                start.await()
                repeat(100) { addBike(store, "$tag$it") }
            }
        }
        start.countDown()
        workers.forEach { it.join() }
        store.flush()
        writer.shutdown()
        assertEquals(200, store.data.bikes.size)
        // What is on disk is the last state, not an older one.
        assertEquals(200, open().data.bikes.size)
    }
}
