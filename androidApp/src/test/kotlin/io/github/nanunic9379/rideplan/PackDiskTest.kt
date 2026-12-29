package io.github.nanunic9379.rideplan

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackDiskTest {
    private val dir = Files.createTempDirectory("packs").toFile()
    private val tiles = File(dir, "tiles").apply { mkdirs() }
    private val list = File(dir, "l1-1.txt")

    @After
    fun clean() {
        dir.deleteRecursively()
    }

    private fun pack(vararg sizes: Int) {
        sizes.forEachIndexed { i, n -> PackDisk.write(File(tiles, "$i.gph")) { it.write(ByteArray(n)) } }
        PackDisk.writeText(list, sizes.indices.joinToString("\n") { "$it.gph" })
    }

    @Test
    fun aWholePackIsNotShort() {
        pack(100, 200)
        assertFalse(PackDisk.isShort(list, tiles, 300))
    }

    @Test
    fun aFileCutShortOrGoneIsFound() {
        pack(100, 150)
        assertTrue(PackDisk.isShort(list, tiles, 300))
        pack(100, 200)
        File(tiles, "0.gph").delete()
        assertTrue(PackDisk.isShort(list, tiles, 300))
    }

    @Test
    fun anEmptyListIsShortAndAMissingOneSaysNothing() {
        assertFalse(PackDisk.isShort(list, tiles, 300))
        list.writeText("")
        assertTrue(PackDisk.isShort(list, tiles, 300))
    }

    @Test
    fun appendingKeepsWhatWasThere() {
        PackDisk.writeText(list, "a\n")
        PackDisk.writeText(list, "b\n", append = true)
        assertEquals("a\nb\n", list.readText())
    }
}
