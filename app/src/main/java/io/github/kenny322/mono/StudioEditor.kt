package io.github.kenny322.mono

import android.net.Uri
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.time.LocalDate
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StudioEditor(
    style: WidgetStyle,
    editing: Boolean,
    settings: StudioSettings,
    toggleTheme: () -> Unit,
    previewRevision: Int,
    records: List<StudioRecord>,
    initialScheduleDate: LocalDate,
    startInScheduleDayPicker: Boolean,
    chooseCity: () -> Unit,
    refreshWeather: () -> Unit,
    change: (WidgetStyle) -> Unit,
    close: () -> Unit,
    savePreset: () -> Unit,
    apply: () -> Unit
) {
    val context = LocalContext.current
    val schedule = if (style.kind == WidgetKind.SCHEDULE) rememberWeekSchedule() else null
    var scheduleDay by rememberSaveable { mutableStateOf(initialScheduleDate.toString()) }
    val scheduleDate = parseScheduleDate(scheduleDay) ?: LocalDate.now()
    val schedulePreview = schedule?.let { SchedulePreview(it, scheduleDate) }
    val currentStyle by rememberUpdatedState(style)
    val currentChange by rememberUpdatedState(change)
    var expanded by rememberSaveable { mutableStateOf(false) }
    var previewSize by rememberSaveable { mutableStateOf(style.format) }
    var light by rememberSaveable { mutableStateOf(settings.light) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val advancedAnchor = remember { BringIntoViewRequester() }

    fun importPhotos(uris: List<Uri>, replaceMain: Boolean) {
        if (uris.isEmpty() || importing) return
        val count = if (replaceMain) 1 else 12 - currentStyle.photos.size
        val requested = uris.take(count)
        importing = true
        scope.launch {
            try {
                val keys = withContext(Dispatchers.IO) {
                    requested.mapNotNull { uri ->
                        runCatching { PhotoFiles(context.applicationContext).import(uri) }.getOrNull()
                    }
                }
                if (keys.isNotEmpty()) {
                    val current = currentStyle
                    val updated = if (replaceMain) current.withMainPhoto(keys.first()) else current.copy(
                        photos = (current.photos + keys).take(12), photoEnabled = true, slideshowSince = 0)
                    currentChange(updated)
                }
                if (keys.size < requested.size) {
                    Toast.makeText(context, "Некоторые фото не удалось открыть.", Toast.LENGTH_LONG).show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                importing = false
            }
        }
    }

    val primaryChooser = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importPhotos(listOf(uri), replaceMain = true)
    }
    val slideshowChooser = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { uris ->
        importPhotos(uris, replaceMain = false)
    }
    LaunchedEffect(expanded) {
        if (expanded) {
            androidx.compose.runtime.withFrameNanos { }
            advancedAnchor.bringIntoView()
        }
    }
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.background(studioBackground()).imePadding(),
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
                    enabled = !importing && (style.kind != WidgetKind.PHOTO || style.photo != null || style.hasPhotoMotion),
                    modifier = Modifier.weight(1f)
                ) { Text(if (editing) "Сохранить" else "Добавить виджет") }
            }
        }
    ) { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
            val maxPreviewHeight = maxHeight * .42f
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(24.dp)).background(previewBackdrop(light))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val width = minOf(previewSize.width, maxWidth.value.roundToInt())
                    val scale = (maxPreviewHeight.value / previewSize.height).coerceIn(.1f, 1f)
                    if (style.kind == WidgetKind.PHOTO && style.photo == null && !style.hasPhotoMotion) {
                        Box(Modifier.width((width * scale).dp).height((previewSize.height * scale).dp),
                            contentAlignment = Alignment.Center) {
                            Text("Выбери фото", color = if (light) Color(0xFF22232A) else Color(0xFFEDEDF0))
                        }
                    } else {
                        LivePreview(style, width, previewSize.height, scale, settings, previewRevision, schedulePreview)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Предпросмотр", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { light = !light }) { Text(if (light) "Тёмный фон" else "Светлый фон") }
                }
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ChoiceRow(WidgetSize.entries, previewSize, WidgetSize::title) {
                        previewSize = it
                        if (!editing) change(style.copy(format = it))
                    }
                    if (editing) {
                        Text("Размер установленного виджета меняется на рабочем столе. Здесь можно примерить разные размеры.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (schedule != null) {
                        ScheduleFields(schedule, scheduleDate, { scheduleDay = it.toString() }, startInScheduleDayPicker)
                    } else {
                        QuickContent(style, records, change)
                    }
                    if (style.hasWeather) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(settings.city.name, Modifier.weight(1f))
                            TextButton(onClick = chooseCity) { Text("Город") }
                            TextButton(onClick = refreshWeather) { Text("Обновить") }
                        }
                    }
                    if (style.kind == WidgetKind.PHOTO) MotionPhotoControls(style, change)
                    QuickBackground(style, importing, change) {
                        primaryChooser.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    if (expanded) {
                        Text("Оформление", modifier = Modifier.bringIntoViewRequester(advancedAnchor),
                            style = MaterialTheme.typography.titleLarge)
                        Appearance(style, change)
                        if (style.hasPhotoMotion) {
                            GlassPanel {
                                SettingSlider("Затемнение", style.photoShade, 0..85, "%") {
                                    change(style.copy(photoShade = it))
                                }
                            }
                        } else {
                            AdvancedPhotos(style, importing, change) {
                                slideshowChooser.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        }
                        if (style.kind !in listOf(WidgetKind.PHOTO, WidgetKind.SCHEDULE)) MiniModules(style, change)
                        TextButton(
                            onClick = savePreset,
                            enabled = !importing && (style.kind != WidgetKind.PHOTO || style.photo != null || style.hasPhotoMotion)
                        ) { Text("Сохранить как шаблон") }
                    }
                }
            }
        }
    }
}

private fun previewBackdrop(light: Boolean) = Brush.linearGradient(
    if (light) listOf(Color(0xFFDBDBE2), Color(0xFF9C9EAA))
    else listOf(Color(0xFF42444E), Color(0xFF18191E), Color(0xFF252731))
)

@Composable
private fun LivePreview(
    style: WidgetStyle, width: Int, height: Int, scale: Float, settings: StudioSettings, revision: Int,
    schedulePreview: SchedulePreview?
) {
    val context = LocalContext.current
    val result by produceState<RemoteViews?>(null, style, width, height, settings, revision, schedulePreview) {
        // Coalesce slider changes before decoding photos or building a new preview surface.
        delay(45)
        value = withContext(Dispatchers.IO) { widgetViews(context, style, width.coerceAtLeast(90), height, schedulePreview = schedulePreview) }
    }
    val density = LocalDensity.current
    val widthPx = with(density) { width.dp.roundToPx() }
    val heightPx = with(density) { height.dp.roundToPx() }
    AndroidView(
        factory = { FrameLayout(it) },
        modifier = Modifier.width((width * scale).dp).height((height * scale).dp),
        update = { host ->
            val views = result
            if (views != null && host.tag !== views) {
                val widget = views.apply(context, host)
                host.removeAllViews()
                host.addView(widget, FrameLayout.LayoutParams(widthPx, heightPx))
                host.tag = views
            }
            host.getChildAt(0)?.apply {
                pivotX = 0f
                pivotY = 0f
                scaleX = scale
                scaleY = scale
            }
        }
    )
}

@Composable
private fun QuickContent(style: WidgetStyle, records: List<StudioRecord>, change: (WidgetStyle) -> Unit) {
    if (style.kind == WidgetKind.PHOTO || style.kind == WidgetKind.WEATHER) return
    GlassPanel {
        when (style.kind) {
            WidgetKind.CLOCK, WidgetKind.BOARD -> {
                SettingCheck("Часы", style.clock) {
                    if (style.kind == WidgetKind.BOARD || it || style.calendar) change(style.copy(clock = it))
                }
                SettingCheck("Дата", style.calendar) {
                    if (style.kind == WidgetKind.BOARD || it || style.clock) change(style.copy(calendar = it))
                }
                SettingCheck("Погода", style.clockWeather) { change(style.copy(clockWeather = it)) }
            }
            else -> Unit
        }
        if (style.calendar && style.kind in listOf(WidgetKind.CALENDAR, WidgetKind.BOARD)) {
            SettingCheck("Сетка месяца", style.monthGrid) { change(style.copy(monthGrid = it)) }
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
                label = { Text("Текст заметки") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
        }
        if (style.kind == WidgetKind.PLAN || style.kind == WidgetKind.BOARD) {
            Text("Планы", style = MaterialTheme.typography.titleMedium)
            PlanFields(style, change = change)
        }
    }
}

@Composable
private fun MotionPhotoControls(style: WidgetStyle, change: (WidgetStyle) -> Unit) {
    GlassPanel {
        Text("Анимация", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.motion_surf_00), null,
                Modifier.width(72.dp).aspectRatio(1.6f).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
            FilterChip(style.hasPhotoMotion, { change(style.copy(motionPhoto = !style.hasPhotoMotion)) },
                { Text("Серый прибой") })
        }
        if (style.hasPhotoMotion) {
            val speed = remember(style.motionSpeed) {
                NumberFormat.getNumberInstance(Locale.forLanguageTag("ru")).format(style.motionSpeed / 100.0)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Скорость анимации")
                Text("$speed×", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Slider(style.motionSpeed.toFloat(), { change(style.copy(motionSpeed = it.roundToInt())) },
                valueRange = MOTION_MIN_SPEED.toFloat()..MOTION_MAX_SPEED.toFloat(), steps = 6)
            ChoiceRow(PhotoFit.entries, style.photoFit, PhotoFit::title) { change(style.copy(photoFit = it)) }
        }
    }
}

@Composable
private fun QuickBackground(style: WidgetStyle, importing: Boolean, change: (WidgetStyle) -> Unit, pick: () -> Unit) {
    GlassPanel {
        Text(if (style.kind == WidgetKind.PHOTO) "Готовые фото" else "Фон",
            style = MaterialTheme.typography.titleMedium)
        if (style.kind != WidgetKind.PHOTO) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Backdrop.entries.forEach { backdrop ->
                    FilterChip(style.photo == null && style.backdrop == backdrop,
                        { change(style.copy(backdrop = backdrop, photoEnabled = false)) },
                        { Text(backdrop.title) })
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            StudioPhoto.backgrounds(style.kind).forEach { photo ->
                val selected = !style.hasPhotoMotion && style.photo == photo.key
                val shape = RoundedCornerShape(12.dp)
                Column(Modifier.width(90.dp).clip(shape).semantics { this.selected = selected }
                    .clickable(enabled = !importing) { change(style.withMainPhoto(photo.key)) },
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Image(painterResource(photo.drawable), null,
                        Modifier.fillMaxWidth().aspectRatio(1.42f).clip(shape).border(
                            if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape
                        ), contentScale = ContentScale.Crop)
                    Text(photo.title, modifier = Modifier.padding(start = 2.dp, bottom = 3.dp),
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        TextButton(onClick = pick, enabled = !importing) {
            Text(if (importing) "Открываю фото…" else "Выбрать фото из галереи")
        }
    }
}

@Composable
private fun AdvancedPhotos(style: WidgetStyle, importing: Boolean, change: (WidgetStyle) -> Unit, append: () -> Unit) {
    GlassPanel {
        Text("Кадрирование и слайд-шоу", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = append, enabled = !importing && style.photos.size < 12) { Text("Добавить фото в слайд-шоу") }
        style.photos.forEachIndexed { index, key ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(StudioPhoto.entries.find { it.key == key }?.title ?: "Фото ${index + 1}", Modifier.weight(1f))
                TextButton(onClick = {
                    val remaining = style.photos.toMutableList().apply { removeAt(index) }
                    change(style.copy(photos = remaining, slideshowSince = 0))
                }) { Text("Убрать") }
            }
        }
        if (style.photos.isNotEmpty()) {
            ChoiceRow(PhotoFit.entries, style.photoFit, PhotoFit::title) { change(style.copy(photoFit = it)) }
            OutlinedTextField(style.photoPlace, { change(style.copy(photoPlace = it.take(55))) },
                label = { Text("Место или подпись") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            SettingSlider("Затемнение фото", style.photoShade, 0..85, "%") { change(style.copy(photoShade = it)) }
        }
    }
}

@Composable
private fun MiniModules(style: WidgetStyle, change: (WidgetStyle) -> Unit) {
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

@Composable
private fun Appearance(style: WidgetStyle, change: (WidgetStyle) -> Unit) {
    GlassPanel {
        Text("Подложка и границы", style = MaterialTheme.typography.titleMedium)
        if (style.photo != null) {
            ChoiceRow(Backdrop.entries, style.backdrop, Backdrop::title) { change(style.copy(backdrop = it)) }
        }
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
                SettingCheck("Часы на всю ширину", style.autoClockSize) { change(style.copy(autoClockSize = it)) }
                if (!style.autoClockSize) {
                    SettingSlider("Размер часов", style.size, 24..100, " sp") { change(style.copy(size = it)) }
                }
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
