package io.github.kenny322.mono

import android.graphics.Color as AndroidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale

private val colors = listOf(
    R.string.white to 0xFFF6F6FA.toInt(), R.string.silver to 0xFFCCD0D8.toInt(),
    R.string.graphite to 0xFF32343D.toInt(), R.string.black to 0xFF141417.toInt(),
    R.string.ice to 0xFFB7C7F8.toInt(), R.string.lavender to 0xFFCAB6E8.toInt(),
    R.string.sage to 0xFFA8C1AA.toInt(), R.string.sand to 0xFFE2C1A3.toInt()
)

@Composable
internal fun ColorSetting(label: String, argb: Int, choose: (Int) -> Unit) {
    var dialog by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        TextButton(onClick = { dialog = true }) { Text(stringResource(R.string.palette, hex(argb))) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        colors.forEach { (name, value) ->
            val swatchDescription = stringResource(name)
            Box(
                Modifier.size(37.dp).clip(CircleShape).background(Color(value))
                    .border(if (value == argb) 3.dp else 1.dp, if (value == argb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .semantics { contentDescription = swatchDescription }
                    .clickable(role = Role.Button) { choose(value) }
            )
        }
    }
    if (dialog) {
        Palette(label, argb, close = { dialog = false }) {
            choose(it)
            dialog = false
        }
    }
}

@Composable
private fun Palette(label: String, initial: Int, close: () -> Unit, choose: (Int) -> Unit) {
    val hsv = remember(initial) { FloatArray(3).also { AndroidColor.colorToHSV(initial, it) } }
    var hue by remember(initial) { mutableFloatStateOf(hsv[0]) }
    var saturation by remember(initial) { mutableFloatStateOf(hsv[1]) }
    var brightness by remember(initial) { mutableFloatStateOf(hsv[2]) }
    var code by remember(initial) { mutableStateOf(hex(initial)) }
    val chosen = parseHex(code)
    val fieldDescription = stringResource(R.string.saturation_brightness_field)

    fun update(nextHue: Float, nextSaturation: Float, nextBrightness: Float) {
        hue = nextHue
        saturation = nextSaturation
        brightness = nextBrightness
        code = hex(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
    }

    AlertDialog(
        onDismissRequest = close,
        title = { Text(label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                Canvas(
                    Modifier.fillMaxWidth().height(135.dp).clip(RoundedCornerShape(14.dp))
                        .semantics { contentDescription = fieldDescription }
                        .pointerInput(hue) {
                            detectTapGestures { point ->
                                update(hue, (point.x / size.width).coerceIn(0f, 1f),
                                    (1f - point.y / size.height).coerceIn(0f, 1f))
                            }
                        }
                        .pointerInput(hue) {
                            detectDragGestures { change, _ ->
                                update(hue, (change.position.x / size.width).coerceIn(0f, 1f),
                                    (1f - change.position.y / size.height).coerceIn(0f, 1f))
                            }
                        }
                ) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val marker = Offset((size.width * saturation).coerceIn(8f, size.width - 8f),
                        (size.height * (1f - brightness)).coerceIn(8f, size.height - 8f))
                    drawCircle(Color.Black, 7.dp.toPx(), marker, style = Stroke(3.dp.toPx()))
                    drawCircle(Color.White, 7.dp.toPx(), marker, style = Stroke(1.5.dp.toPx()))
                }
                Text(stringResource(R.string.hue), style = MaterialTheme.typography.bodyMedium)
                Slider(hue, { update(it, saturation, brightness) }, valueRange = 0f..359.99f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(chosen ?: initial)))
                    OutlinedTextField(code, { text ->
                        code = text.take(7).uppercase(Locale.ROOT)
                        parseHex(code)?.let {
                            val components = FloatArray(3)
                            AndroidColor.colorToHSV(it, components)
                            hue = components[0]
                            saturation = components[1]
                            brightness = components[2]
                        }
                    }, label = { Text("HEX") }, singleLine = true)
                }
            }
        },
        confirmButton = { TextButton(onClick = { chosen?.let(choose) }, enabled = chosen != null) { Text(stringResource(R.string.done)) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}

private fun hex(color: Int) = String.format(Locale.ROOT, "#%06X", 0xFFFFFF and color)

private fun parseHex(value: String): Int? {
    val stripped = value.removePrefix("#")
    if (stripped.length != 6 || stripped.any { it.digitToIntOrNull(16) == null }) return null
    return stripped.toIntOrNull(16)?.or(0xff000000.toInt())
}
