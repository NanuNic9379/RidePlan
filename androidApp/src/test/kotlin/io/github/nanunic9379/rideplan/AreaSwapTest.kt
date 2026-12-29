package io.github.nanunic9379.rideplan

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaSwapTest {
    private val dir = Files.createTempDirectory("areas").toFile()
    private val root = File(dir, "alps")

    @After
    fun clean() {
        dir.deleteRecursively()
    }

    private fun data(folder: File, build: String) {
        File(folder, "tiles").mkdirs()
        File(folder, "tiles/0.gph").writeText(build)
    }

    private fun build() = File(root, "tiles/0.gph").readText()

    @Test
    fun theNewBuildTakesThePlaceOfTheOld() {
        data(root, "old")
        data(AreaSwap.next(root), "new")
        assertTrue(AreaSwap.swap(root))
        assertEquals("new", build())
        assertEquals(listOf("alps"), dir.list()!!.toList())
    }

    @Test
    fun withNothingToPutInPlaceTheOldStays() {
        data(root, "old")
        assertFalse(AreaSwap.swap(root))
        assertEquals("old", build())
    }

    @Test
    fun aSwapCutShortIsUndoneAtTheNextStart() {
        // Switched off after the old one was moved away and before the new one came in.
        data(File(dir, "alps.old"), "old")
        data(AreaSwap.next(root), "new")
        AreaSwap.recoverAll(dir)
        assertEquals("old", build())
        assertTrue(AreaSwap.next(root).exists())
    }

    @Test
    fun aSwapThatOnlyHadToCleanUpIsFinished() {
        data(root, "new")
        data(File(dir, "alps.old"), "old")
        AreaSwap.recoverAll(dir)
        assertEquals("new", build())
        assertEquals(listOf("alps"), dir.list()!!.toList())
    }
}
