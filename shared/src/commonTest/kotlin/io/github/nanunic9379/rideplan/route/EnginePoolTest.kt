package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals

/** The engines of a ride across areas are opened once (#989). */
class EnginePoolTest {
    private val log = ArrayList<String>()
    private val pool = EnginePool<String>(totalBytes = 120, minBytes = 20) { log += "close $it" }
    private fun use(id: String) = pool.get(id) { bytes -> log += "open $id $bytes"; id }

    @Test
    fun aRideAcrossAreasOpensEachEngineOnce() {
        // There, back to finish the legs, and once more for the comparison.
        repeat(2) {
            pool.prepare(setOf("it", "alps", "de"))
            listOf("it", "alps", "de", "de", "alps", "it").forEach(::use)
        }
        assertEquals(listOf("open it 40", "open alps 40", "open de 40"), log)
    }

    /** The first engine is opened at the first stop, before the other areas are known: it is not opened again. */
    @Test
    fun theEnginesTogetherKeepTheMemoryOfOne() {
        pool.prepare(setOf("it"))
        use("it")
        pool.prepare(setOf("it", "alps"))
        use("alps")
        pool.prepare(setOf("it", "alps", "de"))
        use("de")
        use("it")
        assertEquals(listOf("open it 60", "open alps 60", "open de 20"), log)
        // The next ride is in one area: the other engines go, its own stays.
        pool.prepare(setOf("it"))
        use("it")
        assertEquals(listOf("close alps", "close de"), log.takeLast(2))
        assertEquals(setOf("it"), pool.ids)
    }

    @Test
    fun manyAreasStillHaveSomeMemoryEach() {
        pool.prepare((1..10).map { "a$it" }.toSet())
        use("a1")
        assertEquals("open a1 20", log.last())
        pool.closeAll()
        assertEquals("close a1", log.last())
        assertEquals(emptySet(), pool.ids)
    }
}
