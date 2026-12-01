package io.github.nanunic9379.rideplan.log

import kotlin.math.abs

/**
 * The one lean scale of the app (#296 B1): the bands of the lean distribution, the colours of the
 * track, the dot of a curve and the legend all come from here, so changing a limit changes all of
 * them together.
 *
 * Each band has its own hue, light blue → green → yellow → orange → violet, so neighbouring
 * bands are easy to tell apart on the line. There is no red: a band is "more lean", never
 * "danger". Each band reaches 3:1 against the surfaces it is drawn on, in both themes, and the
 * pairs that look alike to a red-green colour-blind rider (green, yellow, orange) differ in
 * lightness too. The line also gets wider as the band grows ([widthFactor]), so the scale does
 * not rest on colour alone. They are plain values so a drawing outside Compose (the ride report
 * PDF, #344) uses the same ones.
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

    /** Light theme, one per band: deep enough for 3:1 on the light surfaces. */
    val light: List<Long> = listOf(0xFF2A86C4, 0xFF1E7A36, 0xFF9C8700, 0xFFAA4400, 0xFF6B30B0)

    /** Dark theme, one per band: brighter tones of the same hues. */
    val dark: List<Long> = listOf(0xFF5CB8F2, 0xFF3DAA55, 0xFFF0D040, 0xFFE8772A, 0xFFB98AFF)

    /**
     * Width of the line in [band], relative to the plain ridden line: from 0.75 (3 dp next to a
     * 4 dp line) at 0–10° to 1.5 (6 dp) at 40°+.
     */
    fun widthFactor(band: Int): Float = 0.75f + 0.1875f * band.coerceIn(0, bands - 1)

    /** ARGB of [band]; bands past the palette take its last colour. */
    fun argb(band: Int, darkTheme: Boolean): Long {
        val palette = if (darkTheme) dark else light
        return palette[band.coerceIn(0, palette.size - 1)]
    }
}
