package io.github.nanunic9379.rideplan.widget

import android.content.Context
import android.os.Build

/**
 * Padding between the widget edge and its content, in dp. Launchers clip the widget with a large
 * corner radius (about 28-32dp on HyperOS), so the content must stay inside the rounded area.
 */
data class WidgetInsets(val horizontalDp: Int, val verticalDp: Int, val cornerDp: Int) {
    /** A one-row widget (about 70dp) has no height to spare: its vertical padding stays small, the horizontal one stays. */
    fun forHeight(heightDp: Int): WidgetInsets =
        if (heightDp < SHORT_HEIGHT_DP) copy(verticalDp = minOf(verticalDp, SHORT_VERTICAL_DP)) else this

    companion object {
        const val SHORT_HEIGHT_DP = 100
        const val SHORT_VERTICAL_DP = 8
        const val MIN_HORIZONTAL_DP = 16
        const val MIN_VERTICAL_DP = 14
        const val FALLBACK_CORNER_DP = 16

        /** What previews and tests use: the minimum insets and the fallback corner. */
        val DEFAULT = of(outerDp = FALLBACK_CORNER_DP.toFloat(), innerDp = null)

        /** Insets from the system widget radii on API 31+, the fallback below it. */
        fun of(context: Context): WidgetInsets {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return DEFAULT
            val density = context.resources.displayMetrics.density
            val outer = runCatching { context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / density }.getOrNull()
            val inner = runCatching { context.resources.getDimension(android.R.dimen.system_app_widget_inner_radius) / density }.getOrNull()
            return of(outer ?: FALLBACK_CORNER_DP.toFloat(), inner)
        }

        /** Padding is at least outer - inner radius, and never below the minimums. */
        fun of(outerDp: Float, innerDp: Float?): WidgetInsets {
            val outer = outerDp.coerceAtLeast(FALLBACK_CORNER_DP.toFloat())
            val ring = if (innerDp != null) (outer - innerDp).toInt().coerceAtLeast(0) else 0
            return WidgetInsets(maxOf(MIN_HORIZONTAL_DP, ring), maxOf(MIN_VERTICAL_DP, ring), outer.toInt())
        }
    }
}
