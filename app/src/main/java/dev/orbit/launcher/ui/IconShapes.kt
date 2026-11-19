package dev.orbit.launcher.ui

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.orbit.launcher.data.IconShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Icon outlines, as paths in a [size] × [size] square. */
object IconShapes {

    fun path(shape: IconShape, size: Float): Path {
        val p = Path()
        val r = size / 2f
        when (shape) {
            IconShape.SYSTEM, IconShape.CIRCLE -> p.addCircle(r, r, r, Path.Direction.CW)
            IconShape.SQUARE -> p.addRect(0f, 0f, size, size, Path.Direction.CW)
            IconShape.ROUNDED_SQUARE -> p.addRoundRect(RectF(0f, 0f, size, size), size * 0.22f, size * 0.22f, Path.Direction.CW)
            IconShape.SQUIRCLE -> superellipse(p, size, 4.0)
            IconShape.TEARDROP -> {
                // A circle whose bottom-right corner is square.
                val k = size * 0.12f
                p.addRoundRect(
                    RectF(0f, 0f, size, size),
                    floatArrayOf(r, r, r, r, k, k, r, r),
                    Path.Direction.CW,
                )
            }
            IconShape.PEBBLE -> {
                // A soft, slightly irregular rounded square.
                p.addRoundRect(
                    RectF(0f, 0f, size, size),
                    floatArrayOf(size * 0.45f, size * 0.4f, size * 0.38f, size * 0.45f, size * 0.42f, size * 0.38f, size * 0.4f, size * 0.42f),
                    Path.Direction.CW,
                )
            }
            IconShape.HEXAGON -> {
                for (i in 0 until 6) {
                    val a = PI / 3 * i - PI / 2
                    val x = (r + r * cos(a)).toFloat()
                    val y = (r + r * sin(a)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                // Round the corners a little.
                val m = Matrix()
                m.setScale(1f, 1f)
                p.transform(m)
            }
        }
        return p
    }

    private fun superellipse(p: Path, size: Float, n: Double) {
        val r = size / 2.0
        val steps = 96
        for (i in 0..steps) {
            val t = 2 * PI * i / steps
            val c = cos(t)
            val s = sin(t)
            val x = r + r * sign(c) * abs(c).pow(2 / n)
            val y = r + r * sign(s) * abs(s).pow(2 / n)
            if (i == 0) p.moveTo(x.toFloat(), y.toFloat()) else p.lineTo(x.toFloat(), y.toFloat())
        }
        p.close()
    }

    /** The same outline as a Compose [Shape], for backgrounds and clipping. */
    fun composeShape(shape: IconShape): Shape = when (shape) {
        IconShape.SYSTEM, IconShape.CIRCLE -> CircleShape
        IconShape.SQUARE -> RectangleShape
        IconShape.ROUNDED_SQUARE -> RoundedCornerShape(22)
        else -> PathShape(shape)
    }

    private class PathShape(private val shape: IconShape) : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val side = minOf(size.width, size.height)
            val path = path(shape, side)
            if (size.width != size.height) {
                val m = Matrix()
                m.setScale(size.width / side, size.height / side)
                path.transform(m)
            }
            return Outline.Generic(path.asComposePath())
        }

        override fun equals(other: Any?) = other is PathShape && other.shape == shape
        override fun hashCode() = shape.hashCode()
    }
}
