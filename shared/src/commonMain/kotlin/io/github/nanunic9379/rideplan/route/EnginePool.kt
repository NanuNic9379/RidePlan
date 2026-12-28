package io.github.nanunic9379.rideplan.route

/**
 * The routing engines that are open (#989). An engine reads the road data of one area and takes a while to open, so on a
 * ride across areas each stays open from the start to the end of the calculation, and after it for the next one of the
 * same ride. Together they use about the memory one engine may have, [totalBytes], in equal parts of at least [minBytes].
 * An engine opened while the stops are being chosen has the memory of the areas known then: when another area comes it is
 * opened again, before the calculation starts and never during it. Not thread-safe: the caller has the lock of the engine.
 */
class EnginePool<E : Any>(
    private val totalBytes: Int,
    private val minBytes: Int = 32 * 1024 * 1024,
    private val close: (E) -> Unit,
) {
    private class Open<E>(val engine: E, val bytes: Int)

    private val open = LinkedHashMap<String, Open<E>>()
    private var share = totalBytes

    /** The road data that has an engine now. */
    val ids: Set<String> get() = open.keys.toSet()

    /** Before a calculation that needs the engines of the road data [ids]: any other is closed, and those with another share of memory. */
    fun prepare(ids: Set<String>) {
        share = maxOf(totalBytes / maxOf(1, ids.size), minOf(minBytes, totalBytes))
        open.filter { (id, engine) -> id !in ids || engine.bytes != share }.keys.toList()
            .forEach { id -> open.remove(id)?.let { close(it.engine) } }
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
