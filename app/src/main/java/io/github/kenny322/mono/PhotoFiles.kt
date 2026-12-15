package io.github.kenny322.mono

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal enum class StudioPhoto(val key: String, val title: String, val drawable: Int) {
    RIDGE("builtin_ridge", "Горный рельеф", R.drawable.photo_himalaya),
    NIGHT("builtin_night", "Ночная орбита", R.drawable.photo_night),
    EARTH("builtin_earth", "Восход Земли", R.drawable.photo_earthrise)
}

internal fun isPhotoKey(key: String) = photoName.matches(key) || StudioPhoto.entries.any { it.key == key }

internal class PhotoFiles(private val context: Context) {
    private val directory get() = File(context.filesDir, "widget_photos")

    fun import(uri: Uri): String {
        if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory) throw IOException("Could not create photo directory")
        val key = UUID.randomUUID().toString()
        val file = File(directory, key)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Photo unavailable")
            input.use { source -> file.outputStream().use { source.copyTo(it) } }
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, _, _ ->
                decoder.setTargetSize(1, 1)
            }.recycle()
            return key
        } catch (failure: Exception) {
            file.delete()
            throw failure
        }
    }

    fun date(key: String): String? {
        if (!photoName.matches(key)) return null
        return runCatching {
            val exif = ExifInterface(File(directory, key).absolutePath)
            val date = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.take(10) ?: return null
            LocalDate.parse(date, DateTimeFormatter.ofPattern("uuuu:MM:dd"))
                .format(DateTimeFormatter.ofPattern("dd.MM.uuuu"))
        }.getOrNull()
    }

    fun decode(key: String, width: Int, height: Int, fit: PhotoFit): Bitmap? {
        if (!isPhotoKey(key)) return null
        return runCatching {
            val builtIn = StudioPhoto.entries.find { it.key == key }
            val source = if (builtIn != null) ImageDecoder.createSource(context.resources, builtIn.drawable)
                else ImageDecoder.createSource(File(directory, key))
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width.toDouble()
                val h = info.size.height.toDouble()
                val requested = when (fit) {
                    PhotoFit.FILL -> maxOf(width / w, height / h)
                    PhotoFit.FIT -> minOf(width / w, height / h)
                }
                val scale = min(1.0, min(requested, sqrt(2_000_000.0 / (w * h))))
                decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
    }
}
