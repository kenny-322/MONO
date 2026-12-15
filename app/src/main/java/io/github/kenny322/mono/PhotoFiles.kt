package io.github.kenny322.mono

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class PhotoFiles(private val context: Context) {
    private val directory get() = File(context.filesDir, "widget_photos")

    fun import(uri: Uri): String {
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create photo directory")
        val key = UUID.randomUUID().toString()
        val file = File(directory, key)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Photo unavailable")
            input.use { source -> file.outputStream().use { source.copyTo(it) } }
            val probe = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, _, _ ->
                decoder.setTargetSize(1, 1)
            }
            probe.recycle()
            return key
        } catch (failure: Exception) {
            file.delete()
            throw failure
        }
    }

    fun decode(key: String, width: Int, height: Int, fit: PhotoFit): Bitmap? {
        if (!photoName.matches(key)) return null
        return runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(directory, key))) { decoder, info, _ ->
                val w = info.size.width.toDouble()
                val h = info.size.height.toDouble()
                val requested = when (fit) {
                    PhotoFit.FILL -> maxOf(width / w, height / h)
                    PhotoFit.FIT -> minOf(width / w, height / h)
                }
                // Bound panorama and high resolution allocations before decoding.
                val scale = min(1.0, min(requested, sqrt(2_000_000.0 / (w * h))))
                decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
    }
}
