package io.github.kenny322.mono

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.widget.TextClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.UUID
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, MonoWidget::class.java)
        val store = StyleStore(this)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val configuring = intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        if (configuring) setResult(RESULT_CANCELED, result)
        val editing = id != AppWidgetManager.INVALID_APPWIDGET_ID
        if ((configuring || editing) && manager.getAppWidgetInfo(id)?.provider != provider) {
            finish()
            return
        }
        val initial = if (editing) store.widget(id) else store.draft()
        setContent {
            var savedStyle by rememberSaveable { mutableStateOf(initial.serialize()) }
            val style = remember(savedStyle) { WidgetStyle.read(savedStyle) }
            val existing = remember { manager.getAppWidgetIds(provider).sorted() }
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF101113), surface = Color(0xFF191B21),
                primary = Color(0xFFC7CFFF), onPrimary = Color(0xFF20284C),
                onSurface = Color(0xFFF2F2F6), onSurfaceVariant = Color(0xFFC2C4CF)
            )) {
                Editor(
                    style = style,
                    editing = editing,
                    widgets = if (editing) emptyList() else existing,
                    change = {
                        savedStyle = it.serialize()
                        if (!editing) store.saveDraft(it)
                    },
                    edit = { widgetId ->
                        startActivity(Intent(this, MainActivity::class.java)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                    },
                    apply = {
                        if (editing) {
                            store.saveWidget(id, style)
                            updateWidget(this, manager, id, style)
                            if (configuring) setResult(RESULT_OK, result)
                            finish()
                        } else {
                            store.saveDraft(style)
                            pinWidget(manager, provider, style)
                        }
                    }
                )
            }
        }
    }

    private fun pinWidget(manager: AppWidgetManager, provider: ComponentName, style: WidgetStyle) {
        val intent = Intent(this, PinWidgetReceiver::class.java)
            .setData(Uri.parse("mono://pin/${UUID.randomUUID()}"))
            .putExtra(EXTRA_STYLE, style.serialize())
        val callback = PendingIntent.getBroadcast(
            this, 0, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT
        )
        val requested = manager.isRequestPinAppWidgetSupported &&
            runCatching { manager.requestPinAppWidget(provider, null, callback) }.getOrDefault(false)
        if (!requested) {
            callback.cancel()
            Toast.makeText(this, "Удерживай рабочий стол, открой «Виджеты» и выбери MONO.", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun Editor(
    style: WidgetStyle,
    editing: Boolean,
    widgets: List<Int>,
    change: (WidgetStyle) -> Unit,
    edit: (Int) -> Unit,
    apply: () -> Unit
) {
    var lightPreview by rememberSaveable { mutableStateOf(false) }
    Scaffold { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("MONO", fontSize = 31.sp, letterSpacing = 4.sp, fontWeight = FontWeight.SemiBold)
            Text(if (editing) "Настройка виджета" else "Часы и календарь", style = MaterialTheme.typography.titleLarge)
            WidgetPreview(style, lightPreview)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Предпросмотр", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { lightPreview = !lightPreview }) {
                    Text(if (lightPreview) "Тёмный фон" else "Светлый фон")
                }
            }
            Button(onClick = apply, modifier = Modifier.fillMaxWidth()) {
                Text(if (editing) "Сохранить виджет" else "Добавить на рабочий стол")
            }
            if (widgets.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    widgets.forEachIndexed { index, id ->
                        TextButton(onClick = { edit(id) }) { Text("Виджет ${index + 1}") }
                    }
                }
            }
            HorizontalDivider()
            Text("Содержимое", style = MaterialTheme.typography.titleMedium)
            Toggle("Часы", style.clock, style.calendar) { change(style.copy(clock = it)) }
            Toggle("Календарь", style.calendar, style.clock) { change(style.copy(calendar = it)) }
            if (style.clock) Setting("Размер часов", style.size, 28..54, " sp") { change(style.copy(size = it)) }
            HorizontalDivider()
            Text("Оформление", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(style.glass, { change(style.copy(glass = true)) }, { Text("Стекло") })
                FilterChip(!style.glass, { change(style.copy(glass = false)) }, { Text("Прозрачный") })
            }
            if (style.glass) {
                Setting("Плотность стекла", style.opacity, 15..95, "%") { change(style.copy(opacity = it)) }
                Setting("Скругление", style.radius, 8..36, " dp") { change(style.copy(radius = it)) }
            }
            Text("Цвет текста", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ink.entries.forEach { ink ->
                    FilterChip(style.ink == ink, { change(style.copy(ink = ink)) }, { Text(ink.title) })
                }
            }
        }
    }
}

@Composable
private fun WidgetPreview(style: WidgetStyle, light: Boolean) {
    val colors = if (light) listOf(Color(0xFFCED3DC), Color(0xFF909BB7))
        else listOf(Color(0xFF252731), Color(0xFF121829), Color(0xFF101115))
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(192.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(colors)).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        val width = maxWidth.value.roundToInt().coerceAtLeast(110)
        val height = 114
        Box(Modifier.fillMaxWidth().height(height.dp), contentAlignment = Alignment.CenterStart) {
            if (style.glass) {
                val bitmap = remember(width, style.radius, style.opacity) { glassBitmap(width, height, style).asImageBitmap() }
                Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                if (style.clock) {
                    PreviewClock("h:mm a", "HH:mm", style.ink, if (width < 155) minOf(31, style.size) else style.size, true)
                }
                if (style.calendar) {
                    PreviewClock("EEEE, d MMMM", "EEEE, d MMMM", style.ink, if (style.clock) 13 else 17, false)
                }
            }
        }
    }
}

@Composable
private fun PreviewClock(format12: String, format24: String, ink: Ink, size: Int, clock: Boolean) {
    AndroidView(
        factory = { context ->
            TextClock(context).apply {
                format12Hour = format12
                format24Hour = format24
                typeface = Typeface.create(if (clock) "sans-serif-light" else "sans-serif", Typeface.NORMAL)
                includeFontPadding = false
                maxLines = if (clock) 1 else 2
            }
        },
        update = {
            it.setTextColor(ink.argb)
            it.textSize = size.toFloat()
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun Toggle(label: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Switch(checked = checked, onCheckedChange = change, enabled = !checked || enabled)
    }
}

@Composable
private fun Setting(label: String, value: Int, range: IntRange, unit: String, change: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text("$value$unit", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.toFloat(),
            valueRange = range.first.toFloat()..range.last.toFloat(),
            onValueChange = { change(it.roundToInt()) }
        )
    }
}
