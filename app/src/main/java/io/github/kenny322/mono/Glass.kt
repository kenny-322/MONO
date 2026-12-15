package io.github.kenny322.mono

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.min
import kotlin.math.roundToInt

internal fun glassBitmap(widthDp: Int, heightDp: Int, style: WidgetStyle): Bitmap {
    // Limit bitmap memory even when the launcher offers a full width widget.
    val scale = min(1.6f, 600f / maxOf(widthDp, heightDp))
    val width = (widthDp * scale).roundToInt().coerceAtLeast(2)
    val height = (heightDp * scale).roundToInt().coerceAtLeast(2)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val radius = min(style.radius * scale, height / 2f)
    val stroke = scale.coerceAtLeast(1f)
    val rect = RectF(stroke / 2, stroke / 2, width - stroke / 2, height - stroke / 2)
    fun tinted(strength: Float, r: Int, g: Int, b: Int) =
        Color.argb((style.opacity * 2.55f * strength).roundToInt(), r, g, b)
    paint.shader = LinearGradient(
        0f, 0f, width * .18f, height.toFloat(),
        intArrayOf(tinted(.90f, 66, 67, 74), tinted(.95f, 47, 47, 53), tinted(.91f, 36, 37, 45)),
        floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP
    )
    canvas.drawRoundRect(rect, radius, radius, paint)
    paint.shader = RadialGradient(
        width * .77f, height * .02f, width * .70f,
        intArrayOf(tinted(.34f, 112, 121, 186), Color.TRANSPARENT),
        null, Shader.TileMode.CLAMP
    )
    canvas.drawRoundRect(rect, radius, radius, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.shader = LinearGradient(
        0f, 0f, width * .35f, height.toFloat(),
        intArrayOf(tinted(.57f, 255, 255, 255), tinted(.17f, 255, 255, 255), tinted(.31f, 219, 224, 255)),
        floatArrayOf(0f, .60f, 1f), Shader.TileMode.CLAMP
    )
    canvas.drawRoundRect(rect, radius, radius, paint)
    return bitmap
}
