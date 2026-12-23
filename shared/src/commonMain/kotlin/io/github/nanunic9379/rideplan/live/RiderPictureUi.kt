package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.ui.CapFontScale
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Colours behind the initials of riders without a picture: dark enough for white letters, and
 * none of them the rider's own blue or the route's orange. Chosen by [riderColorIndex].
 */
internal val FriendPalette = listOf(
    FriendColor,
    Color(0xFFAD1457),
    Color(0xFF00695C),
    Color(0xFF2E7D32),
    Color(0xFF5D4037),
    Color(0xFF455A64),
)

/** The stable colour of [nickname] in [FriendPalette]. */
fun riderColor(nickname: String): Color = FriendPalette[riderColorIndex(nickname, FriendPalette.size)]

/** "#RRGGBB" of [color], for the map style. */
internal fun Color.hex(): String {
    fun c(v: Float) = kotlin.math.round(v * 255).toInt().coerceIn(0, 255).toString(16).padStart(2, '0')
    return "#" + c(red) + c(green) + c(blue)
}

/** [picture] decoded once for the screen; null when there is none or it cannot be read. */
@Composable
fun rememberPictureBitmap(picture: RiderPicture?): ImageBitmap? =
    remember(picture) { picture?.let { runCatching { it.bytes.decodeToImageBitmap() }.getOrNull() } }

/**
 * A rider in a circle: their picture when they share one, otherwise their initials on their
 * colour ([riderColor]). The letters are part of a picture of fixed size: they do not follow large
 * text (#118).
 */
@Composable
fun RiderBadge(nickname: String, picture: RiderPicture?, size: Dp, modifier: Modifier = Modifier, faded: Boolean = false, colorSeed: String = nickname) {
    val bitmap = rememberPictureBitmap(picture)
    val m = modifier.size(size).alpha(if (faded) 0.45f else 1f)
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = m.clip(CircleShape))
    } else {
        Surface(shape = CircleShape, color = riderColor(colorSeed), contentColor = Color.White, modifier = m) {
            Box(contentAlignment = Alignment.Center) {
                val initials = riderInitials(nickname)
                val style = if (initials.length > 1 && size < 56.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge
                CapFontScale(1f) { Text(initials, style = style, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** A round picture with a white ring, for a friend's marker on the map. */
internal class RoundPicturePainter(private val image: ImageBitmap) : Painter() {
    override val intrinsicSize: Size get() = Size(image.width.toFloat(), image.height.toFloat())

    override fun DrawScope.onDraw() {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Color.White, r, c)
        val inner = r * 0.84f
        val clip = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, inner)) }
        clipPath(clip) {
            drawImage(
                image,
                dstOffset = androidx.compose.ui.unit.IntOffset((c.x - inner).toInt(), (c.y - inner).toInt()),
                dstSize = IntSize((inner * 2).toInt(), (inner * 2).toInt()),
            )
        }
    }
}
