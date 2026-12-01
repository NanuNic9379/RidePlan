package io.github.nanunic9379.rideplan.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import io.github.nanunic9379.rideplan.log.LeanScale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The lean colours of the track (#296 B1): readable in both themes, a distinct hue per band that
 * still holds for colour-blind riders, never red, and a line that grows with the lean.
 */
class LeanPaletteTest {
    private fun surfaces(s: ColorScheme) = listOf(s.surface, s.surfaceContainer, s.surfaceContainerLow)

    private fun palette(dark: Boolean) = (0 until LeanScale.bands).map { LeanScale.argb(it, dark) }

    private fun check(scheme: ColorScheme, dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        val argb = palette(dark)
        for ((band, c) in argb.withIndex()) {
            for (bg in surfaces(scheme)) {
                val ratio = contrastRatio(Color(c), bg)
                assertTrue(ratio >= 3.0, "Band $band on $theme: contrast $ratio")
            }
            // No red: a band is "more lean", never "danger". Red sits around 0–45° of CIELAB hue.
            val hue = hue(lab(c))
            assertTrue(hue in 50.0..340.0, "Band $band on $theme reads as red: hue $hue")
        }
        for (band in 0 until argb.size - 1) {
            val a = argb[band]
            val b = argb[band + 1]
            val de = deltaE2000(lab(a), lab(b))
            assertTrue(de >= MIN_DELTA_E, "Bands $band and ${band + 1} on $theme too close: ΔE00 $de")
            // Red-green colour blindness: neighbours must still differ (hue or lightness).
            for ((name, m) in listOf("deuteranopia" to DEUTERANOPIA, "protanopia" to PROTANOPIA)) {
                val cvd = deltaE2000(lab(simulate(a, m)), lab(simulate(b, m)))
                assertTrue(cvd >= MIN_DELTA_E_CVD, "Bands $band and ${band + 1} on $theme under $name: ΔE00 $cvd")
            }
        }
    }

    @Test
    fun lightTheme() = check(Light, dark = false)

    @Test
    fun darkTheme() = check(Dark, dark = true)

    @Test
    fun lineGetsWiderWithTheLean() {
        val widths = (0 until LeanScale.bands).map(LeanScale::widthFactor)
        assertTrue(widths.zipWithNext { a, b -> b > a }.all { it }, "$widths")
        // 3 dp to 6 dp next to the 4 dp plain line.
        assertTrue(abs(widths.first() * 4 - 3f) < 0.01f && abs(widths.last() * 4 - 6f) < 0.01f, "$widths")
    }

    private companion object {
        const val MIN_DELTA_E = 20.0
        const val MIN_DELTA_E_CVD = 10.0

        // Machado, Oliveira & Fernandes (2009), severity 1.0, on linear RGB.
        val DEUTERANOPIA = arrayOf(
            doubleArrayOf(0.367322, 0.860646, -0.227968),
            doubleArrayOf(0.280085, 0.672501, 0.047413),
            doubleArrayOf(-0.011820, 0.042940, 0.968881),
        )
        val PROTANOPIA = arrayOf(
            doubleArrayOf(0.152286, 1.052583, -0.204868),
            doubleArrayOf(0.114503, 0.786281, 0.099216),
            doubleArrayOf(-0.003882, -0.048116, 1.051998),
        )

        fun linear(argb: Long): DoubleArray = doubleArrayOf(
            channel((argb shr 16) and 0xFF), channel((argb shr 8) and 0xFF), channel(argb and 0xFF),
        )

        fun channel(v: Long): Double {
            val c = v / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }

        fun simulate(argb: Long, m: Array<DoubleArray>): DoubleArray {
            val v = linear(argb)
            return DoubleArray(3) { i -> (m[i][0] * v[0] + m[i][1] * v[1] + m[i][2] * v[2]).coerceIn(0.0, 1.0) }
        }

        fun lab(argb: Long): DoubleArray = lab(linear(argb))

        /** CIELAB (D65) of a linear sRGB colour. */
        fun lab(rgb: DoubleArray): DoubleArray {
            val (r, g, b) = Triple(rgb[0], rgb[1], rgb[2])
            val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
            val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
            val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
            fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
            return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
        }

        fun hue(lab: DoubleArray): Double = (deg(atan2(lab[2], lab[1])) + 360) % 360

        fun deg(r: Double) = r * 180 / PI
        fun rad(d: Double) = d * PI / 180

        /** CIEDE2000 colour difference (Sharma, Wu & Dalal 2005). */
        fun deltaE2000(p: DoubleArray, q: DoubleArray): Double {
            val (l1, a1, b1) = Triple(p[0], p[1], p[2])
            val (l2, a2, b2) = Triple(q[0], q[1], q[2])
            val cBar = (hypot(a1, b1) + hypot(a2, b2)) / 2
            val g = 0.5 * (1 - sqrt(cBar.pow(7) / (cBar.pow(7) + 25.0.pow(7))))
            val a1p = a1 * (1 + g)
            val a2p = a2 * (1 + g)
            val c1p = hypot(a1p, b1)
            val c2p = hypot(a2p, b2)
            val h1p = (deg(atan2(b1, a1p)) + 360) % 360
            val h2p = (deg(atan2(b2, a2p)) + 360) % 360
            val dL = l2 - l1
            val dC = c2p - c1p
            var dh = h2p - h1p
            if (c1p * c2p == 0.0) dh = 0.0 else if (dh > 180) dh -= 360 else if (dh < -180) dh += 360
            val dH = 2 * sqrt(c1p * c2p) * sin(rad(dh / 2))
            val lBar = (l1 + l2) / 2
            val cBarP = (c1p + c2p) / 2
            val hBar = when {
                c1p * c2p == 0.0 -> h1p + h2p
                abs(h1p - h2p) <= 180 -> (h1p + h2p) / 2
                h1p + h2p < 360 -> (h1p + h2p + 360) / 2
                else -> (h1p + h2p - 360) / 2
            }
            val t = 1 - 0.17 * cos(rad(hBar - 30)) + 0.24 * cos(rad(2 * hBar)) +
                0.32 * cos(rad(3 * hBar + 6)) - 0.20 * cos(rad(4 * hBar - 63))
            val dTheta = 30 * exp(-((hBar - 275) / 25).pow(2))
            val rc = 2 * sqrt(cBarP.pow(7) / (cBarP.pow(7) + 25.0.pow(7)))
            val sl = 1 + 0.015 * (lBar - 50).pow(2) / sqrt(20 + (lBar - 50).pow(2))
            val sc = 1 + 0.045 * cBarP
            val sh = 1 + 0.015 * cBarP * t
            val rt = -sin(rad(2 * dTheta)) * rc
            return sqrt((dL / sl).pow(2) + (dC / sc).pow(2) + (dH / sh).pow(2) + rt * (dC / sc) * (dH / sh))
        }
    }
}
