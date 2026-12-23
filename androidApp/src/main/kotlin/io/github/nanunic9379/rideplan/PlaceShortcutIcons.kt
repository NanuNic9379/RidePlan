package io.github.nanunic9379.rideplan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.nanunic9379.rideplan.widget.WidgetIcon

/** The launcher icon of a place shortcut (#755): the pin the rider picked, in the app's orange on the widget tile colour. */
object PlaceShortcutIcons {
    private const val SIZE_PX = 216
    private const val BACKGROUND = 0xFFF6E4D8.toInt()
    private const val GLYPH = 0xFF9C4400.toInt()

    /** Adaptive, so the launcher crops it to its own shape; the glyph stays in the safe middle. */
    fun of(context: Context, iconKey: String): IconCompat {
        val bitmap = Bitmap.createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)
        val drawable = ContextCompat.getDrawable(context, WidgetIcon.ofPlace(iconKey).res)?.mutate()
        if (drawable != null) {
            val wrapped = DrawableCompat.wrap(drawable)
            DrawableCompat.setTint(wrapped, GLYPH)
            val inset = (SIZE_PX * 0.3f).toInt()
            wrapped.setBounds(inset, inset, SIZE_PX - inset, SIZE_PX - inset)
            wrapped.draw(canvas)
        }
        return IconCompat.createWithAdaptiveBitmap(bitmap)
    }
}
