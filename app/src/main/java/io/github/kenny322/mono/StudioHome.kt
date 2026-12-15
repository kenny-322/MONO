package io.github.kenny322.mono

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class StudioSection(val label: String) {
    CATALOG("Шаблоны"), WIDGETS("Виджеты"), RECORDS("Записи")
}

internal data class StudioTemplate(val label: String, val style: WidgetStyle, val highlight: String,
    val art: StudioPhoto? = null, val tone: Color = Color(0xFF252720))

private val gallery = listOf(
    StudioTemplate("Орбита", WidgetStyle.fresh(WidgetKind.CLOCK).copy(
        font = WidgetFont.SERIF, photos = listOf(StudioPhoto.NIGHT.key), photoShade = 42, border = false
    ), "09:32", StudioPhoto.NIGHT),
    StudioTemplate("Прогноз", WidgetStyle.fresh(WidgetKind.WEATHER).copy(
        photos = listOf(StudioPhoto.RIDGE.key), photoShade = 55, border = false
    ), "☁", StudioPhoto.RIDGE),
    StudioTemplate("Планы", WidgetStyle.fresh(WidgetKind.PLAN).copy(
        backdrop = Backdrop.SOLID, background = 0xFFEBE5D4.toInt(), ink = 0xFF323129.toInt(), opacity = 100
    ), "✓", tone = Color(0xFFE8E1D0)),
    StudioTemplate("Календарь", WidgetStyle.fresh(WidgetKind.CALENDAR).copy(font = WidgetFont.SERIF), "15"),
    StudioTemplate("Заметка", WidgetStyle.fresh(WidgetKind.NOTE).copy(
        font = WidgetFont.MONO, backdrop = Backdrop.SOLID, background = 0xFF2D3937.toInt(), opacity = 100
    ), "≡", tone = Color(0xFF303C3A)),
    StudioTemplate("Восход Земли", WidgetStyle.fresh(WidgetKind.PHOTO).copy(
        photos = listOf(StudioPhoto.EARTH.key), backdrop = Backdrop.CLEAR
    ), "", StudioPhoto.EARTH),
    StudioTemplate("Панель", WidgetStyle.fresh(WidgetKind.BOARD).copy(
        photos = listOf(StudioPhoto.NIGHT.key), photoShade = 58, progress = true
    ), "09:32", tone = Color(0xFF30343A)),
    StudioTemplate("Альбом", WidgetStyle.fresh(WidgetKind.PHOTO).copy(
        photos = StudioPhoto.entries.map { it.key }, backdrop = Backdrop.CLEAR
    ), "", StudioPhoto.RIDGE)
)

@Composable
internal fun StudioHeader(title: String, light: Boolean, toggleTheme: () -> Unit, back: (() -> Unit)? = null,
    settings: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (back != null) TextButton(onClick = back) { Text("‹ Назад") }
        Text(title, Modifier.weight(1f).padding(start = 10.dp), fontFamily = FontFamily.Serif,
            fontSize = if (back == null) 32.sp else 25.sp, fontWeight = FontWeight.Medium)
        TextButton(onClick = toggleTheme) { Text(if (light) "Тёмная" else "Светлая") }
        if (settings != null) TextButton(onClick = settings) { Text("Настройки") }
    }
}

@Composable
internal fun StudioHome(
    section: StudioSection, setSection: (StudioSection) -> Unit, light: Boolean, toggleTheme: () -> Unit,
    settings: () -> Unit, installed: List<Pair<Int, WidgetStyle>>, presets: List<Pair<String, WidgetStyle>>,
    records: List<StudioRecord>, showRecord: (StudioRecord) -> Unit, createRecord: (WidgetKind) -> Unit,
    onNew: (WidgetStyle) -> Unit, onOpen: (Int) -> Unit, onRemovePreset: (String) -> Unit
) {
    var reveal by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { reveal = true }
    val entrance by animateFloatAsState(if (reveal) 1f else 0f, tween(220), label = "Появление студии")
    Scaffold(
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
                        }
                    }
                    if (presets.isNotEmpty()) Text("Мои шаблоны", style = MaterialTheme.typography.titleLarge)
                    presets.forEach { (key, style) ->
                        GlassPanel {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(style.displayTitle, Modifier.weight(1f))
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
                        GlassPanel(onClick = { onOpen(id) }) {
                            Text(style.displayTitle, fontWeight = FontWeight.SemiBold)
                            Text("${style.kind.title} · ${style.backdrop.title}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                StudioSection.RECORDS -> RecordsList(records, showRecord, createRecord)
            }
        }
    }
}

@Composable
private fun TemplateCard(template: StudioTemplate, modifier: Modifier, open: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val lightCard = template.style.ink == 0xFF323129.toInt()
    val ink = if (lightCard) Color(0xFF292923) else Color(0xFFF5F4EB)
    Column(modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = open), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.17f).clip(shape).background(template.tone)
            .border(1.dp, Color(0x19FFFFFF), shape)) {
            template.art?.let { photo ->
                Image(painterResource(photo.drawable), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (template.highlight.isNotEmpty()) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB111218)))))
                }
            }
            if (template.highlight.isNotEmpty()) Text(template.highlight,
                Modifier.align(Alignment.BottomStart).padding(horizontal = 15.dp, vertical = 9.dp),
                color = ink, fontFamily = FontFamily.Serif, fontSize = 39.sp)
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
