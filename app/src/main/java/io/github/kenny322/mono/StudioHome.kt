package io.github.kenny322.mono

import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import androidx.compose.ui.platform.LocalContext

internal enum class StudioSection(val label: Int) {
    CATALOG(R.string.templates), WIDGETS(R.string.widgets), RECORDS(R.string.entries)
}

private data class StudioTemplate(
    val label: Int, val style: WidgetStyle, val art: StudioPhoto? = null,
    val tone: Color = Color(0xFF252720)
)

private val gallery = listOf(
    StudioTemplate(R.string.time_and_date, WidgetStyle.fresh(WidgetKind.CLOCK).copy(
        font = WidgetFont.SERIF, photos = listOf(StudioPhoto.NIGHT.key), photoShade = 42, border = false
    ), StudioPhoto.NIGHT),
    StudioTemplate(R.string.weather, WidgetStyle.fresh(WidgetKind.WEATHER).copy(
        backdrop = Backdrop.SOLID, background = 0xFF3F5E76.toInt(), opacity = 100, border = false
    ), tone = Color(0xFF3F5E76)),
    StudioTemplate(R.string.calendar, WidgetStyle.fresh(WidgetKind.CALENDAR).copy(
        font = WidgetFont.SERIF, backdrop = Backdrop.SOLID, background = 0xFFF0EAE0.toInt(),
        opacity = 100, ink = 0xFF302D2A.toInt(), border = false
    ), tone = Color(0xFFF0EAE0)),
    StudioTemplate(R.string.photo_widget, WidgetStyle.fresh(WidgetKind.PHOTO).copy(
        photos = StudioPhoto.photoWidget.map { it.key }, backdrop = Backdrop.CLEAR
    ), StudioPhoto.PEAKS),
    StudioTemplate(R.string.plans, WidgetStyle.fresh(WidgetKind.PLAN).copy(
        backdrop = Backdrop.SOLID, background = 0xFFEBE5D4.toInt(), ink = 0xFF323129.toInt(), opacity = 100
    ), tone = Color(0xFFE8E1D0)),
    StudioTemplate(R.string.notes, WidgetStyle.fresh(WidgetKind.NOTE).copy(
        font = WidgetFont.MONO, backdrop = Backdrop.SOLID, background = 0xFF2D3937.toInt(), opacity = 100
    ), tone = Color(0xFF303C3A)),
    StudioTemplate(R.string.schedule, WidgetStyle.fresh(WidgetKind.SCHEDULE), tone = Color(0xFF353638)),
    StudioTemplate(R.string.dashboard_template, WidgetStyle.fresh(WidgetKind.BOARD).copy(
        photos = listOf(StudioPhoto.NIGHT.key), photoShade = 58, progress = true
    ), StudioPhoto.NIGHT, Color(0xFF30343A))
)

@Composable
internal fun StudioHeader(title: String, light: Boolean, toggleTheme: () -> Unit, back: (() -> Unit)? = null,
    settings: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (back != null) TextButton(onClick = back) { Text(stringResource(R.string.back)) }
        Text(title, Modifier.weight(1f).padding(start = 10.dp), fontFamily = FontFamily.Serif,
            fontSize = if (back == null) 32.sp else 24.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        ThemeToggle(light, toggleTheme)
        if (settings != null) TextButton(onClick = settings) { Text(stringResource(R.string.settings)) }
    }
}

@Composable
private fun ThemeToggle(light: Boolean, toggleTheme: () -> Unit) {
    val transition = updateTransition(light, label = "Тема MONO")
    val solar by transition.animateFloat(transitionSpec = { tween(200) }, label = "Солнце") { if (it) 1f else 0f }
    val color = MaterialTheme.colorScheme.onSurface
    val description = stringResource(if (light) R.string.switch_dark else R.string.switch_light)
    IconButton(onClick = toggleTheme, modifier = Modifier.semantics { contentDescription = description }) {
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
    records: List<StudioRecord>, showRecord: (StudioRecord) -> Unit, createNote: () -> Unit, addPlan: (String, Long?) -> Unit,
    reminderAccessRevision: Int, initialRecordsKind: WidgetKind, initialScheduleWidget: Int?,
    onNew: (WidgetStyle) -> Unit, onOpenSchedule: () -> Unit, onOpen: (Int) -> Unit,
    onRemoveWidget: (Int) -> Unit, onRemovePreset: (String) -> Unit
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
                        }, fontSize = 21.sp) }, label = { Text(stringResource(tab.label)) }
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
            if (section != StudioSection.CATALOG) {
                Text(stringResource(section.label), fontFamily = FontFamily.Serif, fontSize = 31.sp)
            }
            when (section) {
                StudioSection.CATALOG -> {
                    gallery.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { template ->
                                TemplateCard(template, Modifier.weight(1f)) {
                                    if (template.style.kind == WidgetKind.SCHEDULE) onOpenSchedule()
                                    else onNew(template.style)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if (presets.isNotEmpty()) Text(stringResource(R.string.my_templates), style = MaterialTheme.typography.titleLarge)
                    presets.forEach { (key, style) ->
                        GlassPanel {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(style.kind.title), Modifier.weight(1f))
                                TextButton(onClick = { onNew(style) }) { Text(stringResource(R.string.open)) }
                                TextButton(onClick = { onRemovePreset(key) }) { Text(stringResource(R.string.delete)) }
                            }
                        }
                    }
                }
                StudioSection.WIDGETS -> {
                    if (installed.isEmpty()) GlassPanel {
                        Text(stringResource(R.string.no_installed_widgets))
                        TextButton(onClick = { setSection(StudioSection.CATALOG) }) { Text(stringResource(R.string.choose_template)) }
                    }
                    installed.forEach { (id, style) ->
                        GlassPanel {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onOpen(id) }
                                    .padding(vertical = 8.dp)) {
                                    Text(stringResource(style.kind.title), fontWeight = FontWeight.SemiBold)
                                    val background = style.photo?.let { key ->
                                        StudioPhoto.entries.find { it.key == key }?.let { stringResource(it.title) } ?: stringResource(R.string.gallery_photo)
                                    } ?: stringResource(style.backdrop.title)
                                    Text("${stringResource(style.format.title)} · $background",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { removeCandidate = id }) { Text(stringResource(R.string.delete)) }
                            }
                        }
                    }
                }
                StudioSection.RECORDS -> RecordsList(records, showRecord, createNote, addPlan, reminderAccessRevision, initialRecordsKind,
                    installed.filter { it.second.kind == WidgetKind.SCHEDULE }.map { it.first }.sorted(), initialScheduleWidget)
            }
        }
    }
    val candidate = installed.firstOrNull { it.first == removeCandidate }
    if (candidate != null) {
        AlertDialog(
            onDismissRequest = { removeCandidate = null },
            title = { Text(stringResource(R.string.remove_widget_title)) },
            text = { Text(stringResource(R.string.remove_widget_body, stringResource(candidate.second.kind.title))) },
            confirmButton = {
                TextButton(onClick = { removeCandidate = null; onRemoveWidget(candidate.first) }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { removeCandidate = null }) { Text(stringResource(R.string.cancel)) } }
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
                        Text(stringResource(R.string.moscow), color = ink, style = MaterialTheme.typography.labelLarge)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("−5°", color = ink, fontSize = 34.sp)
                            Icon(painterResource(WeatherSign.CLOUD.icon), null, Modifier.size(24.dp), tint = Color.White)
                        }
                        Text(stringResource(R.string.cloudy), color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.CALENDAR -> {
                        val today = LocalDate.now()
                        val weekday = today.dayOfWeek.getDisplayName(TextStyle.FULL, LocalContext.current.studioDateLocale)
                        Text(weekday.replaceFirstChar { it.uppercase() }, color = ink, style = MaterialTheme.typography.labelLarge)
                        Text(today.dayOfMonth.toString(), color = ink, fontSize = 39.sp, fontFamily = FontFamily.Serif)
                        Text(today.month.getDisplayName(TextStyle.FULL_STANDALONE, LocalContext.current.studioDateLocale),
                            color = ink, style = MaterialTheme.typography.labelMedium)
                    }
                    WidgetKind.CLOCK, WidgetKind.BOARD -> {
                        Text("09:32", color = ink, fontFamily = FontFamily.Serif, fontSize = 34.sp)
                        val caption = if (template.style.kind == WidgetKind.BOARD) {
                            stringResource(R.string.dashboard_caption)
                        } else {
                            LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                                .withLocale(LocalContext.current.studioDateLocale))
                        }
                        Text(caption, color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.PLAN -> {
                        Text(stringResource(R.string.plans), color = ink, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.sample_plan_open), color = ink, style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.sample_plan_done), color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.NOTE -> {
                        Text(stringResource(R.string.notes), color = ink, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.sample_note), color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.SCHEDULE -> {
                        Text(stringResource(R.string.sample_schedule_title), color = ink, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.sample_schedule_morning), color = ink, style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.sample_schedule_afternoon), color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                    WidgetKind.PHOTO -> Unit
                }
            }
        }
        Text(
            stringResource(template.label),
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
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
