package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import io.github.nanunic9379.rideplan.profile.JobGroup
import io.github.nanunic9379.rideplan.profile.MaintenanceJob
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The colours of a job's tile (#logbook): the tint of its group (engine = the accent, drive and
 * brakes and tires = the cool tone, the rest = green, like the tiles of the riding modes), the
 * white shapes with a darker outline, and the label.
 */
internal class JobLook(val background: Color, val fill: Color, val ink: Color, val label: Color)

@Composable
internal fun jobLook(job: MaintenanceJob): JobLook {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // One tint per group, background, drawing and label from the same family.
    return when (job.group) {
        JobGroup.ENGINE -> if (dark) JobLook(Color(0xFF3A2C22), Color(0xFF4A3A2E), Color(0xFFB07A55), Color(0xFFF5DCC8))
        else JobLook(Color(0xFFF5E1CF), Color.White, Color(0xFFC98A5C), Color(0xFF5A2A00))
        JobGroup.CHASSIS -> if (dark) JobLook(Color(0xFF2A3840), Color(0xFF3B4D56), Color(0xFF6E8794), Color(0xFFD3E1E9))
        else JobLook(Color(0xFFDDE5EA), Color.White, Color(0xFF7F97A4), Color(0xFF1D3440))
        JobGroup.OTHER -> if (dark) JobLook(Color(0xFF2B3224), Color(0xFF3F4A35), Color(0xFF8FA578), Color(0xFFDDE8CF))
        else JobLook(Color(0xFFE6EBDF), Color.White, Color(0xFF93AA7C), Color(0xFF1F2A14))
    }
}

/** A drawing is made on a 104 x 56 grid. */
private const val ART_W = 104f
private const val ART_H = 56f

/**
 * The tinted background of a job with its drawing centred in the box [artTop] px from the top,
 * [widthFraction] of the width wide (never taller than the space under [artTop]).
 */
internal fun DrawScope.drawJobTile(job: MaintenanceJob, look: JobLook, artTop: Float, widthFraction: Float) {
    drawRect(look.background)
    val factor = min(size.width * widthFraction / ART_W, (size.height - maxOf(artTop, 0f)) / ART_H)
    // A negative [artTop] centres the drawing vertically.
    val top = if (artTop < 0f) (size.height - ART_H * factor) / 2f else artTop
    withTransform({
        translate((size.width - ART_W * factor) / 2f, top)
        scale(factor, factor, pivot = Offset.Zero)
    }) { drawJobArt(job, look) }
}

/** A small tinted square with the drawing of [job], for the list of jobs of the second step. */
@Composable
internal fun JobArtBox(job: MaintenanceJob, modifier: Modifier) {
    val look = jobLook(job)
    Canvas(modifier) { drawJobTile(job, look, artTop = -1f, widthFraction = 0.9f) }
}

/** The drawing of [job]: simple shapes, white with an outline, like the road of the mode tiles. */
internal fun DrawScope.drawJobArt(job: MaintenanceJob, look: JobLook) {
    val pen = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun solid(p: Path) { drawPath(p, look.fill); drawPath(p, look.ink, style = pen) }
    fun seg(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(look.ink, Offset(x1, y1), Offset(x2, y2), strokeWidth = 3f, cap = StrokeCap.Round)
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
        solid(Path().apply { addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(r))) })
    fun circle(cx: Float, cy: Float, r: Float, filled: Boolean = true) {
        if (filled) drawCircle(look.fill, r, Offset(cx, cy))
        drawCircle(look.ink, r, Offset(cx, cy), style = pen)
    }
    fun poly(vararg v: Float, closed: Boolean = true, filled: Boolean = true) {
        val p = Path().apply {
            moveTo(v[0], v[1])
            var i = 2
            while (i < v.size) { lineTo(v[i], v[i + 1]); i += 2 }
            if (closed) close()
        }
        if (filled) solid(p) else drawPath(p, look.ink, style = pen)
    }
    fun spokes(cx: Float, cy: Float, from: Float, to: Float, count: Int) {
        for (k in 0 until count) {
            val a = 2 * PI * k / count
            seg(cx + from * cos(a).toFloat(), cy + from * sin(a).toFloat(), cx + to * cos(a).toFloat(), cy + to * sin(a).toFloat())
        }
    }
    when (job) {
        // An oil can and a drop.
        MaintenanceJob.OIL -> {
            poly(30f, 24f, 64f, 24f, 74f, 16f, 80f, 20f, 70f, 32f, 70f, 50f, 30f, 50f)
            poly(38f, 24f, 38f, 18f, 50f, 18f, 50f, 24f, closed = false, filled = false)
            solid(Path().apply {
                moveTo(86f, 34f)
                quadraticTo(91f, 41f, 91f, 44f)
                arcTo(Rect(81f, 39f, 91f, 49f), 0f, 180f, false)
                quadraticTo(81f, 41f, 86f, 34f)
                close()
            })
        }
        // A filter can with ribs.
        MaintenanceJob.OIL_FILTER -> {
            box(34f, 12f, 34f, 38f, 6f)
            seg(34f, 22f, 68f, 22f)
            seg(42f, 30f, 42f, 42f); seg(51f, 30f, 51f, 42f); seg(60f, 30f, 60f, 42f)
        }
        // A pleated panel filter.
        MaintenanceJob.AIR_FILTER -> {
            box(22f, 16f, 62f, 30f, 4f)
            poly(28f, 20f, 34f, 42f, 40f, 20f, 46f, 42f, 52f, 20f, 58f, 42f, 64f, 20f, 70f, 42f, 76f, 20f, closed = false, filled = false)
        }
        // A spark plug: terminal, ceramic, nut, thread, electrode.
        MaintenanceJob.SPARK_PLUGS -> {
            seg(52f, 3f, 52f, 9f)
            box(45f, 9f, 14f, 18f, 4f)
            box(41f, 27f, 22f, 8f, 2f)
            box(46f, 35f, 12f, 11f, 1f)
            seg(46f, 40f, 58f, 40f)
            poly(52f, 46f, 52f, 52f, 58f, 52f, closed = false, filled = false)
        }
        // A valve: stem and mushroom head.
        MaintenanceJob.VALVES -> {
            box(49f, 4f, 6f, 30f, 2f)
            solid(Path().apply {
                moveTo(26f, 44f)
                cubicTo(38f, 30f, 66f, 30f, 78f, 44f)
                lineTo(72f, 50f); lineTo(32f, 50f)
                close()
            })
        }
        // A thermometer.
        MaintenanceJob.COOLANT -> {
            circle(50f, 43f, 8f)
            box(44f, 5f, 12f, 34f, 6f)
            seg(50f, 16f, 50f, 42f)
            seg(61f, 12f, 67f, 12f); seg(61f, 20f, 67f, 20f); seg(61f, 28f, 67f, 28f)
        }
        // Four links.
        MaintenanceJob.CHAIN -> {
            box(14f, 22f, 24f, 16f, 8f)
            box(34f, 24f, 24f, 12f, 6f)
            box(54f, 22f, 24f, 16f, 8f)
            box(74f, 24f, 24f, 12f, 6f)
        }
        // A shaft with a joint at each end.
        MaintenanceJob.SHAFT -> {
            box(36f, 24f, 32f, 8f, 3f)
            circle(30f, 28f, 9f); circle(30f, 28f, 3f)
            circle(74f, 28f, 9f); circle(74f, 28f, 3f)
        }
        // Two gears that meet.
        MaintenanceJob.GEARBOX -> {
            spokes(38f, 28f, 12f, 18f, 8)
            circle(38f, 28f, 13f, filled = false); circle(38f, 28f, 4f)
            spokes(70f, 28f, 9f, 14f, 8)
            circle(70f, 28f, 10f, filled = false); circle(70f, 28f, 3f)
        }
        // A belt round two pulleys.
        MaintenanceJob.BELT -> {
            drawPath(Path().apply { addRoundRect(RoundRect(22f, 12f, 82f, 44f, CornerRadius(16f))) }, look.ink, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            circle(38f, 28f, 7f); circle(66f, 28f, 7f)
        }
        // A clutch plate: ring, hub and spokes.
        MaintenanceJob.CLUTCH -> {
            circle(52f, 28f, 21f)
            circle(52f, 28f, 13f, filled = false)
            spokes(52f, 28f, 4f, 13f, 6)
            circle(52f, 28f, 4f)
        }
        // Two pads and the caliper bridge.
        MaintenanceJob.BRAKE_PADS -> {
            box(26f, 12f, 20f, 34f, 4f)
            box(58f, 12f, 20f, 34f, 4f)
            seg(46f, 29f, 58f, 29f)
            seg(32f, 20f, 40f, 20f); seg(64f, 20f, 72f, 20f)
        }
        // A reservoir with its cap and the fluid level.
        MaintenanceJob.BRAKE_FLUID -> {
            box(34f, 16f, 36f, 34f, 5f)
            box(41f, 8f, 22f, 8f, 2f)
            seg(34f, 30f, 70f, 30f)
        }
        // A drilled disc.
        MaintenanceJob.BRAKE_DISCS -> {
            circle(52f, 28f, 21f)
            circle(52f, 28f, 7f)
            for (k in 0 until 6) {
                val a = 2 * PI * k / 6
                circle(52f + 14f * cos(a).toFloat(), 28f + 14f * sin(a).toFloat(), 1.6f, filled = false)
            }
        }
        // A tyre: tread, sidewall, hub.
        MaintenanceJob.TYRES -> {
            circle(52f, 28f, 22f)
            circle(52f, 28f, 12f, filled = false)
            circle(52f, 28f, 3f)
            spokes(52f, 28f, 22f, 26f, 12)
        }
        // Fork legs under the triple clamp.
        MaintenanceJob.FORK -> {
            box(32f, 6f, 40f, 8f, 3f)
            box(36f, 14f, 10f, 18f, 3f); box(58f, 14f, 10f, 18f, 3f)
            box(39f, 32f, 4f, 18f, 2f); box(61f, 32f, 4f, 18f, 2f)
        }
        // A battery with its terminals and the plus and minus marks.
        MaintenanceJob.BATTERY -> {
            box(26f, 16f, 52f, 32f, 4f)
            box(34f, 10f, 10f, 6f, 1f); box(60f, 10f, 10f, 6f, 1f)
            seg(34f, 32f, 46f, 32f); seg(40f, 26f, 40f, 38f)
            seg(58f, 32f, 70f, 32f)
        }
        // A document with a tick.
        MaintenanceJob.INSPECTION -> {
            poly(34f, 8f, 62f, 8f, 72f, 18f, 72f, 52f, 34f, 52f)
            seg(42f, 22f, 62f, 22f); seg(42f, 30f, 62f, 30f)
            poly(44f, 42f, 49f, 47f, 59f, 37f, closed = false, filled = false)
        }
        // A shield with a tick.
        MaintenanceJob.INSURANCE -> {
            poly(52f, 6f, 72f, 14f, 72f, 32f, 52f, 52f, 32f, 32f, 32f, 14f)
            poly(43f, 29f, 50f, 36f, 62f, 22f, closed = false, filled = false)
        }
        // A coin with a bar: a tax stamp.
        MaintenanceJob.ROAD_TAX -> {
            circle(52f, 28f, 22f)
            circle(52f, 28f, 14f, filled = false)
            seg(44f, 28f, 60f, 28f)
        }
    }
}
