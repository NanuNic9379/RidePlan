package io.github.nanunic9379.rideplan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.PhotoSpotPhotos
import io.github.nanunic9379.rideplan.personal.SpotImage
import io.github.nanunic9379.rideplan.personal.rememberSpotImage
import io.github.nanunic9379.rideplan.profile.PhotoSpot
import io.github.nanunic9379.rideplan.ride.pointsJson
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource

/** At most this many thumbnails are drawn at once; the other photo places keep the plain pin. */
internal const val MAX_SPOT_THUMBS = 12

/** Side in pixels of the picture kept for a marker: a map symbol never needs more. */
internal const val SPOT_THUMB_PX = 96

/** The photo places that get a thumbnail: the most recently saved ones, up to [MAX_SPOT_THUMBS]. */
internal fun spotsWithThumbs(places: List<PhotoSpot>): List<PhotoSpot> = places.filter { it.hasPhoto }.takeLast(MAX_SPOT_THUMBS)

/** The picture scaled down so its longer side fits [SPOT_THUMB_PX], centre-cropped to a square. */
internal fun squareThumb(source: ImageBitmap): ImageBitmap {
    val side = minOf(source.width, source.height)
    val out = ImageBitmap(SPOT_THUMB_PX, SPOT_THUMB_PX)
    val canvas = Canvas(out)
    canvas.drawImageRect(
        source,
        srcOffset = IntOffset((source.width - side) / 2, (source.height - side) / 2),
        srcSize = IntSize(side, side),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(SPOT_THUMB_PX, SPOT_THUMB_PX),
        paint = Paint().apply { isAntiAlias = true },
    )
    return out
}

/** The purple pin of a photo place with its picture in a rounded frame instead of the glyph. */
internal class SpotThumbPainter(private val picture: ImageBitmap) : Painter() {
    override val intrinsicSize: Size get() = Size(picture.width.toFloat(), picture.height.toFloat())

    override fun DrawScope.onDraw() {
        val sx = size.width / 48f
        val sy = size.height / 56f
        val pin = Path().apply {
            moveTo(24f * sx, 2f * sy)
            cubicTo(12.4f * sx, 2f * sy, 3f * sx, 11.4f * sy, 3f * sx, 23f * sy)
            cubicTo(3f * sx, 36.2f * sy, 24f * sx, 55f * sy, 24f * sx, 55f * sy)
            cubicTo(24f * sx, 55f * sy, 45f * sx, 36.2f * sy, 45f * sx, 23f * sy)
            cubicTo(45f * sx, 11.4f * sy, 35.6f * sx, 2f * sy, 24f * sx, 2f * sy)
            close()
        }
        drawPath(pin, Color(0xFFA63D83))
        val frame = Rect(Offset(9f * sx, 8f * sy), Size(30f * sx, 30f * sx))
        val round = CornerRadius(5f * sx)
        drawRoundRect(Color.White, frame.topLeft, frame.size, round)
        val inner = frame.deflate(2f * sx)
        clipPath(Path().apply { addRoundRect(RoundRect(inner, CornerRadius(3.5f * sx))) }) {
            drawImage(
                picture,
                dstOffset = IntOffset(inner.left.toInt(), inner.top.toInt()),
                dstSize = IntSize(inner.width.toInt(), inner.height.toInt()),
            )
        }
    }
}

/**
 * Thumbnails on the markers of photo places (#606): the picture, uploaded or linked, inside the purple
 * pin. Linked pictures only show while "Show photos from links" is on, otherwise the plain pin stays.
 * It is drawn over the plain pin of the same place, a little larger so it covers it.
 */
@Composable
internal fun SpotThumbLayers(places: List<PhotoSpot>, photos: PhotoSpotPhotos?, linkedImages: Boolean) {
    if (photos == null) return
    spotsWithThumbs(places).forEach { spot -> key(spot.id) { SpotThumbLayer(spot, photos, linkedImages) } }
}

@Composable
private fun SpotThumbLayer(spot: PhotoSpot, photos: PhotoSpotPhotos, linkedImages: Boolean) {
    val ready = rememberSpotImage(spot, photos, linkedImages) as? SpotImage.Ready ?: return
    val thumb = remember(ready.bitmap) { squareThumb(ready.bitmap) }
    val painter = remember(thumb) { SpotThumbPainter(thumb) }
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(pointsJson(listOf(spot.point))))
    SymbolLayer(
        id = "photo-spot-thumb-${spot.id}",
        source = source,
        iconImage = image(painter, size = DpSize(56.dp, 65.dp)),
        iconAnchor = const(SymbolAnchor.Bottom),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
    )
}
