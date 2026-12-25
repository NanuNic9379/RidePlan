package io.github.nanunic9379.rideplan.route

/**
 * A full phone while road data is unpacked (#111). The write fails with `ENOSPC` ("No space left
 * on device"), or `EDQUOT` on a storage quota, wrapped in an IOException: that failure must reach
 * the rider as "not enough space", never as a network error or a crash.
 */
object StorageFull {
    /** Under this much free space a failed write is taken as a full phone, whatever it says. */
    const val MIN_FREE_BYTES = 50_000_000L

    private val MARKERS = listOf("ENOSPC", "No space left on device", "EDQUOT", "Disk quota exceeded")

    /** Free space kept besides the data itself, for the unpacked copy and the app's own files. */
    const val HEADROOM_BYTES = 200_000_000L

    /**
     * True when [freeBytes] holds [expectedBytes] of data plus [HEADROOM_BYTES]. A negative
     * [freeBytes] means the phone did not say: then nothing is refused up front.
     */
    fun hasRoom(freeBytes: Long, expectedBytes: Long): Boolean =
        freeBytes < 0 || freeBytes >= expectedBytes + HEADROOM_BYTES

    /** The detail of a NO_SPACE [RouteException] that knows the numbers (#951). */
    fun noSpaceDetail(neededBytes: Long, freeBytes: Long): String? =
        if (neededBytes > 0 && freeBytes >= 0) "need=$neededBytes free=$freeBytes" else null

    /** (needed, free) bytes read back from [noSpaceDetail]; null when the detail has no numbers. */
    fun numbersOf(detail: String?): Pair<Long, Long>? {
        val match = Regex("^need=(\\d+) free=(\\d+)$").find(detail.orEmpty()) ?: return null
        val needed = match.groupValues[1].toLongOrNull() ?: return null
        val free = match.groupValues[2].toLongOrNull() ?: return null
        return needed to free
    }

    /** How deep the chain of causes is followed; a cycle or a very long chain stops there. */
    private const val MAX_CAUSES = 8

    /** True when [error], or one of its causes, says the storage is full, or [freeBytes] is nearly nothing. */
    fun isNoSpace(error: Throwable, freeBytes: Long): Boolean {
        if (freeBytes in 0 until MIN_FREE_BYTES) return true
        var e: Throwable? = error
        var depth = 0
        while (e != null && depth < MAX_CAUSES) {
            val message = e.message.orEmpty()
            if (MARKERS.any { message.contains(it, ignoreCase = true) }) return true
            e = e.cause.takeIf { it !== e }
            depth++
        }
        return false
    }

    /** The error of a failed download of road data: no space, or the network. */
    fun downloadError(error: Throwable, freeBytes: Long): RouteError =
        if (isNoSpace(error, freeBytes)) RouteError.NO_SPACE else RouteError.NETWORK
}

/**
 * Memory of the routing engine (#111). Valhalla keeps the tiles it reads in a cache that by
 * default may grow to 1 GB before it is trimmed: with the cells of the Alps and Italy that is
 * enough to get the app killed on a 3 GB phone. The cache only saves reading tiles again from
 * storage, so a smaller one costs some speed, never a route.
 */
object RoutingMemory {
    const val MB = 1024L * 1024L

    /** Never less: a long ride reads hundreds of tiles and must not read each one many times. */
    const val MIN_CACHE_BYTES = 64 * MB

    /** Never more, even on a phone with plenty of memory. */
    const val MAX_CACHE_BYTES = 256 * MB

    /**
     * The tile cache for a phone with [totalRamBytes] of memory: about 1/24 of it (128 MB on a
     * 3 GB phone, the cap from 6 GB), the minimum on a phone Android marks as low on memory
     * ([lowRam]) or when the memory is unknown.
     */
    fun cacheBytes(totalRamBytes: Long, lowRam: Boolean): Int {
        if (lowRam || totalRamBytes <= 0) return MIN_CACHE_BYTES.toInt()
        return (totalRamBytes / 24).coerceIn(MIN_CACHE_BYTES, MAX_CACHE_BYTES).toInt()
    }
}
