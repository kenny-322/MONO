package io.github.kenny322.mono

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal fun widgetSurface(context: Context, widthDp: Int, heightDp: Int, style: WidgetStyle, photo: String?): Bitmap? {
    if (photo == null && style.backdrop == Backdrop.CLEAR && !style.border) return null
    val metrics = context.resources.displayMetrics
    val pixelBudget = min(1_100_000f, metrics.widthPixels * metrics.heightPixels * .60f)
    val scale = min(metrics.density, sqrt(pixelBudget / (widthDp * heightDp.toFloat())))
    val width = (widthDp * scale).roundToInt().coerceAtLeast(2)
    val height = (heightDp * scale).roundToInt().coerceAtLeast(2)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val stroke = scale.coerceAtLeast(1f)
    val radius = min(style.radius * scale, min(width, height) / 2f)
    val frame = RectF(0f, 0f, width.toFloat(), height.toFloat())
    val outline = RectF(stroke / 2, stroke / 2, width - stroke / 2, height - stroke / 2)
    fun tinted(strength: Float, r: Int, g: Int, b: Int) =
        Color.argb((style.opacity * 2.55f * strength).roundToInt(), r, g, b)
    when (style.backdrop) {
        Backdrop.SOLID -> {
            paint.color = style.adjustedBackground
            paint.alpha = (style.opacity * 2.55f).roundToInt()
            canvas.drawRoundRect(frame, radius, radius, paint)
        }
        Backdrop.GLASS -> {
            paint.shader = LinearGradient(
                0f, 0f, width * .18f, height.toFloat(),
                intArrayOf(tinted(.90f, 74, 75, 80), tinted(.95f, 45, 46, 51), tinted(.91f, 29, 30, 35)),
                floatArrayOf(0f, .52f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(frame, radius, radius, paint)
            paint.shader = RadialGradient(
                width * .23f, 0f, width * .80f,
                intArrayOf(tinted(.19f, 221, 225, 238), Color.TRANSPARENT), null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(frame, radius, radius, paint)
        }
        Backdrop.CLEAR -> Unit
    }
    photo?.let { PhotoFiles(context).decode(it, width, height, style.photoFit) }?.let { image ->
        val ratio = when (style.photoFit) {
            PhotoFit.FILL -> maxOf(width.toFloat() / image.width, height.toFloat() / image.height)
            PhotoFit.FIT -> minOf(width.toFloat() / image.width, height.toFloat() / image.height)
        }
        val left = (width - image.width * ratio) / 2f
        val top = (height - image.height * ratio) / 2f
        val target = RectF(left, top, width - left, height - top)
        canvas.save()
        val clip = Path().apply { addRoundRect(frame, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        paint.shader = null
        paint.alpha = 255
        canvas.drawBitmap(image, null, target, paint)
        if (style.photoShade > 0) {
            paint.color = Color.argb((style.photoShade * 2.55f).roundToInt(), 0, 0, 0)
            canvas.drawRect(target, paint)
        }
        canvas.restore()
        image.recycle()
    }
    if (style.border) {
        paint.style = Paint.Style.STROKE
        paint.alpha = 255
        paint.strokeWidth = stroke
        paint.shader = LinearGradient(
            0f, 0f, width * .46f, height.toFloat(),
            intArrayOf(0x7affffff, 0x26ffffff, 0x52dbe0ef),
            floatArrayOf(0f, .56f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(outline, radius, radius, paint)
    }
    return bitmap
}
