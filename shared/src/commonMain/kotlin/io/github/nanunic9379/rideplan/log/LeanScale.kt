package io.github.nanunic9379.rideplan.log

import kotlin.math.abs

/**
 * The one lean scale of the app (#296 B1): the bands of the lean distribution, the colours of the
 * track, the dot of a curve and the legend all come from here, so changing a limit changes all of
 * them together.
 *
 * The colours are a sequential scale from light blue to violet, with no red: a band is "more
 * lean", never "danger". Each band reaches 3:1 against the surfaces it is drawn on, in both themes
 * (light theme: darker as the lean grows; dark theme: brighter). They are plain ARGB values so a
 * drawing outside Compose (the ride report PDF, #344) uses the same ones.
 */
object LeanScale {
    /** Where each band ends, in degrees (left or right alike); past the last one is the top band. */
    val limits: List<Int> = listOf(10, 20, 30, 40)

    val bands: Int get() = limits.size + 1

    /** The band of a lean of [deg] degrees, to either side. */
    fun band(deg: Double): Int {
        val a = abs(deg)
        val i = limits.indexOfFirst { a < it }
        return if (i < 0) limits.size else i
    }

    fun band(deg: Int): Int = band(deg.toDouble())

    /** Lower end of [band], in degrees. */
    fun from(band: Int): Int = if (band <= 0) 0 else limits[band - 1]

    /** "0–10°" … "40°+": the text of a band, the same in every language. */
    fun label(band: Int): String =
        if (band < limits.size) "${from(band)}–${limits[band]}°" else "${limits.last()}°+"

    /** Light theme, one per band. */
    val light: List<Long> = listOf(0xFF2F7FB8, 0xFF3567C2, 0xFF4F4FC4, 0xFF6A3DB8, 0xFF53208F)

    /** Dark theme, one per band. */
    val dark: List<Long> = listOf(0xFF3F8AC8, 0xFF5F86E6, 0xFF8A7CF0, 0xFFAE84F5, 0xFFD6A8FF)

    /** ARGB of [band]; bands past the palette take its last colour. */
    fun argb(band: Int, darkTheme: Boolean): Long {
        val palette = if (darkTheme) dark else light
        return palette[band.coerceIn(0, palette.size - 1)]
    }
}
