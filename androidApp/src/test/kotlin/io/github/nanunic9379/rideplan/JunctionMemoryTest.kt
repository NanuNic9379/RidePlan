package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.AreaLeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JunctionMemoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val stops = listOf(Stop("A", LatLon(1.0, 1.0)), Stop("B", LatLon(3.0, 3.0)))
    private val raw = LatLon(2.0, 2.0)
    private val better = LatLon(2.1, 2.1)
    private val asked = legs(raw)

    private fun legs(at: LatLon) = listOf(AreaLeg("one", 0, 0, after = at), AreaLeg("two", 1, 1, before = at))

    @Test
    fun `a place found before is known after a restart`() {
        val file = folder.root.resolve("junctions.json")
        JunctionMemory(file).keep(asked, stops, listOf("x", "y"), "fast", legs(better))
        assertEquals(mapOf(0 to better), JunctionMemory(file).settled(asked, stops, listOf("x", "y"), "fast"))
    }

    @Test
    fun `other data or preferences look for the place again`() {
        val memory = JunctionMemory(folder.root.resolve("junctions.json"))
        memory.keep(asked, stops, listOf("x", "y"), "fast", legs(better))
        assertTrue(memory.settled(asked, stops, listOf("x", "y[pack]"), "fast").isEmpty())
        assertTrue(memory.settled(asked, stops, listOf("x", "y"), "curvy").isEmpty())
    }

    @Test
    fun `nothing cleared comes back with the next ride`() {
        val file = folder.root.resolve("junctions.json")
        val memory = JunctionMemory(file)
        memory.keep(asked, stops, listOf("x", "y"), "fast", legs(better))
        memory.clear()
        assertFalse(file.exists())
        memory.keep(asked, stops, listOf("x", "y"), "curvy", legs(better))
        assertTrue(JunctionMemory(file).settled(asked, stops, listOf("x", "y"), "fast").isEmpty())
    }
}
