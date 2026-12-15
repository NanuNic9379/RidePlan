package io.github.nanunic9379.rideplan.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/**
 * Large system text (#118). Layouts must stay readable up to a 200 % font scale: rows of text and
 * buttons wrap or stack instead of clipping, and text keeps every line it needs.
 */
object TextScale {
    /** From this font scale rows that put two texts side by side stack them (#118). */
    const val LARGE = 1.5f

    /**
     * The most the navigation overlay scales its text (#118). The banner and the bottom bar already
     * use big type (titleLarge, figures of 26 to 36 sp) and must leave the road visible: at 200 %
     * they would cover most of the map and push the next turn out of a glance. Above this scale they
     * stay at 150 %; dialogs and every other screen follow the system scale in full.
     */
    const val NAVIGATION_MAX = 1.5f

    /** [scale] limited to [max]; a smaller scale (also below 1) is kept as it is. */
    fun capped(scale: Float, max: Float): Float = if (scale > max) max else scale

    /** Whether [scale] counts as large text: see [LARGE]. */
    fun isLarge(scale: Float): Boolean = scale >= LARGE
}

/** The system text is large ([TextScale.LARGE] or more): stack what would sit side by side. */
@Composable
fun largeText(): Boolean = TextScale.isLarge(LocalDensity.current.fontScale)

/**
 * This width grown with the font scale, up to [max] times: for a column that holds text, such as
 * a label in front of a bar, so it does not wrap one letter per line at 200 %.
 */
@Composable
fun Dp.scaledByText(max: Float = 2f): Dp = this * LocalDensity.current.fontScale.coerceIn(1f, max)

/**
 * [content] with its font scale limited to [max] (see [TextScale.NAVIGATION_MAX] for why and
 * where). Below the limit nothing changes, so the system scale is used as is.
 */
@Composable
fun CapFontScale(max: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= max) content()
    else CompositionLocalProvider(LocalDensity provides Density(density.density, TextScale.capped(density.fontScale, max)), content = content)
}

/**
 * A button label that shrinks (down to 60 % of [style]) before it breaks a long word in the middle,
 * such as "Akku-Einstellungen" at 200 % text (#118); a label with several words still wraps first.
 */
@Composable
fun FitLabel(text: String, style: TextStyle = MaterialTheme.typography.labelLarge, maxLines: Int = 2) {
    val size = style.fontSize
    Text(
        text,
        style = style,
        maxLines = maxLines,
        autoSize = if (size.isSp) TextAutoSize.StepBased(minFontSize = (size.value * 0.6f).sp, maxFontSize = size) else null,
    )
}
