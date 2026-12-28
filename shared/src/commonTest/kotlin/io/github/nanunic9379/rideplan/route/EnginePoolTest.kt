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

    /** One engine has all the memory; when the ride reaches another area they share it, before the calculation. */
    @Test
    fun theEnginesTogetherKeepTheMemoryOfOne() {
        pool.prepare(setOf("it"))
        use("it")
        pool.prepare(setOf("it"))
        use("it")
        pool.prepare(setOf("it", "alps"))
        use("it")
        use("alps")
        use("it")
        assertEquals(listOf("open it 120", "close it", "open it 60", "open alps 60"), log)
        pool.prepare(setOf("alps"))
        use("alps")
        assertEquals(listOf("close it", "close alps", "open alps 120"), log.takeLast(3))
        assertEquals(setOf("alps"), pool.ids)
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
