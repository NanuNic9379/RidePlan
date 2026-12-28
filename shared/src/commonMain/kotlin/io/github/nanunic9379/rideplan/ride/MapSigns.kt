package io.github.nanunic9379.rideplan.ride

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.ui.Brand
import org.maplibre.compose.util.DpPadding

/** The size of the sign of a stop on the map, the same for both shapes. */
internal val StopSignSize = DpSize(28.dp, 28.dp)

/** The size of the number or letter written on a sign. */
internal const val STOP_TEXT_SP = 14

/** The room kept free around a sign on the map: with less the signs would touch. */
internal val SignPadding = DpPadding(1.dp, 1.dp, 1.dp, 1.dp)

/** The size of the sign that holds the longest of [texts]: as tall as the others, wider for "1·5". */
internal fun sharedSignSize(texts: List<String>): DpSize =
    DpSize(maxOf(StopSignSize.width, (12 + 8 * (texts.maxOfOrNull { it.length } ?: 0)).dp), StopSignSize.height)

/**
 * The white circle of a stop the rider chose (#987): its number is written over it by the map. Wider than tall it is a
 * capsule, for the stops that share a place.
 */
internal object StopSignPainter : Painter() {
    override val intrinsicSize: Size get() = Size.Unspecified

    override fun DrawScope.onDraw() {
        val line = size.height * 2.5f / 28f
        val at = Offset(line / 2, line / 2)
        val box = Size(size.width - line, size.height - line)
        val round = CornerRadius(box.height / 2)
        drawRoundRect(Color.White, at, box, round)
        drawRoundRect(Brand.Ink, at, box, round, style = Stroke(line))
    }
}

/** The rounded amber square of a fuel stop (#987): its letter is written over it by the map. */
internal object FuelSignPainter : Painter() {
    override val intrinsicSize: Size get() = Size.Unspecified

    override fun DrawScope.onDraw() {
        val line = size.width * 2.5f / 28f
        val corner = CornerRadius(size.width * 7f / 28f)
        val at = Offset(line / 2, line / 2)
        val box = Size(size.width - line, size.height - line)
        drawRoundRect(FuelLetterColor, at, box, corner)
        drawRoundRect(FuelLetterInk, at, box, corner, style = Stroke(line))
    }
}

/**
 * The dark label of a day's end (#987): a pill with a moon, beside the point on the road and pointing at it. The day is
 * written in it by the map, in the [textWidth] dp left for it. A [compact] one is the small chip seen from afar. With
 * [west] it stands on the left of its point instead of the right.
 */
internal class DayEndPainter(
    private val textWidth: Float,
    private val compact: Boolean,
    private val west: Boolean,
) : Painter() {
    private val height = if (compact) 24f else 30f

    /** From the edge of the pill to the text: the moon is in between. */
    private val textStart = if (compact) 22f else 29f
    private val width = POINTER + textStart + textWidth + if (compact) 8f else 12f

    val dpSize = DpSize(width.dp, height.dp)

    /** Where the edge of the image nearest to the point stands, in dp from the point. */
    val offset: Float = if (west) -GAP else GAP

    /** Where the middle of the text is, in dp from the point on the road. */
    val textCenter: Float =
        if (west) -(GAP + width) + textStart + textWidth / 2 else GAP + POINTER + textStart + textWidth / 2

    override val intrinsicSize: Size get() = Size.Unspecified

    override fun DrawScope.onDraw() {
        val dp = size.height / height
        val middle = size.height / 2
        val line = 2f * dp
        val left = if (west) 0f else POINTER * dp
        val at = Offset(left + line / 2, line / 2)
        val box = Size(size.width - POINTER * dp - line, size.height - line)
        val round = CornerRadius(box.height / 2)
        drawRoundRect(Ink, at, box, round)
        drawRoundRect(Color.White, at, box, round, style = Stroke(line))
        // The pointer to the dot, over the outline of the pill and outlined on its two free sides.
        val tip = if (west) size.width - dp else dp
        val base = if (west) size.width - (POINTER + 1.5f) * dp else (POINTER + 1.5f) * dp
        val pointer = Path().apply {
            moveTo(base, middle - 6f * dp)
            lineTo(tip, middle)
            lineTo(base, middle + 6f * dp)
        }
        drawPath(pointer, Ink)
        drawPath(pointer, Color.White, style = Stroke(line))
        // The moon: a disc with a bite taken by a second one.
        val scale = if (compact) 0.8f * dp else dp
        val x = left + (if (compact) 7f else 10f) * dp
        val y = middle - 8f * scale
        val moon = Path().apply {
            moveTo(x + 9f * scale, y + 1.5f * scale)
            cubicTo(x + 4.6f * scale, y + 0.9f * scale, x + 0.8f * scale, y + 4.2f * scale, x + 0.8f * scale, y + 8.4f * scale)
            cubicTo(x + 0.8f * scale, y + 12.4f * scale, x + 4f * scale, y + 15.4f * scale, x + 7.9f * scale, y + 15.4f * scale)
            cubicTo(x + 10.8f * scale, y + 15.4f * scale, x + 13.3f * scale, y + 13.7f * scale, x + 14.5f * scale, y + 11f * scale)
            cubicTo(x + 11.2f * scale, y + 11.6f * scale, x + 8f * scale, y + 9.6f * scale, x + 7.4f * scale, y + 6.4f * scale)
            cubicTo(x + 7f * scale, y + 4.6f * scale, x + 7.6f * scale, y + 2.8f * scale, x + 9f * scale, y + 1.5f * scale)
            close()
        }
        drawPath(moon, FuelLetterColor)
    }

    companion object {
        val Ink = Color(0xFF1B1A17)

        /** From the point on the road to the label: clear of the sign of a stop at that very point. */
        const val GAP = 17f

        /** The part of the image taken by the pointer. */
        private const val POINTER = 5f
    }
}

/**
 * The map writes in the text size of the phone, but a sign has the size of a road sign: inside [content] its text keeps
 * to the sign whatever that size is (#987).
 */
@Composable
internal fun MapSignText(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f), content = content)
}
