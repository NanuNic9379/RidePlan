package io.github.nanunic9379.rideplan.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider
import io.github.nanunic9379.rideplan.R

/** One colour of a widget theme: a fixed colour, or a resource that follows the wallpaper and night mode. */
class WidgetColor(private val fixed: Color?, private val resource: Int?) {
    fun glance(): ColorProvider = if (fixed != null) ColorProvider(fixed) else ColorProvider(resource!!)

    fun compose(context: Context): Color = fixed ?: Color(context.getColor(resource!!))
}

/** The colours of a widget in each of the three themes of the set-up screen. */
class WidgetPalette(
    val surface: WidgetColor,
    val text: WidgetColor,
    val subtle: WidgetColor,
    val accent: WidgetColor,
    val onAccent: WidgetColor,
    /** The tint of an unfilled "+ Add" tile: Glance has no dashed borders. */
    val tile: WidgetColor,
    /** The reserve state of the fuel gauge (#878): readable on the surface of the theme, never the only cue (the word "Reserve" is there too). */
    val warn: WidgetColor,
) {
    companion object {
        private fun fixed(argb: Long) = WidgetColor(Color(argb), null)
        private fun res(id: Int) = WidgetColor(null, id)

        private val Light = WidgetPalette(fixed(0xFFFFF8F5), fixed(0xFF221A15), fixed(0xFF6B5B50), fixed(0xFF9C4400), fixed(0xFFFFFFFF), fixed(0xFFF6E4D8), fixed(0xFFB3261E))
        private val Dark = WidgetPalette(fixed(0xFF19120E), fixed(0xFFF5E6DA), fixed(0xFFC9B5A6), fixed(0xFFFF8A1F), fixed(0xFF2B1100), fixed(0xFF2E2118), fixed(0xFFFFB4AB))
        private val Wallpaper = WidgetPalette(
            res(R.color.widget_surface), res(R.color.widget_text), res(R.color.widget_subtle), res(R.color.widget_accent), res(R.color.widget_on_accent), res(R.color.widget_tile), res(R.color.widget_warn),
        )

        fun of(theme: WidgetTheme): WidgetPalette = when (theme) {
            WidgetTheme.LIGHT -> Light
            WidgetTheme.DARK -> Dark
            WidgetTheme.WALLPAPER -> Wallpaper
        }
    }
}
