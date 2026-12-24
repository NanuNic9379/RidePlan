package io.github.nanunic9379.rideplan.route

/**
 * Progress of several road-data packs downloaded at the same time (#898): the bytes of all of
 * them are added up, and what is reported never goes back, even when a finished pack counts a
 * little less than what was read while it came in. Not thread-safe: the caller serializes calls.
 */
class PackProgress(private val report: (Long) -> Unit) {
    private val bytes = HashMap<String, Long>()
    private var last = -1L

    /** [read] bytes of pack [id] have come in so far (the count of that pack only). */
    fun update(id: String, read: Long) {
        bytes[id] = maxOf(bytes[id] ?: 0L, read)
        emit()
    }

    /** Pack [id] is installed: it counts [total] bytes from now on. */
    fun finish(id: String, total: Long) {
        bytes[id] = total
        emit()
    }

    private fun emit() {
        val sum = bytes.values.sum()
        if (sum > last) {
            last = sum
            report(sum)
        }
    }

    companion object {
        /** Packs fetched at the same time when parallel downloads are on. */
        const val PACK_PARALLEL = 4

        /** How many packs to fetch together: [PACK_PARALLEL], or one at a time when the switch is off. */
        fun width(parallelDownloads: Boolean): Int = if (parallelDownloads) PACK_PARALLEL else 1
    }
}
