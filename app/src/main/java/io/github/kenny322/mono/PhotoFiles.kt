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

internal enum class StudioPhoto(val key: String, val title: Int, val drawable: Int) {
    PEAKS("builtin_peaks", R.string.photo_peaks, R.drawable.photo_peaks),
    CLOUDS("builtin_clouds", R.string.photo_clouds, R.drawable.photo_clouds),
    BLOSSOM("builtin_blossom", R.string.photo_blossom, R.drawable.photo_blossom),
    DAWN("builtin_dawn", R.string.photo_dawn, R.drawable.photo_dawn),
    MEADOW("builtin_meadow", R.string.photo_meadow, R.drawable.photo_meadow),
    COAST("builtin_coast", R.string.photo_coast, R.drawable.photo_coast),
    LAKE("builtin_lake", R.string.photo_lake, R.drawable.photo_lake),
    MIST("builtin_mist", R.string.photo_mist, R.drawable.photo_mist),
    DEW("builtin_dew", R.string.photo_dew, R.drawable.photo_dew),
    DUNES("builtin_dunes", R.string.photo_dunes, R.drawable.photo_dunes),
    RIDGE("builtin_ridge", R.string.photo_ridge, R.drawable.photo_himalaya),
    NIGHT("builtin_night", R.string.photo_orbit, R.drawable.photo_night),
    EARTH("builtin_earth", R.string.photo_earthrise, R.drawable.photo_earthrise);

    companion object {
        val photoWidget = entries.filterNot { it == EARTH }
        fun backgrounds(kind: WidgetKind): List<StudioPhoto> = when (kind) {
            WidgetKind.CLOCK -> listOf(NIGHT, DAWN, CLOUDS, MIST, DUNES)
            WidgetKind.WEATHER -> listOf(CLOUDS, DAWN, PEAKS, COAST, MIST)
            WidgetKind.SCHEDULE -> listOf(MIST, CLOUDS, LAKE, RIDGE, DUNES)
            WidgetKind.CALENDAR -> listOf(DAWN, BLOSSOM, MEADOW, PEAKS, LAKE)
            WidgetKind.PLAN -> listOf(MIST, DEW, LAKE, DUNES, CLOUDS)
            WidgetKind.NOTE -> listOf(BLOSSOM, MEADOW, DEW, DAWN, LAKE)
            WidgetKind.BOARD -> listOf(NIGHT, RIDGE, MIST, COAST, PEAKS)
            WidgetKind.PHOTO -> photoWidget
        }
    }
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
