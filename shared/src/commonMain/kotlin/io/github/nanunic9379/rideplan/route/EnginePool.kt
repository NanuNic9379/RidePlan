package io.github.nanunic9379.rideplan.route

/**
 * The routing engines that are open (#989). An engine reads the road data of one area and takes a while to open, so on a
 * ride across areas each stays open from the start to the end of the calculation, and after it for the next one of the
 * same ride. Together they use about the memory one engine may have, [totalBytes]: the first gets half of it, as it is opened
 * while the rider is still choosing the stops, and those opened later share the rest, never less than [minBytes] each.
 * An open engine keeps what it has. Not thread-safe: the caller has the lock of the engine.
 */
class EnginePool<E : Any>(
    private val totalBytes: Int,
    private val minBytes: Int = 16_000_000,
    private val close: (E) -> Unit,
) {
    private class Open<E>(val engine: E, val bytes: Int)

    private val open = LinkedHashMap<String, Open<E>>()
    private var share = totalBytes / 2

    /** The road data that has an engine now. */
    val ids: Set<String> get() = open.keys.toSet()

    /** Before a calculation that needs the engines of the road data [ids]: any other is closed. */
    fun prepare(ids: Set<String>) {
        open.keys.filter { it !in ids }.forEach { id -> open.remove(id)?.let { close(it.engine) } }
        val missing = ids.count { it !in open }
        val free = totalBytes - open.values.sumOf { it.bytes }
        share = maxOf(minOf(free / maxOf(1, missing), totalBytes / 2), minBytes)
    }

    /** The engine of the road data [id], opened with [create] (given its bytes of memory) if it is not open. */
    fun get(id: String, create: (Int) -> E): E =
        open[id]?.engine ?: create(share).also { open[id] = Open(it, share) }

    fun closeAll() {
        val all = open.values.toList()
        open.clear()
        all.forEach { close(it.engine) }
    }
}
