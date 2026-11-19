package dev.orbit.launcher.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import dev.orbit.launcher.ui.IconShapes

/** Draws an app icon in a chosen shape. */
object IconRenderer {

    fun render(icon: Drawable, shape: IconShape, size: Int, reshapeLegacy: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val path = IconShapes.path(shape, size.toFloat())
        if (icon is AdaptiveIconDrawable) {
            // Adaptive layers are 108dp with the visible part in the middle 72dp: draw them 1.5×
            // the icon size, centred, and cut out our shape.
            canvas.clipPath(path)
            val inset = size / 4
            icon.background?.apply { setBounds(-inset, -inset, size + inset, size + inset); draw(canvas) }
            icon.foreground?.apply { setBounds(-inset, -inset, size + inset, size + inset); draw(canvas) }
        } else if (reshapeLegacy) {
            // Old-style icon: put it on a shaped white card so it matches the others.
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            val inner = (size * 0.7f).toInt()
            val off = (size - inner) / 2f
            canvas.drawBitmap(icon.toBitmap(inner, inner), off, off, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            icon.setBounds(0, 0, size, size)
            icon.draw(canvas)
        }
        return bmp
    }
}
