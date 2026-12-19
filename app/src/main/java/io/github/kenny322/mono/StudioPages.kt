package io.github.kenny322.mono

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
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
    var selectLanguage by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    StudioPage(stringResource(R.string.settings), value.light, { change(value.copy(light = !value.light)) }, close) {
        GlassPanel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.language), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { selectLanguage = true }) { Text(value.language.label) }
            }
        }
        Text(stringResource(R.string.system_settings), style = MaterialTheme.typography.titleLarge)
        GlassPanel {
            Text(stringResource(R.string.photo_interval))
            ChoiceRow(listOf(15, 30, 60), value.photoInterval, { stringResource(R.string.minutes, it) }) { change(value.copy(photoInterval = it)) }
            HorizontalDivider()
            SettingSwitch(stringResource(R.string.photo_caption), value.photoCaption) { change(value.copy(photoCaption = it)) }
            Text(stringResource(R.string.photo_caption_help),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            SettingSwitch(stringResource(R.string.background_updates), value.background) { change(value.copy(background = it)) }
            Text(stringResource(R.string.background_updates_help),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            Text(stringResource(R.string.time_format))
            ChoiceRow(ClockFormat.entries, value.clock, { stringResource(it.label) }) { change(value.copy(clock = it)) }
        }
        Text(stringResource(R.string.weather), style = MaterialTheme.typography.titleLarge)
        GlassPanel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.city))
                    Text(value.city.displayName(context), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { search = true }) { Text(stringResource(R.string.edit)) }
            }
            HorizontalDivider()
            Text(stringResource(R.string.temperature_units))
            ChoiceRow(listOf(false, true), value.fahrenheit, { if (it) "°F" else "°C" }) { change(value.copy(fahrenheit = it)) }
        }
        val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
        Text(stringResource(R.string.about), style = MaterialTheme.typography.titleLarge)
        GlassPanel {
            Text(stringResource(R.string.version, version))
            TextButton(onClick = { help = true }) { Text(stringResource(R.string.help)) }
            TextButton(onClick = { openLink(context, "https://github.com/kenny-322/MONO/issues") }) { Text(stringResource(R.string.github_support)) }
            TextButton(onClick = { openLink(context, "https://github.com/kenny-322/MONO/blob/main/PHOTO_CREDITS.md") }) {
                Text(stringResource(R.string.photo_credits))
            }
            TextButton(onClick = { openLink(context, "https://open-meteo.com/") }) { Text(stringResource(R.string.weather_credits)) }
        }
    }
    if (selectLanguage) AlertDialog(
        onDismissRequest = { selectLanguage = false },
        title = { Text(stringResource(R.string.language)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                StudioLanguage.entries.forEach { language ->
                    val selected = language == value.language
                    Row(
                        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
                            selectLanguage = false
                            if (!selected) change(value.copy(language = language))
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected, onClick = null, modifier = Modifier.padding(12.dp))
                        Text(language.label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { selectLanguage = false }) { Text(stringResource(R.string.cancel)) } }
    )
    if (search) CityDialog(value.city, close = { search = false }) {
        change(value.copy(city = it))
        search = false
    }
    if (help) AlertDialog(
        onDismissRequest = { help = false }, title = { Text(stringResource(R.string.help)) },
        text = { Text(stringResource(R.string.help_body)) },
        confirmButton = { TextButton(onClick = { help = false }) { Text(stringResource(R.string.got_it)) } }
    )
}

@Composable
internal fun CityDialog(current: WeatherCity, close: () -> Unit, choose: (WeatherCity) -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf(current.displayName(context)) }
    var results by remember { mutableStateOf<List<WeatherCity>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.weather_city)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(query, { query = it.take(80) }, label = { Text(stringResource(R.string.city)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val term = query.trim()
                    loading = true
                    status = ""
                    scope.launch {
                        try {
                            results = withContext(Dispatchers.IO) { findCities(term, SettingsStore(context).language().tag) }
                            if (results.isEmpty()) status = context.getString(R.string.city_not_found)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            results = emptyList()
                            status = context.getString(R.string.city_search_failed)
                        } finally {
                            loading = false
                        }
                    }
                }, enabled = query.trim().length >= 2 && !loading, colors = studioButtonColors()) {
                    Text(if (loading) stringResource(R.string.searching) else stringResource(R.string.search))
                }
                if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                results.forEach { city ->
                    TextButton(onClick = { choose(city) }) { Text(listOf(city.name, city.region).filter(String::isNotEmpty).joinToString(" · ")) }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
internal fun RecordsList(
    records: List<StudioRecord>, open: (StudioRecord) -> Unit, createNote: () -> Unit,
    addPlan: (String, Long?) -> Unit, reminderAccessRevision: Int,
    initialKind: WidgetKind, scheduleWidgets: List<Int>, initialScheduleWidget: Int?
) {
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(WidgetKind.NOTE, WidgetKind.PLAN, WidgetKind.SCHEDULE).forEach { option ->
            FilterChip(kind == option, { kind = option }, { Text(stringResource(option.title)) })
        }
    }
    if (kind == WidgetKind.SCHEDULE) {
        RecordedSchedule(scheduleWidgets, initialScheduleWidget)
        return
    }
    val plans = kind == WidgetKind.PLAN
    if (plans) {
        NewPlanFields(reminderAccessRevision = reminderAccessRevision, add = addPlan)
    } else {
        Button(onClick = createNote, colors = studioButtonColors()) { Text(stringResource(R.string.new_note)) }
    }
    val entries = records.filter { it.kind == kind }
    if (entries.isEmpty()) Text(if (plans) stringResource(R.string.empty_plans) else stringResource(R.string.empty_notes),
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    entries.forEach { record ->
        GlassPanel(onClick = { open(record) }) {
            val singlePlan = record.source.tasks.singleOrNull().takeIf { record.kind == WidgetKind.PLAN }
            Text(record.title(LocalContext.current), style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (singlePlan?.done == true) TextDecoration.LineThrough else TextDecoration.None)
            singlePlan?.pendingReminder?.let { PlanReminderLabel(it) }
            if (record.kind == WidgetKind.PLAN && record.source.tasks.size > 1) {
                Text(stringResource(R.string.plan_progress, record.source.tasks.count { it.done }, record.source.tasks.size),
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
    StudioPage(if (record.kind == WidgetKind.NOTE) stringResource(R.string.notes) else stringResource(R.string.plans), light, toggleTheme, close) {
        GlassPanel {
            if (record.kind == WidgetKind.NOTE) {
                OutlinedTextField(style.title, { change(record.copy(source = style.copy(title = it.take(40)))) },
                    label = { Text(stringResource(R.string.title)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(style.note, { change(record.copy(source = style.copy(note = it.take(1600)))) },
                    label = { Text(stringResource(R.string.note)) }, modifier = Modifier.fillMaxWidth(), minLines = 6, maxLines = 12)
            } else if (style.tasks.size <= 1) {
                val plan = style.tasks.firstOrNull()
                OutlinedTextField(plan?.text.orEmpty(), { value ->
                    val updated = (plan ?: PlanItem.create("")).copy(text = value.take(100), reminderAt = reminderDraft)
                    change(record.copy(source = style.copy(tasks = listOf(updated))))
                }, label = { Text(stringResource(R.string.plan)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                PlanReminderField(reminderDraft, enabled = plan?.done != true) { time ->
                    reminderDraft = time
                    if (plan != null) change(record.copy(source = style.copy(tasks = listOf(plan.copy(reminderAt = time)))))
                }
                if (reminderDraft != null && plan?.done != true) PlanReminderAccess(reminderAccessRevision)
                if (plan != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(plan.done, { change(record.copy(source = style.copy(tasks = listOf(plan.copy(done = it))))) })
                        Text(stringResource(R.string.completed))
                    }
                }
            } else {
                PlanFields(style, reminderAccessRevision = reminderAccessRevision) { change(record.copy(source = it)) }
            }
        }
        val hasContent = if (record.kind == WidgetKind.PLAN) style.tasks.any { it.text.isNotBlank() }
            else style.title.isNotBlank() || style.note.isNotBlank()
        Button(onClick = save, enabled = hasContent, colors = studioButtonColors(), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.save))
        }
        TextButton(onClick = use, enabled = hasContent) { Text(stringResource(R.string.widget_from_entry)) }
        if (exists) TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.delete_entry)) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text(stringResource(R.string.delete_entry_title)) },
        text = { Text(stringResource(R.string.delete_entry_body)) },
        confirmButton = { TextButton(onClick = delete) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } }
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
            TextButton(onClick = { change(style.copy(tasks = style.tasks.filterNot { it.id == item.id })) }) { Text(stringResource(R.string.delete)) }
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
        EntryField(stringResource(R.string.add_plan), enabled = style.tasks.size < 30) { text ->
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
    EntryField(stringResource(R.string.add_plan), enabled = enabled) { text ->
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
