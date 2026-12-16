package io.github.kenny322.mono

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsPage(value: StudioSettings, change: (StudioSettings) -> Unit, close: () -> Unit) {
    var search by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    StudioPage("Настройки", value.light, { change(value.copy(light = !value.light)) }, close) {
        Text("Система", style = MaterialTheme.typography.titleLarge)
        GlassPanel {
            Text("Интервал смены фотографий")
            ChoiceRow(listOf(15, 30, 60), value.photoInterval, { "$it мин" }) { change(value.copy(photoInterval = it)) }
            HorizontalDivider()
            SettingSwitch("Дата и подпись на фото", value.photoCaption) { change(value.copy(photoCaption = it)) }
            Text("Дата берётся из файла, если она в нём есть. Место можно вписать в редакторе.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            SettingSwitch("Обновлять в фоне", value.background) { change(value.copy(background = it)) }
            Text("Для слайд-шоу, погоды и мини-модулей. Android может отложить обновление.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            Text("Формат времени")
            ChoiceRow(ClockFormat.entries, value.clock, ClockFormat::label) { change(value.copy(clock = it)) }
        }
        Text("Погода", style = MaterialTheme.typography.titleLarge)
        GlassPanel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Город")
                    Text(value.city.name, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { search = true }) { Text("Изменить") }
            }
            HorizontalDivider()
            Text("Единицы температуры")
            ChoiceRow(listOf(false, true), value.fahrenheit, { if (it) "°F" else "°C" }) { change(value.copy(fahrenheit = it)) }
        }
        Text("О приложении", style = MaterialTheme.typography.titleLarge)
        GlassPanel {
            TextButton(onClick = { help = true }) { Text("Как пользоваться") }
            TextButton(onClick = { openLink(context, "https://github.com/kenny-322/MONO/issues") }) { Text("Поддержка на GitHub") }
            TextButton(onClick = { openLink(context, "https://github.com/kenny-322/MONO/blob/main/PHOTO_CREDITS.md") }) {
                Text("Источники фотографий")
            }
            TextButton(onClick = { openLink(context, "https://open-meteo.com/") }) { Text("Данные погоды · Open-Meteo") }
        }
    }
    if (search) CityDialog(value.city, close = { search = false }) {
        change(value.copy(city = it))
        search = false
    }
    if (help) AlertDialog(
        onDismissRequest = { help = false }, title = { Text("Как пользоваться") },
        text = { Text("Открой шаблон, нажми «Настроить» для правок и добавь виджет на рабочий стол. Удерживай установленный виджет, чтобы изменить размер. Заметки и списки можно создать в разделе «Записи».") },
        confirmButton = { TextButton(onClick = { help = false }) { Text("Понятно") } }
    )
}

@Composable
internal fun CityDialog(current: WeatherCity, close: () -> Unit, choose: (WeatherCity) -> Unit) {
    var query by rememberSaveable { mutableStateOf(current.name) }
    var results by remember { mutableStateOf<List<WeatherCity>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Город для погоды") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(query, { query = it.take(80) }, label = { Text("Город") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val term = query.trim()
                    loading = true
                    status = ""
                    scope.launch {
                        try {
                            results = withContext(Dispatchers.IO) { findCities(term) }
                            if (results.isEmpty()) status = "Город не найден"
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            results = emptyList()
                            status = "Не удалось выполнить поиск. Проверь подключение."
                        } finally {
                            loading = false
                        }
                    }
                }, enabled = query.trim().length >= 2 && !loading, colors = studioButtonColors()) {
                    Text(if (loading) "Поиск…" else "Найти")
                }
                if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                results.forEach { city ->
                    TextButton(onClick = { choose(city) }) { Text(listOf(city.name, city.region).filter(String::isNotEmpty).joinToString(" · ")) }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Закрыть") } }
    )
}

@Composable
internal fun RecordsList(
    records: List<StudioRecord>, open: (StudioRecord) -> Unit, createNote: () -> Unit,
    addPlan: (String, Long?) -> Unit, reminderAccessRevision: Int
) {
    var plans by rememberSaveable { mutableStateOf(false) }
    val kind = if (plans) WidgetKind.PLAN else WidgetKind.NOTE
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!plans, { plans = false }, { Text("Заметки") })
        FilterChip(plans, { plans = true }, { Text("Планы") })
    }
    if (plans) {
        NewPlanFields(reminderAccessRevision = reminderAccessRevision, add = addPlan)
    } else {
        Button(onClick = createNote, colors = studioButtonColors()) { Text("Новая заметка") }
    }
    val entries = records.filter { it.kind == kind }
    if (entries.isEmpty()) Text(if (plans) "Здесь будут планы." else "Здесь будут заметки.",
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    entries.forEach { record ->
        GlassPanel(onClick = { open(record) }) {
            val singlePlan = record.source.tasks.singleOrNull().takeIf { record.kind == WidgetKind.PLAN }
            Text(record.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (singlePlan?.done == true) TextDecoration.LineThrough else TextDecoration.None)
            singlePlan?.pendingReminder?.let { PlanReminderLabel(it) }
            if (record.kind == WidgetKind.PLAN && record.source.tasks.size > 1) {
                Text("Выполнено ${record.source.tasks.count { it.done }} из ${record.source.tasks.size}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                record.source.tasks.mapNotNull { it.pendingReminder }.minOrNull()?.let { PlanReminderLabel(it) }
            } else if (record.kind == WidgetKind.NOTE && record.source.note.isNotBlank()) {
                Text(record.source.note, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun RecordPage(
    record: StudioRecord, light: Boolean, toggleTheme: () -> Unit, exists: Boolean, close: () -> Unit,
    change: (StudioRecord) -> Unit, reminderAccessRevision: Int, save: () -> Unit, use: () -> Unit, delete: () -> Unit
) {
    val style = record.source
    var confirm by rememberSaveable { mutableStateOf(false) }
    var reminderDraft by rememberSaveable(record.id) { mutableStateOf(style.tasks.singleOrNull()?.reminderAt) }
    StudioPage(if (record.kind == WidgetKind.NOTE) "Заметки" else "Планы", light, toggleTheme, close) {
        GlassPanel {
            if (record.kind == WidgetKind.NOTE) {
                OutlinedTextField(style.title, { change(record.copy(source = style.copy(title = it.take(40)))) },
                    label = { Text("Название") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(style.note, { change(record.copy(source = style.copy(note = it.take(1600)))) },
                    label = { Text("Заметка") }, modifier = Modifier.fillMaxWidth(), minLines = 6, maxLines = 12)
            } else if (style.tasks.size <= 1) {
                val plan = style.tasks.firstOrNull()
                OutlinedTextField(plan?.text.orEmpty(), { value ->
                    val updated = (plan ?: PlanItem.create("")).copy(text = value.take(100), reminderAt = reminderDraft)
                    change(record.copy(source = style.copy(tasks = listOf(updated))))
                }, label = { Text("План") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                PlanReminderField(reminderDraft, enabled = plan?.done != true) { time ->
                    reminderDraft = time
                    if (plan != null) change(record.copy(source = style.copy(tasks = listOf(plan.copy(reminderAt = time)))))
                }
                if (reminderDraft != null && plan?.done != true) PlanReminderAccess(reminderAccessRevision)
                if (plan != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(plan.done, { change(record.copy(source = style.copy(tasks = listOf(plan.copy(done = it))))) })
                        Text("Выполнено")
                    }
                }
            } else {
                PlanFields(style, reminderAccessRevision = reminderAccessRevision) { change(record.copy(source = it)) }
            }
        }
        val hasContent = if (record.kind == WidgetKind.PLAN) style.tasks.any { it.text.isNotBlank() }
            else style.title.isNotBlank() || style.note.isNotBlank()
        Button(onClick = save, enabled = hasContent, colors = studioButtonColors(), modifier = Modifier.fillMaxWidth()) {
            Text("Сохранить")
        }
        TextButton(onClick = use, enabled = hasContent) { Text("Создать виджет из записи") }
        if (exists) TextButton(onClick = { confirm = true }) { Text("Удалить запись") }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text("Удалить запись?") },
        text = { Text("Установленные виджеты сохранят копию содержимого.") },
        confirmButton = { TextButton(onClick = delete) { Text("Удалить") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } }
    )
}

@Composable
internal fun PlanFields(
    style: WidgetStyle, reminderAccessRevision: Int? = null, change: (WidgetStyle) -> Unit
) {
    style.tasks.forEach { item ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(item.done, { done -> change(style.copy(tasks = style.tasks.map {
                if (it.id == item.id) it.copy(done = done) else it
            })) })
            Text(item.text, Modifier.weight(1f))
            TextButton(onClick = { change(style.copy(tasks = style.tasks.filterNot { it.id == item.id })) }) { Text("Удалить") }
        }
        if (reminderAccessRevision != null && !item.done) {
            PlanReminderField(item.reminderAt) { time ->
                change(style.copy(tasks = style.tasks.map {
                    if (it.id == item.id) it.copy(reminderAt = time) else it
                }))
            }
        }
    }
    if (reminderAccessRevision == null) {
        EntryField("Добавить план", enabled = style.tasks.size < 30) { text ->
            change(style.copy(tasks = style.tasks + PlanItem.create(text)))
        }
    } else {
        NewPlanFields(enabled = style.tasks.size < 30, reminderAccessRevision = reminderAccessRevision) { text, time ->
            change(style.copy(tasks = style.tasks + PlanItem.create(text, time)))
        }
        if (style.tasks.any { it.pendingReminder != null }) PlanReminderAccess(reminderAccessRevision)
    }
}

@Composable
private fun NewPlanFields(enabled: Boolean = true, reminderAccessRevision: Int, add: (String, Long?) -> Unit) {
    var reminder by rememberSaveable { mutableStateOf<Long?>(null) }
    EntryField("Добавить план", enabled = enabled) { text ->
        add(text, reminder)
        reminder = null
    }
    PlanReminderField(reminder, enabled = enabled) { reminder = it }
    if (reminder != null) PlanReminderAccess(reminderAccessRevision)
}

@Composable
internal fun EntryField(label: String, enabled: Boolean = true, submit: (String) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val canAdd = enabled && input.isNotBlank()
    fun add() {
        if (!canAdd) return
        submit(input.trim())
        input = ""
    }
    OutlinedTextField(
        value = input, onValueChange = { input = it.take(100) },
        label = { Text(label) }, singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = {
            IconButton(onClick = ::add, enabled = canAdd,
                modifier = Modifier.semantics { contentDescription = label }) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
        }
    )
}

@Composable
internal fun StudioPage(title: String, light: Boolean, toggleTheme: () -> Unit, close: () -> Unit,
    bottomBar: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = { Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) { StudioHeader(title, light, toggleTheme, close) } },
        bottomBar = bottomBar
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).background(studioBackground())
            .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = change)
    }
}

private fun openLink(context: android.content.Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
}
