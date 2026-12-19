package io.github.kenny322.mono

import android.net.Uri
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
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
    scheduleWidgetId: Int?,
    startInScheduleDayPicker: Boolean,
    chooseCity: () -> Unit,
    refreshWeather: () -> Unit,
    change: (WidgetStyle) -> Unit,
    close: () -> Unit,
    savePreset: () -> Unit,
    apply: () -> Unit
) {
    val context = LocalContext.current
    val schedule = if (style.kind == WidgetKind.SCHEDULE) rememberWeekSchedule(scheduleWidgetId) else null
    var scheduleDay by rememberSaveable { mutableStateOf(initialScheduleDate.toString()) }
    val scheduleDate = parseScheduleDate(scheduleDay) ?: LocalDate.now()
    val schedulePreview = schedule?.let { SchedulePreview(it, scheduleDate) }
    val currentStyle by rememberUpdatedState(style)
    val currentChange by rememberUpdatedState(change)
    var selectedPart by rememberSaveable { mutableStateOf<WidgetPart?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var previewSize by rememberSaveable { mutableStateOf(style.format) }
    var light by rememberSaveable { mutableStateOf(settings.light) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val advancedAnchor = remember { BringIntoViewRequester() }

    LaunchedEffect(selectedPart) {
        if (selectedPart != null) {
            androidx.compose.runtime.withFrameNanos { }
            scroll.animateScrollTo(0)
        }
    }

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
                    Toast.makeText(context, context.getString(R.string.photos_failed), Toast.LENGTH_LONG).show()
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
                StudioHeader(stringResource(style.kind.title), settings.light, toggleTheme, close)
            }
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
                .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) stringResource(R.string.collapse) else stringResource(R.string.customize))
                }
                Button(
                    onClick = apply, colors = studioButtonColors(),
                    enabled = !importing && (style.kind != WidgetKind.PHOTO || style.photo != null),
                    modifier = Modifier.weight(1f)
                ) { Text(if (editing) stringResource(R.string.save) else stringResource(R.string.add_widget)) }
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
                    if (style.kind == WidgetKind.PHOTO && style.photo == null) {
                        Box(Modifier.width((width * scale).dp).height((previewSize.height * scale).dp),
                            contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.pick_photo), color = if (light) Color(0xFF22232A) else Color(0xFFEDEDF0))
                        }
                    } else {
                        LivePreview(style, width, previewSize.height, scale, settings, previewRevision, schedulePreview,
                            selectedPart) { selectedPart = it }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.preview), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { light = !light }) { Text(if (light) stringResource(R.string.preview_dark) else stringResource(R.string.preview_light)) }
                }
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    selectedPart?.let { part ->
                        PlacementControls(part, style, change, { dx, dy ->
                            val old = style.placement[part] ?: WidgetOffset()
                            change(style.copy(placement = style.placement + (part to old.move(dx, dy))))
                        }, reset = { change(style.copy(placement = style.placement - part)) },
                            close = { selectedPart = null })
                    }
                    ChoiceRow(WidgetSize.entries, previewSize, { stringResource(it.title) }) {
                        previewSize = it
                        if (!editing) change(style.copy(format = it))
                    }
                    if (editing) {
                        Text(stringResource(R.string.resize_widget_help),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (schedule != null) {
                        ScheduleFields(schedule, scheduleDate, { scheduleDay = it.toString() }, startInScheduleDayPicker, scheduleWidgetId)
                    } else {
                        QuickContent(style, records, change)
                    }
                    if (style.hasWeather) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(settings.city.displayName(context), Modifier.weight(1f))
                            TextButton(onClick = chooseCity) { Text(stringResource(R.string.city)) }
                            TextButton(onClick = refreshWeather) { Text(stringResource(R.string.refresh)) }
                        }
                    }
                    QuickBackground(style, importing, change) {
                        primaryChooser.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    if (expanded) {
                        Text(stringResource(R.string.appearance), modifier = Modifier.bringIntoViewRequester(advancedAnchor),
                            style = MaterialTheme.typography.titleLarge)
                        Appearance(style, change)
                        AdvancedPhotos(style, importing, change) {
                            slideshowChooser.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        if (style.kind !in listOf(WidgetKind.PHOTO, WidgetKind.SCHEDULE)) MiniModules(style, change)
                        TextButton(
                            onClick = savePreset,
                            enabled = !importing && (style.kind != WidgetKind.PHOTO || style.photo != null)
                        ) { Text(stringResource(R.string.save_template)) }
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
    schedulePreview: SchedulePreview?, selectedPart: WidgetPart?, choosePart: (WidgetPart) -> Unit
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
        factory = { PlacementPreview(it) },
        modifier = Modifier.width((width * scale).dp).height((height * scale).dp),
        update = { host ->
            host.selected = selectedPart
            host.choose = choosePart
            host.weatherOnly = style.kind == WidgetKind.WEATHER
            val views = result
            if (views != null && host.tag !== views) {
                val widget = views.apply(context, host)
                host.removeAllViews()
                host.addView(widget, FrameLayout.LayoutParams(widthPx, heightPx))
                host.tag = views
                host.bindParts()
            }
            host.getChildAt(0)?.apply {
                pivotX = 0f
                pivotY = 0f
                scaleX = scale
                scaleY = scale
            }
            host.invalidate()
        }
    )
}

@Composable
private fun PlacementControls(
    part: WidgetPart, style: WidgetStyle, change: (WidgetStyle) -> Unit,
    move: (Int, Int) -> Unit, reset: () -> Unit, close: () -> Unit
) {
    val text = style.partText(part)
    fun update(next: PartText) {
        val map = if (next == PartText()) style.typography - part else style.typography + (part to next)
        change(style.copy(typography = map))
    }
    val maxScale = when (part) {
        WidgetPart.TIME -> if (style.autoClockSize) 100 else 180
        WidgetPart.MONTH -> 124
        WidgetPart.WEEK -> 140
        WidgetPart.DATE -> if (style.kind == WidgetKind.SCHEDULE) 130 else 180
        WidgetPart.CAPTION -> if (style.kind == WidgetKind.SCHEDULE) 130 else 180
        else -> 180
    }
    GlassPanel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(part.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = close) { Text(stringResource(R.string.done)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlacementArrow(Modifier.weight(1f), 180f, R.string.move_left) { move(-2, 0) }
            PlacementArrow(Modifier.weight(1f), -90f, R.string.move_up) { move(0, -2) }
            PlacementArrow(Modifier.weight(1f), 90f, R.string.move_down) { move(0, 2) }
            PlacementArrow(Modifier.weight(1f), 0f, R.string.move_right) { move(2, 0) }
        }
        if (style.placement[part] != null) {
            TextButton(onClick = reset) { Text(stringResource(R.string.reset_block_position)) }
        }
        SettingSlider(stringResource(R.string.text_size), text.scale.coerceAtMost(maxScale), 50..maxScale, "%") {
            update(text.copy(scale = it))
        }
        Text(stringResource(R.string.font))
        ChoiceRow(WidgetFont.entries, text.font ?: style.font, { stringResource(it.title) }) {
            update(text.copy(font = it))
        }
        val defaultInk = if (part == WidgetPart.CAPTION && style.kind != WidgetKind.SCHEDULE) 0xFFF2F2F4.toInt() else style.ink
        ColorSetting(stringResource(R.string.text_color), text.ink ?: defaultInk) { update(text.copy(ink = it)) }
        SettingSlider(stringResource(R.string.opacity), text.opacity, 0..100, "%") { update(text.copy(opacity = it)) }
        TextButton(onClick = { update(PartText()) }, enabled = part in style.typography) {
            Text(stringResource(R.string.reset_text_style))
        }
    }
}

@Composable
private fun PlacementArrow(modifier: Modifier, angle: Float, description: Int, move: () -> Unit) {
    val label = stringResource(description)
    val color = MaterialTheme.colorScheme.onSurface
    Box(modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = .065f))
        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = move)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.width(20.dp).height(20.dp).rotate(angle)) {
            fun stroke(x: Float, y: Float) = drawLine(color.copy(alpha = .84f),
                androidx.compose.ui.geometry.Offset(x.dp.toPx(), y.dp.toPx()),
                androidx.compose.ui.geometry.Offset(17.dp.toPx(), 10.dp.toPx()),
                1.7.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            stroke(3f, 10f)
            stroke(11f, 4f)
            stroke(11f, 16f)
        }
    }
}

@Composable
private fun QuickContent(style: WidgetStyle, records: List<StudioRecord>, change: (WidgetStyle) -> Unit) {
    if (style.kind == WidgetKind.PHOTO || style.kind == WidgetKind.WEATHER) return
    GlassPanel {
        when (style.kind) {
            WidgetKind.CLOCK, WidgetKind.BOARD -> {
                SettingCheck(stringResource(R.string.clock), style.clock) {
                    if (style.kind == WidgetKind.BOARD || it || style.calendar) change(style.copy(clock = it))
                }
                SettingCheck(stringResource(R.string.date), style.calendar) {
                    if (style.kind == WidgetKind.BOARD || it || style.clock) change(style.copy(calendar = it))
                }
                SettingCheck(stringResource(R.string.weather), style.clockWeather) { change(style.copy(clockWeather = it)) }
            }
            else -> Unit
        }
        if (style.calendar && style.kind in listOf(WidgetKind.CALENDAR, WidgetKind.BOARD)) {
            SettingCheck(stringResource(R.string.month_grid), style.monthGrid) { change(style.copy(monthGrid = it)) }
        }
        val candidates = records.filter { it.kind == style.kind }
        if (candidates.isNotEmpty()) {
            Text(stringResource(R.string.link_entry))
            ChoiceRow(listOf(null) + candidates.map { it.id }, style.recordId,
                { id -> candidates.firstOrNull { it.id == id }?.title(LocalContext.current) ?: stringResource(R.string.separate_entry) }) { id ->
                val selected = candidates.find { it.id == id }
                change(selected?.merge(style) ?: style.copy(recordId = null))
            }
        }
        if (style.kind == WidgetKind.NOTE || style.kind == WidgetKind.BOARD) {
            OutlinedTextField(style.note, { change(style.copy(note = it.take(1600))) },
                label = { Text(stringResource(R.string.note_text)) }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
        }
        if (style.kind == WidgetKind.PLAN || style.kind == WidgetKind.BOARD) {
            Text(stringResource(R.string.plans), style = MaterialTheme.typography.titleMedium)
            PlanFields(style, change = change)
        }
    }
}

@Composable
private fun QuickBackground(style: WidgetStyle, importing: Boolean, change: (WidgetStyle) -> Unit, pick: () -> Unit) {
    GlassPanel {
        Text(if (style.kind == WidgetKind.PHOTO) stringResource(R.string.ready_photos) else stringResource(R.string.background),
            style = MaterialTheme.typography.titleMedium)
        if (style.kind != WidgetKind.PHOTO) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Backdrop.entries.forEach { backdrop ->
                    FilterChip(style.photo == null && style.backdrop == backdrop,
                        { change(style.copy(backdrop = backdrop, photoEnabled = false)) },
                        { Text(stringResource(backdrop.title)) })
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            StudioPhoto.backgrounds(style.kind).forEach { photo ->
                val selected = style.photo == photo.key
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
                    Text(stringResource(photo.title), modifier = Modifier.padding(start = 2.dp, bottom = 3.dp),
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        TextButton(onClick = pick, enabled = !importing) {
            Text(if (importing) stringResource(R.string.opening_photos) else stringResource(R.string.choose_gallery_photo))
        }
    }
}

@Composable
private fun AdvancedPhotos(style: WidgetStyle, importing: Boolean, change: (WidgetStyle) -> Unit, append: () -> Unit) {
    GlassPanel {
        Text(stringResource(R.string.crop_and_slideshow), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = append, enabled = !importing && style.photos.size < 12) { Text(stringResource(R.string.add_slideshow_photo)) }
        style.photos.forEachIndexed { index, key ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(StudioPhoto.entries.find { it.key == key }?.let { stringResource(it.title) } ?: stringResource(R.string.photo_number, index + 1), Modifier.weight(1f))
                TextButton(onClick = {
                    val remaining = style.photos.toMutableList().apply { removeAt(index) }
                    change(style.copy(photos = remaining, slideshowSince = 0))
                }) { Text(stringResource(R.string.remove)) }
            }
        }
        if (style.photos.isNotEmpty()) {
            ChoiceRow(PhotoFit.entries, style.photoFit, { stringResource(it.title) }) { change(style.copy(photoFit = it)) }
            OutlinedTextField(style.photoPlace, { change(style.copy(photoPlace = it.take(55))) },
                label = { Text(stringResource(R.string.photo_location)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            SettingSlider(stringResource(R.string.photo_shade), style.photoShade, 0..85, "%") { change(style.copy(photoShade = it)) }
        }
    }
}

@Composable
private fun MiniModules(style: WidgetStyle, change: (WidgetStyle) -> Unit) {
    GlassPanel {
        Text(stringResource(R.string.extras), style = MaterialTheme.typography.titleMedium)
        SettingCheck(stringResource(R.string.battery), style.battery) { change(style.copy(battery = it)) }
        if (style.kind == WidgetKind.PLAN || style.kind == WidgetKind.BOARD) {
            SettingCheck(stringResource(R.string.completed_task_counter), style.progress) { change(style.copy(progress = it)) }
        }
        Text(stringResource(R.string.extra_space_help), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Appearance(style: WidgetStyle, change: (WidgetStyle) -> Unit) {
    GlassPanel {
        Text(stringResource(R.string.surface_and_border), style = MaterialTheme.typography.titleMedium)
        if (style.photo != null) {
            ChoiceRow(Backdrop.entries, style.backdrop, { stringResource(it.title) }) { change(style.copy(backdrop = it)) }
        }
        if (style.backdrop != Backdrop.CLEAR) {
            SettingSlider(if (style.backdrop == Backdrop.GLASS) stringResource(R.string.glass_opacity) else stringResource(R.string.opacity),
                style.opacity, 0..100, "%") { change(style.copy(opacity = it)) }
        }
        if (style.backdrop == Backdrop.SOLID) {
            ColorSetting(stringResource(R.string.background_color), style.background) { change(style.copy(background = it)) }
            SettingSlider(stringResource(R.string.background_brightness), style.brightness, 15..200, "%") { change(style.copy(brightness = it)) }
            SettingSlider(stringResource(R.string.background_saturation), style.saturation, 0..200, "%") { change(style.copy(saturation = it)) }
        }
        SettingCheck(stringResource(R.string.border), style.border) { change(style.copy(border = it)) }
        SettingSlider(stringResource(R.string.corner_radius), style.radius, 0..42, " dp") { change(style.copy(radius = it)) }
    }
    if (style.kind != WidgetKind.PHOTO) {
        GlassPanel {
            Text(stringResource(R.string.text), style = MaterialTheme.typography.titleMedium)
            ColorSetting(stringResource(R.string.text_color), style.ink) { change(style.copy(ink = it)) }
            Text(stringResource(R.string.font))
            ChoiceRow(WidgetFont.entries, style.font, { stringResource(it.title) }) { change(style.copy(font = it)) }
            ChoiceRow(WidgetAlign.entries, style.align, { stringResource(it.title) }) { change(style.copy(align = it)) }
            if (style.clock && style.kind in listOf(WidgetKind.CLOCK, WidgetKind.BOARD)) {
                SettingCheck(stringResource(R.string.auto_clock_size), style.autoClockSize) { change(style.copy(autoClockSize = it)) }
                if (!style.autoClockSize) {
                    SettingSlider(stringResource(R.string.clock_size), style.size, 24..100, " sp") { change(style.copy(size = it)) }
                }
            }
            val maxTextSize = if (style.kind == WidgetKind.SCHEDULE) SCHEDULE_MAX_TEXT_SIZE else 23
            SettingSlider(stringResource(R.string.text_size), style.bodySize, 10..maxTextSize, " sp") {
                change(style.copy(bodySize = it))
            }
            if (style.kind == WidgetKind.SCHEDULE) {
                SettingSlider(stringResource(R.string.schedule_row_spacing), style.scheduleRowSpacing,
                    SCHEDULE_ROW_SPACING_RANGE, " dp") { change(style.copy(scheduleRowSpacing = it)) }
            }
        }
    }
}

@Composable
internal fun <T> ChoiceRow(values: List<T>, selected: T, title: @Composable (T) -> String, choose: (T) -> Unit) {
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
