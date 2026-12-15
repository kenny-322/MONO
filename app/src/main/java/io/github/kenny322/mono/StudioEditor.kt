package io.github.kenny322.mono

import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun StudioEditor(
    style: WidgetStyle,
    editing: Boolean,
    change: (WidgetStyle) -> Unit,
    close: () -> Unit,
    savePreset: () -> Unit,
    apply: () -> Unit
) {
    val context = LocalContext.current
    val currentStyle by rememberUpdatedState(style)
    val currentChange by rememberUpdatedState(change)
    var appearance by rememberSaveable { mutableStateOf(false) }
    var previewSize by rememberSaveable { mutableStateOf(style.format) }
    var light by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            importing = true
            scope.launch {
                try {
                    val key = withContext(Dispatchers.IO) { PhotoFiles(context.applicationContext).import(uri) }
                    currentChange(currentStyle.copy(photo = key))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(context, "Не удалось открыть фото. Выбери другое изображение.", Toast.LENGTH_LONG).show()
                } finally {
                    importing = false
                }
            }
        }
    }
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.background(studioBackground),
        bottomBar = {
            Box(Modifier.fillMaxWidth().background(Color(0xEE1A1B20))
                .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Button(
                    onClick = apply,
                    colors = studioButtonColors(),
                    enabled = !importing && (style.kind != WidgetKind.PHOTO || style.photo != null),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (editing) "Сохранить виджет" else "Добавить на рабочий стол")
                }
            }
        }
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = close) { Text("‹ Назад") }
                Text(style.kind.title, Modifier.weight(1f).padding(start = 4.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(previewBackdrop(light)).padding(horizontal = 8.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center) {
                val width = minOf(previewSize.width, maxWidth.value.roundToInt())
                if (style.kind == WidgetKind.PHOTO && style.photo == null) {
                    Box(Modifier.width(width.dp).height(previewSize.height.dp), contentAlignment = Alignment.Center) {
                        Text("Выбери фото", color = if (light) Color(0xFF22232A) else Color(0xFFEDEDF0))
                    }
                } else {
                    LivePreview(style, width, previewSize.height)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Предпросмотр", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { light = !light }) { Text(if (light) "Тёмный фон" else "Светлый фон") }
            }
            ChoiceRow(WidgetSize.entries, previewSize, WidgetSize::title) {
                previewSize = it
                if (!editing) change(style.copy(format = it))
            }
            if (editing) {
                Text("Размер установленного виджета меняется на рабочем столе. Здесь можно примерить разные размеры.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!appearance, { appearance = false }, { Text("Содержимое") })
                FilterChip(appearance, { appearance = true }, { Text("Оформление") })
            }
            if (appearance) {
                Appearance(style, change)
            } else {
                Contents(style, change, importing) {
                    chooser.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            TextButton(
                onClick = savePreset,
                enabled = !importing && (style.kind != WidgetKind.PHOTO || style.photo != null)
            ) { Text("Сохранить как шаблон") }
        }
    }
}

private fun previewBackdrop(light: Boolean) = Brush.linearGradient(
    if (light) listOf(Color(0xFFDBDBE2), Color(0xFF9C9EAA))
    else listOf(Color(0xFF42444E), Color(0xFF18191E), Color(0xFF252731))
)

@Composable
private fun LivePreview(style: WidgetStyle, width: Int, height: Int) {
    val context = LocalContext.current
    val result by produceState<RemoteViews?>(null, style, width, height) {
        // Coalesce slider changes before decoding photos or building a new preview surface.
        delay(45)
        value = withContext(Dispatchers.IO) { widgetViews(context, style, width.coerceAtLeast(90), height) }
    }
    val density = LocalDensity.current
    val widthPx = with(density) { width.dp.roundToPx() }
    val heightPx = with(density) { height.dp.roundToPx() }
    AndroidView(
        factory = { FrameLayout(it) },
        modifier = Modifier.width(width.dp).height(height.dp),
        update = { host ->
            val views = result
            if (views != null && host.tag !== views) {
                val widget = views.apply(context, host)
                host.removeAllViews()
                host.addView(widget, FrameLayout.LayoutParams(widthPx, heightPx))
                host.tag = views
            }
        }
    )
}

@Composable
private fun Contents(style: WidgetStyle, change: (WidgetStyle) -> Unit, importing: Boolean, pick: () -> Unit) {
    var itemText by rememberSaveable { mutableStateOf("") }
    GlassPanel {
        OutlinedTextField(
            value = style.title, onValueChange = { change(style.copy(title = it.take(40))) },
            label = { Text("Название виджета") }, placeholder = { Text(style.kind.title) },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        when (style.kind) {
            WidgetKind.CLOCK, WidgetKind.BOARD -> {
                SettingCheck("Часы", style.clock) {
                    if (style.kind == WidgetKind.BOARD || it || style.calendar) change(style.copy(clock = it))
                }
                SettingCheck("Дата", style.calendar) {
                    if (style.kind == WidgetKind.BOARD || it || style.clock) change(style.copy(calendar = it))
                }
            }
            WidgetKind.CALENDAR -> Text("Календарь показывает день недели, число и месяц.")
            WidgetKind.NOTE, WidgetKind.PLAN, WidgetKind.PHOTO -> Unit
        }
        if (style.calendar && style.kind in listOf(WidgetKind.CALENDAR, WidgetKind.BOARD)) {
            SettingCheck("Сетка месяца на большом виджете", style.monthGrid) { change(style.copy(monthGrid = it)) }
        }
        if (style.kind == WidgetKind.PHOTO) {
            Button(onClick = pick, enabled = !importing, colors = studioButtonColors()) {
                Text(if (importing) "Открываю фото…" else if (style.photo == null) "Выбрать фото" else "Заменить фото")
            }
            ChoiceRow(PhotoFit.entries, style.photoFit, PhotoFit::title) { change(style.copy(photoFit = it)) }
            Text("«Заполнить» обрезает края, «Целиком» сохраняет весь кадр.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (style.kind == WidgetKind.NOTE || style.kind == WidgetKind.BOARD) {
            OutlinedTextField(style.note, { change(style.copy(note = it.take(1600))) },
                label = { Text("Текст заметки") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
        }
        if (style.kind == WidgetKind.PLAN || style.kind == WidgetKind.BOARD) {
            Text("План на сегодня", style = MaterialTheme.typography.titleMedium)
            if (style.tasks.isNotEmpty()) {
                style.tasks.forEach { item ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(item.done, { done ->
                            change(style.copy(tasks = style.tasks.map { if (it.id == item.id) it.copy(done = done) else it }))
                        })
                        Text(item.text, Modifier.weight(1f))
                        TextButton(onClick = { change(style.copy(tasks = style.tasks.filterNot { it.id == item.id })) }) {
                            Text("Удалить")
                        }
                    }
                }
            }
            OutlinedTextField(itemText, { itemText = it.take(100) },
                label = { Text("Новая задача") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            TextButton(
                onClick = {
                    change(style.copy(tasks = style.tasks + PlanItem.create(itemText.trim())))
                    itemText = ""
                },
                enabled = itemText.isNotBlank() && style.tasks.size < 30
            ) { Text("Добавить задачу") }
        }
    }
    if (style.kind != WidgetKind.PHOTO) {
        GlassPanel {
            Text("Мини-модули", style = MaterialTheme.typography.titleMedium)
            SettingCheck("Заряд аккумулятора", style.battery) { change(style.copy(battery = it)) }
            if (style.kind == WidgetKind.PLAN || style.kind == WidgetKind.BOARD) {
                SettingCheck("Счётчик выполненных задач", style.progress) { change(style.copy(progress = it)) }
            }
            Text("Появляются, когда хватает места.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Appearance(style: WidgetStyle, change: (WidgetStyle) -> Unit) {
    GlassPanel {
        Text("Подложка", style = MaterialTheme.typography.titleMedium)
        ChoiceRow(Backdrop.entries, style.backdrop, Backdrop::title) { change(style.copy(backdrop = it)) }
        if (style.backdrop != Backdrop.CLEAR) {
            SettingSlider(if (style.backdrop == Backdrop.GLASS) "Плотность стекла" else "Непрозрачность",
                style.opacity, 0..100, "%") { change(style.copy(opacity = it)) }
        }
        if (style.backdrop == Backdrop.SOLID) {
            ColorSetting("Цвет фона", style.background) { change(style.copy(background = it)) }
            SettingSlider("Яркость фона", style.brightness, 15..200, "%") { change(style.copy(brightness = it)) }
            SettingSlider("Насыщенность фона", style.saturation, 0..200, "%") { change(style.copy(saturation = it)) }
        }
        SettingCheck("Граница по краям", style.border) { change(style.copy(border = it)) }
        SettingSlider("Скругление", style.radius, 0..42, " dp") { change(style.copy(radius = it)) }
    }
    if (style.kind != WidgetKind.PHOTO) {
        GlassPanel {
            Text("Текст", style = MaterialTheme.typography.titleMedium)
            ColorSetting("Цвет текста", style.ink) { change(style.copy(ink = it)) }
            ChoiceRow(WidgetAlign.entries, style.align, WidgetAlign::title) { change(style.copy(align = it)) }
            if (style.clock && style.kind in listOf(WidgetKind.CLOCK, WidgetKind.BOARD)) {
                SettingSlider("Размер часов", style.size, 24..76, " sp") { change(style.copy(size = it)) }
            }
            SettingSlider("Размер текста", style.bodySize, 10..23, " sp") { change(style.copy(bodySize = it)) }
        }
    }
}

@Composable
internal fun <T> ChoiceRow(values: List<T>, selected: T, title: (T) -> String, choose: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { option ->
            FilterChip(selected == option, { choose(option) }, { Text(title(option)) })
        }
    }
}

@Composable
private fun SettingCheck(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Checkbox(checked, change)
    }
}

@Composable
private fun SettingSlider(label: String, value: Int, bounds: IntRange, unit: String, change: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text("$value$unit", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value.toFloat(), { change(it.roundToInt()) },
            valueRange = bounds.first.toFloat()..bounds.last.toFloat())
    }
}
