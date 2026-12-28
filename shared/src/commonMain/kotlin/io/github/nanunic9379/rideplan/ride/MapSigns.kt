package io.github.nanunic9379.rideplan.ride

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

/** The size of the sign of a stop on the map, the same for both shapes. */
internal val StopSignSize = DpSize(28.dp, 28.dp)

/** The white circle of a stop the rider chose (#987): its number is written over it by the map. */
internal object StopSignPainter : Painter() {
    override val intrinsicSize: Size get() = Size.Unspecified

    override fun DrawScope.onDraw() {
        val line = size.width * 2.5f / 28f
        val radius = (size.width - line) / 2
        drawCircle(Color.White, radius)
        drawCircle(Brand.Ink, radius, style = Stroke(line))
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
 * The dark label of a day's end (#987): a line from the point on the road to a pill with a moon. "Day 2" is written in
 * the pill by the map, in the [textWidth] dp left for it.
 */
internal class DayEndPainter(private val textWidth: Float) : Painter() {
    val dpSize = DpSize((LEAD + TEXT_START + textWidth + END).dp, HEIGHT.dp)

    /** Where the middle of the text is, in dp from the point on the road. */
    val textCenter: Float = LEAD + TEXT_START + textWidth / 2

    override val intrinsicSize: Size get() = Size.Unspecified

    override fun DrawScope.onDraw() {
        val dp = size.height / HEIGHT
        val middle = size.height / 2
        drawLine(Ink, Offset(0f, middle), Offset((LEAD + 8f) * dp, middle), strokeWidth = 3f * dp)
        val line = 2f * dp
        val at = Offset(LEAD * dp + line / 2, line / 2)
        val box = Size(size.width - LEAD * dp - line, size.height - line)
        val round = CornerRadius(box.height / 2)
        drawRoundRect(Ink, at, box, round)
        drawRoundRect(Color.White, at, box, round, style = Stroke(line))
        // The moon: a disc with a bite taken by a second one.
        val x = (LEAD + 10f) * dp
        val y = middle - 8f * dp
        val moon = Path().apply {
            moveTo(x + 9f * dp, y + 1.5f * dp)
            cubicTo(x + 4.6f * dp, y + 0.9f * dp, x + 0.8f * dp, y + 4.2f * dp, x + 0.8f * dp, y + 8.4f * dp)
            cubicTo(x + 0.8f * dp, y + 12.4f * dp, x + 4f * dp, y + 15.4f * dp, x + 7.9f * dp, y + 15.4f * dp)
            cubicTo(x + 10.8f * dp, y + 15.4f * dp, x + 13.3f * dp, y + 13.7f * dp, x + 14.5f * dp, y + 11f * dp)
            cubicTo(x + 11.2f * dp, y + 11.6f * dp, x + 8f * dp, y + 9.6f * dp, x + 7.4f * dp, y + 6.4f * dp)
            cubicTo(x + 7f * dp, y + 4.6f * dp, x + 7.6f * dp, y + 2.8f * dp, x + 9f * dp, y + 1.5f * dp)
            close()
        }
        drawPath(moon, FuelLetterColor)
    }

    companion object {
        val Ink = Color(0xFF1B1A17)
        const val HEIGHT = 30f

        /** From the point on the road to the pill. */
        private const val LEAD = 16f

        /** From the edge of the pill to the text: the moon is in between. */
        private const val TEXT_START = 29f
        private const val END = 12f
    }
}
