package io.github.kenny322.mono

import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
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
    settings: StudioSettings,
    toggleTheme: () -> Unit,
    previewRevision: Int,
    records: List<StudioRecord>,
    chooseCity: () -> Unit,
    refreshWeather: () -> Unit,
    change: (WidgetStyle) -> Unit,
    close: () -> Unit,
    savePreset: () -> Unit,
    apply: () -> Unit
) {
    val context = LocalContext.current
    val currentStyle by rememberUpdatedState(style)
    val currentChange by rememberUpdatedState(change)
    var appearance by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var previewSize by rememberSaveable { mutableStateOf(style.format) }
    var light by rememberSaveable { mutableStateOf(settings.light) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { uris ->
        if (uris.isNotEmpty()) {
            val remaining = 12 - currentStyle.photos.size
            importing = true
            scope.launch {
                try {
                    val keys = withContext(Dispatchers.IO) {
                        uris.take(remaining).mapNotNull { uri ->
                            runCatching { PhotoFiles(context.applicationContext).import(uri) }.getOrNull()
                        }
                    }
                    if (keys.isNotEmpty()) currentChange(currentStyle.copy(
                        photos = (currentStyle.photos + keys).take(12), slideshowSince = 0))
                    if (keys.size < uris.take(remaining).size) {
                        Toast.makeText(context, "Некоторые фото не удалось открыть.", Toast.LENGTH_LONG).show()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } finally {
                    importing = false
                }
            }
        }
    }
    LaunchedEffect(expanded) {
        if (expanded) {
            delay(60)
            scroll.animateScrollTo((scroll.maxValue / 3).coerceAtMost(220))
        }
    }
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.background(studioBackground()),
        topBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars)) {
                StudioHeader(style.kind.title, settings.light, toggleTheme, close)
            }
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
                .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Свернуть" else "Настроить")
                }
                Button(
                    onClick = apply, colors = studioButtonColors(),
                    enabled = !importing && (style.kind != WidgetKind.PHOTO || style.photo != null),
                    modifier = Modifier.weight(1f)
                ) { Text(if (editing) "Сохранить" else "Добавить виджет") }
            }
        }
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(scroll)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(previewBackdrop(light)).padding(horizontal = 8.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center) {
                val width = minOf(previewSize.width, maxWidth.value.roundToInt())
                if (style.kind == WidgetKind.PHOTO && style.photo == null) {
                    Box(Modifier.width(width.dp).height(previewSize.height.dp), contentAlignment = Alignment.Center) {
                        Text("Выбери фото", color = if (light) Color(0xFF22232A) else Color(0xFFEDEDF0))
                    }
                } else {
                    LivePreview(style, width, previewSize.height, settings, previewRevision)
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
            if (style.kind == WidgetKind.WEATHER) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(settings.city.name, Modifier.weight(1f))
                    TextButton(onClick = chooseCity) { Text("Город") }
                    TextButton(onClick = refreshWeather) { Text("Обновить") }
                }
            }
            if (expanded) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!appearance, { appearance = false }, { Text("Содержимое") })
                    FilterChip(appearance, { appearance = true }, { Text("Оформление") })
                }
                if (appearance) {
                    Appearance(style, change)
                } else {
                    Contents(style, records, change, importing) {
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
}

private fun previewBackdrop(light: Boolean) = Brush.linearGradient(
    if (light) listOf(Color(0xFFDBDBE2), Color(0xFF9C9EAA))
    else listOf(Color(0xFF42444E), Color(0xFF18191E), Color(0xFF252731))
)

@Composable
private fun LivePreview(style: WidgetStyle, width: Int, height: Int, settings: StudioSettings, revision: Int) {
    val context = LocalContext.current
    val result by produceState<RemoteViews?>(null, style, width, height, settings, revision) {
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
private fun Contents(style: WidgetStyle, records: List<StudioRecord>, change: (WidgetStyle) -> Unit,
    importing: Boolean, pick: () -> Unit) {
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
            WidgetKind.NOTE, WidgetKind.PLAN, WidgetKind.PHOTO, WidgetKind.WEATHER -> Unit
        }
        if (style.calendar && style.kind in listOf(WidgetKind.CALENDAR, WidgetKind.BOARD)) {
            SettingCheck("Сетка месяца на большом виджете", style.monthGrid) { change(style.copy(monthGrid = it)) }
        }
        val candidates = records.filter { it.kind == style.kind }
        if (candidates.isNotEmpty()) {
            Text("Связать с записью")
            ChoiceRow(listOf(null) + candidates.map { it.id }, style.recordId,
                { id -> candidates.firstOrNull { it.id == id }?.title ?: "Отдельно" }) { id ->
                val selected = candidates.find { it.id == id }
                change(selected?.merge(style) ?: style.copy(recordId = null))
            }
        }
        if (style.kind == WidgetKind.NOTE || style.kind == WidgetKind.BOARD) {
            OutlinedTextField(style.note, { change(style.copy(note = it.take(1600))) },
                label = { Text("Текст заметки") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
        }
        if (style.kind == WidgetKind.PLAN || style.kind == WidgetKind.BOARD) {
            Text("Планы", style = MaterialTheme.typography.titleMedium)
            PlanFields(style, change)
        }
    }
    GlassPanel {
        Text(if (style.kind == WidgetKind.PHOTO) "Фотографии" else "Фон из фотографий",
            style = MaterialTheme.typography.titleMedium)
        Button(onClick = pick, enabled = !importing && style.photos.size < 12, colors = studioButtonColors()) {
            Text(if (importing) "Открываю фото…" else "Добавить из галереи")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StudioPhoto.entries.forEach { photo ->
                Column(Modifier.weight(1f)) {
                    Image(painterResource(photo.drawable), photo.title, Modifier.fillMaxWidth().aspectRatio(1.3f)
                        .clip(RoundedCornerShape(12.dp)).clickable(
                            enabled = !importing && photo.key !in style.photos && style.photos.size < 12
                        ) { change(style.copy(photos = style.photos + photo.key, slideshowSince = 0)) },
                        contentScale = ContentScale.Crop)
                    Text(photo.title, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        style.photos.forEachIndexed { index, key ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(StudioPhoto.entries.find { it.key == key }?.title ?: "Фото ${index + 1}", Modifier.weight(1f))
                TextButton(onClick = { change(style.copy(photos = style.photos.filterNot { it == key }, slideshowSince = 0)) }) {
                    Text("Убрать")
                }
            }
        }
        if (style.photos.isNotEmpty()) {
            ChoiceRow(PhotoFit.entries, style.photoFit, PhotoFit::title) { change(style.copy(photoFit = it)) }
            OutlinedTextField(style.photoPlace, { change(style.copy(photoPlace = it.take(55))) },
                label = { Text("Место или подпись") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            SettingSlider("Затемнение фото", style.photoShade, 0..85, "%") { change(style.copy(photoShade = it)) }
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
            Text("Шрифт")
            ChoiceRow(WidgetFont.entries, style.font, WidgetFont::title) { change(style.copy(font = it)) }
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
