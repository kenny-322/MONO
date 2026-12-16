package io.github.kenny322.mono

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.widget.RemoteViews
import kotlin.math.roundToInt

internal const val MOTION_MIN_SPEED = 25
internal const val MOTION_MAX_SPEED = 200
private const val MOTION_FRAMES_PER_SECOND = 15

private val surfFrames = intArrayOf(
    R.drawable.motion_surf_00, R.drawable.motion_surf_01, R.drawable.motion_surf_02,
    R.drawable.motion_surf_03, R.drawable.motion_surf_04, R.drawable.motion_surf_05,
    R.drawable.motion_surf_06, R.drawable.motion_surf_07, R.drawable.motion_surf_08,
    R.drawable.motion_surf_09, R.drawable.motion_surf_10, R.drawable.motion_surf_11,
    R.drawable.motion_surf_12, R.drawable.motion_surf_13, R.drawable.motion_surf_14,
    R.drawable.motion_surf_15, R.drawable.motion_surf_16, R.drawable.motion_surf_17,
    R.drawable.motion_surf_18, R.drawable.motion_surf_19, R.drawable.motion_surf_20,
    R.drawable.motion_surf_21, R.drawable.motion_surf_22, R.drawable.motion_surf_23,
    R.drawable.motion_surf_24, R.drawable.motion_surf_25, R.drawable.motion_surf_26,
    R.drawable.motion_surf_27, R.drawable.motion_surf_28, R.drawable.motion_surf_29
)

internal fun motionPhotoViews(context: Context, style: WidgetStyle, width: Int, height: Int, id: Int?): RemoteViews {
    val matte = widgetSurface(context, width, height, style.copy(border = false), photo = null)
    val border = if (style.border) {
        widgetSurface(context, width, height, style.copy(backdrop = Backdrop.CLEAR), photo = null)
    } else null
    val frameLayout = if (style.photoFit == PhotoFit.FILL) R.layout.widget_motion_frame_fill else R.layout.widget_motion_frame_fit
    val speed = style.motionSpeed.coerceIn(MOTION_MIN_SPEED, MOTION_MAX_SPEED)
    val frameInterval = (100_000.0 / (MOTION_FRAMES_PER_SECOND * speed)).roundToInt()
    val shade = Color.argb((style.photoShade * 2.55f).roundToInt(), 0, 0, 0)

    return RemoteViews(context.packageName, R.layout.widget_motion_photo).apply {
        show(R.id.motion_matte, matte != null)
        if (matte != null) setImageViewBitmap(R.id.motion_matte, matte)
        show(R.id.motion_border, border != null)
        if (border != null) setImageViewBitmap(R.id.motion_border, border)

        setViewOutlinePreferredRadius(R.id.motion_flipper, style.radius.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        setInt(R.id.motion_flipper, "setFlipInterval", frameInterval)
        setContentDescription(R.id.motion_flipper, "Серый прибой")
        removeAllViews(R.id.motion_flipper)
        surfFrames.forEach { frame ->
            val child = RemoteViews(context.packageName, frameLayout).apply {
                setImageViewResource(R.id.motion_frame, frame)
                if (style.photoShade > 0) setInt(R.id.motion_frame, "setColorFilter", shade)
            }
            addView(R.id.motion_flipper, child)
        }
        setDisplayedChild(R.id.motion_flipper, 0)
        if (id != null) setOnClickPendingIntent(R.id.widget_root, widgetEditorIntent(context, id))
    }
}
