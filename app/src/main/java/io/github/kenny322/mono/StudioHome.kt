package io.github.kenny322.mono

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

internal enum class StudioSection(val label: String) {
    CATALOG("Шаблоны"), WIDGETS("Виджеты"), RECORDS("Записи")
}

private data class StudioTemplate(
    val label: String, val style: WidgetStyle, val art: StudioPhoto? = null,
    val tone: Color = Color(0xFF252720)
)

private val gallery = listOf(
    StudioTemplate("Орбита", WidgetStyle.fresh(WidgetKind.CLOCK).copy(
        font = WidgetFont.SERIF, photos = listOf(StudioPhoto.NIGHT.key), photoShade = 42, border = false
    ), StudioPhoto.NIGHT),
    StudioTemplate("Погода", WidgetStyle.fresh(WidgetKind.WEATHER).copy(
        backdrop = Backdrop.SOLID, background = 0xFF3F5E76.toInt(), opacity = 100, border = false
    ), tone = Color(0xFF3F5E76)),
    StudioTemplate("Календарь", WidgetStyle.fresh(WidgetKind.CALENDAR).copy(
        font = WidgetFont.SERIF, backdrop = Backdrop.SOLID, background = 0xFFF0EAE0.toInt(),
        opacity = 100, ink = 0xFF302D2A.toInt(), border = false
    ), tone = Color(0xFFF0EAE0)),
    StudioTemplate("Фото виджет", WidgetStyle.fresh(WidgetKind.PHOTO).copy(
        photos = StudioPhoto.photoWidget.map { it.key }, backdrop = Backdrop.CLEAR
    ), StudioPhoto.PEAKS),
    StudioTemplate("Планы", WidgetStyle.fresh(WidgetKind.PLAN).copy(
        backdrop = Backdrop.SOLID, background = 0xFFEBE5D4.toInt(), ink = 0xFF323129.toInt(), opacity = 100
    ), tone = Color(0xFFE8E1D0)),
    StudioTemplate("Заметки", WidgetStyle.fresh(WidgetKind.NOTE).copy(
        font = WidgetFont.MONO, backdrop = Backdrop.SOLID, background = 0xFF2D3937.toInt(), opacity = 100
    ), tone = Color(0xFF303C3A)),
    StudioTemplate("Расписание", WidgetStyle.fresh(WidgetKind.SCHEDULE), tone = Color(0xFF353638)),
    StudioTemplate("Панель", WidgetStyle.fresh(WidgetKind.BOARD).copy(
        photos = listOf(StudioPhoto.NIGHT.key), photoShade = 58, progress = true
    ), StudioPhoto.NIGHT, Color(0xFF30343A))
)

@Composable
internal fun StudioHeader(title: String, light: Boolean, toggleTheme: () -> Unit, back: (() -> Unit)? = null,
    settings: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (back != null) TextButton(onClick = back) { Text("‹ Назад") }
        Text(title, Modifier.weight(1f).padding(start = 10.dp), fontFamily = FontFamily.Serif,
            fontSize = if (back == null) 32.sp else 24.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        ThemeToggle(light, toggleTheme)
        if (settings != null) TextButton(onClick = settings) { Text("Настройки") }
    }
}

@Composable
private fun ThemeToggle(light: Boolean, toggleTheme: () -> Unit) {
    val transition = updateTransition(light, label = "Тема MONO")
    val solar by transition.animateFloat(transitionSpec = { tween(200) }, label = "Солнце") { if (it) 1f else 0f }
    val color = MaterialTheme.colorScheme.onSurface
    IconButton(onClick = toggleTheme, modifier = Modifier.semantics {
        contentDescription = if (light) "Включить тёмную тему" else "Включить светлую тему"
    }) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_weather_clear), null, Modifier.graphicsLayer {
                alpha = solar
                rotationZ = -32f * (1f - solar)
                scaleX = .85f + .15f * solar
                scaleY = scaleX
            }, tint = color)
            Icon(painterResource(R.drawable.ic_theme_moon), null, Modifier.graphicsLayer {
                alpha = 1f - solar
                rotationZ = 32f * solar
                scaleX = 1f - .15f * solar
                scaleY = scaleX
            }, tint = color)
        }
    }
}

@Composable
internal fun StudioHome(
    section: StudioSection, setSection: (StudioSection) -> Unit, light: Boolean, toggleTheme: () -> Unit,
    settings: () -> Unit, installed: List<Pair<Int, WidgetStyle>>, presets: List<Pair<String, WidgetStyle>>,
    records: List<StudioRecord>, showRecord: (StudioRecord) -> Unit, createNote: () -> Unit, addPlan: (String) -> Unit,
    onNew: (WidgetStyle) -> Unit, onOpen: (Int) -> Unit, onRemoveWidget: (Int) -> Unit, onRemovePreset: (String) -> Unit
) {
    var removeCandidate by rememberSaveable { mutableStateOf<Int?>(null) }
    var reveal by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { reveal = true }
    val entrance by animateFloatAsState(if (reveal) 1f else 0f, tween(220), label = "Появление студии")
    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                StudioHeader("MONO", light, toggleTheme, settings = settings)
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                StudioSection.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = section == tab, onClick = { setSection(tab) },
                        icon = { Text(when (tab) {
                            StudioSection.CATALOG -> "▦"
                            StudioSection.WIDGETS -> "▣"
                            StudioSection.RECORDS -> "≡"
                        }, fontSize = 21.sp) }, label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).background(studioBackground()).graphicsLayer {
                alpha = entrance
            }.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(section.label, fontFamily = FontFamily.Serif, fontSize = 31.sp)
            when (section) {
                StudioSection.CATALOG -> {
                    gallery.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                            row.forEach { template ->
                                TemplateCard(template, Modifier.weight(1f)) { onNew(template.style) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if (presets.isNotEmpty()) Text("Мои шаблоны", style = MaterialTheme.typography.titleLarge)
                    presets.forEach { (key, style) ->
                        GlassPanel {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(style.kind.title, Modifier.weight(1f))
                                TextButton(onClick = { onNew(style) }) { Text("Открыть") }
                                TextButton(onClick = { onRemovePreset(key) }) { Text("Удалить") }
                            }
                        }
                    }
                }
                StudioSection.WIDGETS -> {
                    if (installed.isEmpty()) GlassPanel {
                        Text("На рабочем столе пока нет виджетов MONO.")
                        TextButton(onClick = { setSection(StudioSection.CATALOG) }) { Text("Выбрать шаблон") }
                    }
                    installed.forEach { (id, style) ->
                        GlassPanel {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onOpen(id) }
                                    .padding(vertical = 8.dp)) {
                                    Text(style.kind.title, fontWeight = FontWeight.SemiBold)
                                    val background = style.photo?.let { key ->
                                        StudioPhoto.entries.find { it.key == key }?.title ?: "Фото из галереи"
                                    } ?: style.backdrop.title
                                    Text("${style.format.title} · $background",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { removeCandidate = id }) { Text("Удалить") }
                            }
                        }
                    }
                }
                StudioSection.RECORDS -> RecordsList(records, showRecord, createNote, addPlan)
            }
        }
    }
    val candidate = installed.firstOrNull { it.first == removeCandidate }
    if (candidate != null) {
        AlertDialog(
            onDismissRequest = { removeCandidate = null },
            title = { Text("Удалить виджет с рабочего стола?") },
            text = { Text("Виджет «${candidate.second.kind.title}» будет удалён. Заметки и списки в разделе «Записи» сохранятся.") },
            confirmButton = {
                TextButton(onClick = { removeCandidate = null; onRemoveWidget(candidate.first) }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { removeCandidate = null }) { Text("Отмена") } }
        )
    }

}

@Composable
private fun TemplateCard(template: StudioTemplate, modifier: Modifier, open: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val ink = Color(template.style.ink)
    Column(modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = open), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.17f).clip(shape).background(template.tone)
            .border(1.dp, Color(0x26FFFFFF), shape)) {
            template.art?.let { photo ->
                Image(painterResource(photo.drawable), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (template.style.kind != WidgetKind.PHOTO) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB111218)))))
                }
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                when (template.style.kind) {
                    WidgetKind.WEATHER -> {
                        Text("Москва", color = ink, style = MaterialTheme.typography.labelLarge)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("−5°", color = ink, fontSize = 34.sp)
                            Icon(painterResource(WeatherSign.CLOUD.icon), null, Modifier.size(24.dp), tint = Color.White)
                        }
                        Text("Облачно", color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.CALENDAR -> {
                        val today = LocalDate.now()
                        val weekday = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("ru"))
                        Text(weekday.replaceFirstChar { it.uppercase() }, color = ink, style = MaterialTheme.typography.labelLarge)
                        Text(today.dayOfMonth.toString(), color = ink, fontSize = 39.sp, fontFamily = FontFamily.Serif)
                        Text(today.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("ru")),
                            color = ink, style = MaterialTheme.typography.labelMedium)
                    }
                    WidgetKind.CLOCK, WidgetKind.BOARD -> {
                        Text("09:32", color = ink, fontFamily = FontFamily.Serif, fontSize = 34.sp)
                        Text(if (template.style.kind == WidgetKind.BOARD) "Дата · заряд" else "Время и дата",
                            color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.PLAN -> {
                        Text("Планы", color = ink, style = MaterialTheme.typography.titleMedium)
                        Text("○  Доделать эскиз", color = ink, style = MaterialTheme.typography.bodySmall)
                        Text("✓  Прогулка", color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.NOTE -> {
                        Text("Заметки", color = ink, style = MaterialTheme.typography.titleMedium)
                        Text("Мысли и идеи", color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.SCHEDULE -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        WeekDay.entries.take(5).forEach { day ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(day.compact, color = ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                val event = scheduleSample[day]?.firstOrNull()
                                if (event != null) {
                                    Text(event.text, color = ink, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    WidgetKind.PHOTO -> Unit
                }
            }
        }
        Text(template.label, modifier = Modifier.padding(start = 2.dp), fontWeight = FontWeight.SemiBold)
        Text(template.style.kind.description, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun GlassPanel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(21.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .62f), shape)
        .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) { content() }
}
