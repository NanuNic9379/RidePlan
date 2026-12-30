package io.github.nanunic9379.rideplan

import java.io.File

/**
 * The road data of an area moves to a new build whole, never bit by bit: the packs of two builds do not fit together.
 * The new one is fetched into a folder of its own, next to the one in use, and takes its place only when it is all
 * there: a ride keeps its roads when the signal goes half way. What was fetched stays for the next try.
 */
object AreaSwap {
    /** Where the new build of the area in [root] is gathered. Not a valid area id, so never taken for an area. */
    fun next(root: File) = File(root.path + ".next")

    private fun old(root: File) = File(root.path + ".old")

    /** Puts [next] in place of [root]. False when it could not: then [root] is as it was. */
    fun swap(root: File): Boolean {
        val old = old(root)
        old.deleteRecursively()
        if (root.exists() && !root.renameTo(old)) return false
        if (!next(root).renameTo(root)) {
            old.renameTo(root)
            return false
        }
        old.deleteRecursively()
        return true
    }

    /** At the start of the app: a swap cut short, as by a phone switched off, is undone or cleaned up. */
    fun recover(root: File) {
        val old = old(root)
        if (!old.exists()) return
        if (root.exists()) old.deleteRecursively() else old.renameTo(root)
    }

    /** The areas under [dir] with a swap cut short. */
    fun recoverAll(dir: File) {
        dir.listFiles().orEmpty().filter { it.name.endsWith(".old") }.forEach { recover(File(it.path.removeSuffix(".old"))) }
    }

    /** Removes [root] and what was being fetched to replace it. */
    fun delete(root: File) {
        listOf(root, next(root), old(root)).forEach { it.deleteRecursively() }
    }
}
