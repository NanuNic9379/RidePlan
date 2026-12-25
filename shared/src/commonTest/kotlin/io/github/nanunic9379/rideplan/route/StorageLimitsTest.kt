package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StorageLimitsTest {
    private val plenty = 5_000_000_000L

    private class IoError(message: String?, cause: Throwable? = null) : Exception(message, cause)

    private class Looped(message: String) : Exception(message) {
        var next: Throwable? = null
        override val cause: Throwable? get() = next
    }

    @Test
    fun enospcIsNoSpaceEvenWithFreeSpaceLeft() {
        // Android reserves part of the storage: the write fails while some space still shows free.
        val e = IoError("write failed: ENOSPC (No space left on device)")
        assertTrue(StorageFull.isNoSpace(e, plenty))
        assertEquals(RouteError.NO_SPACE, StorageFull.downloadError(e, plenty))
    }

    @Test
    fun foundInTheCauses() {
        val errno = IoError("write failed: ENOSPC (No space left on device)")
        val wrapped = IoError("copy", IoError(null, errno))
        assertTrue(StorageFull.isNoSpace(wrapped, plenty))
    }

    @Test
    fun quotaAndPlainMessage() {
        assertTrue(StorageFull.isNoSpace(IoError("No space left on device"), plenty))
        assertTrue(StorageFull.isNoSpace(IoError("open failed: EDQUOT (Disk quota exceeded)"), plenty))
    }

    @Test
    fun nearlyFullStorageIsNoSpaceWhateverTheMessage() {
        val e = IoError("open failed: ENOENT (No such file or directory)")
        assertTrue(StorageFull.isNoSpace(e, StorageFull.MIN_FREE_BYTES - 1))
        assertFalse(StorageFull.isNoSpace(e, StorageFull.MIN_FREE_BYTES))
    }

    @Test
    fun networkErrorsStayNetwork() {
        val e = IoError("Connection reset")
        assertEquals(RouteError.NETWORK, StorageFull.downloadError(e, plenty))
        assertEquals(RouteError.NETWORK, StorageFull.downloadError(IoError(null), plenty))
    }

    @Test
    fun unknownFreeSpaceDoesNotCount() {
        assertFalse(StorageFull.isNoSpace(IoError("timeout"), -1))
    }

    @Test
    fun cyclicCausesEnd() {
        val a = Looped("a")
        a.next = IoError("b", a)
        assertFalse(StorageFull.isNoSpace(a, plenty))
        assertFalse(StorageFull.isNoSpace(Looped("self").also { it.next = it }, plenty))
    }

    @Test
    fun cacheOnAThreeGigabytePhone() {
        val bytes = RoutingMemory.cacheBytes(3L * 1024 * RoutingMemory.MB, lowRam = false).toLong()
        assertEquals(128 * RoutingMemory.MB, bytes)
        // Far below Valhalla's default of 1 GB.
        assertTrue(bytes < 1_000_000_000L / 4)
    }

    @Test
    fun cacheIsBounded() {
        assertEquals(RoutingMemory.MAX_CACHE_BYTES, RoutingMemory.cacheBytes(16L * 1024 * RoutingMemory.MB, lowRam = false).toLong())
        assertEquals(RoutingMemory.MIN_CACHE_BYTES, RoutingMemory.cacheBytes(1024 * RoutingMemory.MB, lowRam = false).toLong())
    }

    @Test
    fun lowRamOrUnknownGetsTheMinimum() {
        assertEquals(RoutingMemory.MIN_CACHE_BYTES, RoutingMemory.cacheBytes(8L * 1024 * RoutingMemory.MB, lowRam = true).toLong())
        assertEquals(RoutingMemory.MIN_CACHE_BYTES, RoutingMemory.cacheBytes(0, lowRam = false).toLong())
    }

    @Test
    fun refuses_up_front_when_the_data_does_not_fit() {
        val need = 500_000_000L
        assertFalse(StorageFull.hasRoom(need + StorageFull.HEADROOM_BYTES - 1, need))
        assertTrue(StorageFull.hasRoom(need + StorageFull.HEADROOM_BYTES, need))
        assertFalse(StorageFull.hasRoom(0, need))
    }

    @Test
    fun an_unknown_free_space_is_not_refused() {
        assertTrue(StorageFull.hasRoom(-1, 5_000_000_000L))
    }

    @Test
    fun noSpaceNumbersRoundTrip() {
        val detail = StorageFull.noSpaceDetail(2_100_000_000L, 1_500_000_000L)
        assertEquals(2_100_000_000L to 1_500_000_000L, StorageFull.numbersOf(detail))
        assertEquals(null, StorageFull.numbersOf("IOException"))
        assertEquals(null, StorageFull.numbersOf(null))
        assertEquals(null, StorageFull.noSpaceDetail(1_000L, -1L))
    }
}
