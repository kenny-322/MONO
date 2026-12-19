package io.github.kenny322.mono

import android.app.TimePickerDialog
import android.content.SharedPreferences
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun rememberWeekSchedule(widgetId: Int? = null): WeekSchedule {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { ScheduleStore(context) }
    var schedule by remember(store, widgetId) { mutableStateOf(store.read(widgetId)) }
    DisposableEffect(store, widgetId) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == ScheduleStore.scheduleKey(widgetId)) schedule = store.read(widgetId)
        }
        store.observe(listener)
        schedule = store.read(widgetId)
        onDispose { store.stopObserving(listener) }
    }
    return schedule
}

@Composable
internal fun SchedulePage(
    light: Boolean, toggleTheme: () -> Unit, close: () -> Unit,
    addWidget: () -> Unit, configure: () -> Unit
) {
    val schedule = rememberWeekSchedule()
    var selected by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    StudioPage(stringResource(R.string.schedule), light, toggleTheme, close, bottomBar = {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
                .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = configure) { Text(stringResource(R.string.customize)) }
            Button(onClick = addWidget, colors = studioButtonColors(), modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.add_widget))
            }
        }
    }) {
        ScheduleFields(schedule, parseScheduleDate(selected) ?: LocalDate.now(), { selected = it.toString() })
    }
}

@Composable
internal fun ScheduleFields(
    schedule: WeekSchedule, date: LocalDate, select: (LocalDate) -> Unit, startInDayPicker: Boolean = false,
    widgetId: Int? = null
) {
    val context = LocalContext.current
    val locale = context.studioDateLocale
    val clock = SettingsStore(context).read().clock
    val use24Hours = uses24HourClock(context, clock)
    val storage = remember(context.applicationContext) { ScheduleStore(context) }
    val day = WeekDay.of(date)
    val items = schedule.eventsOn(day)
    var chooseDay by rememberSaveable { mutableStateOf(startInDayPicker) }
    var create by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var copying by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }

    fun editSchedule(change: (WeekSchedule) -> WeekSchedule) {
        if (storage.update(widgetId, change)) refreshScheduleWidgets(context.applicationContext)
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        DayArrow(if (rtl) "›" else "‹", stringResource(R.string.previous_day)) { select(date.minusDays(1)) }
        TextButton(onClick = { chooseDay = true }, modifier = Modifier.weight(1f)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(day.label), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge)
                Text(date.format(DateTimeFormatter.ofPattern("d MMMM", locale)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DayArrow(if (rtl) "‹" else "›", stringResource(R.string.next_day)) { select(date.plusDays(1)) }
    }

    if (items.isEmpty()) {
        GlassPanel { Text(stringResource(R.string.empty_schedule), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    } else {
        GlassPanel {
            items.forEach { event ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    val markDescription = stringResource(R.string.mark_event, event.text)
                    Checkbox(event.isDone(date), { editSchedule { it.toggle(event.id, date) } },
                        modifier = Modifier.semantics { contentDescription = markDescription })
                    Box(Modifier.size(7.dp).background(markerColor(event), CircleShape))
                    if (event.showTime) {
                        Text(scheduleTime(event, use24Hours, locale), style = MaterialTheme.typography.labelLarge)
                    }
                    Text(event.text, Modifier.weight(1f).clickable(role = Role.Button) { editing = event.id },
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (event.isDone(date)) TextDecoration.LineThrough else TextDecoration.None)
                    val editDescription = stringResource(R.string.edit_event_description, event.text)
                    IconButton(onClick = { editing = event.id }, modifier = Modifier.semantics {
                        contentDescription = editDescription
                    }) { Text("⋯", style = MaterialTheme.typography.titleLarge) }
                }
            }
        }
    }
    Button(onClick = { create = true }, colors = studioButtonColors(), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.add_event))
    }

    if (chooseDay) {
        AlertDialog(
            onDismissRequest = { chooseDay = false },
            title = { Text(stringResource(R.string.day_of_week)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    WeekDay.entries.forEach { option ->
                        val candidate = option.inWeekOf(date)
                        TextButton(onClick = { select(candidate); chooseDay = false }, modifier = Modifier.fillMaxWidth()) {
                            Text("${stringResource(option.label)}, ${candidate.format(DateTimeFormatter.ofPattern("d MMMM", locale))}")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { select(LocalDate.now()); chooseDay = false }) { Text(stringResource(R.string.today)) }
            },
            dismissButton = { TextButton(onClick = { chooseDay = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    val edit = editing?.let(schedule::event)
    if (create || edit != null) {
        EventDialog(edit, day, use24Hours, locale,
            close = { create = false; editing = null },
            save = { target, label, time, tint, showTime ->
                editSchedule { it.save(edit?.id, target, label, time, tint, showTime) }
                select(target.inWeekOf(date))
                create = false
                editing = null
            },
            copy = edit?.let { event -> { copying = event.id; editing = null } },
            delete = edit?.let { event -> { deleting = event.id; editing = null } }
        )
    }

    val source = copying?.let(schedule::event)
    if (source != null) {
        CopyEventDialog(source, { copying = null }) { destinations ->
            editSchedule { it.copyTo(source.id, destinations) }
            copying = null
        }
    }
    val pendingDelete = deleting?.let(schedule::event)
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_event_title)) },
            text = { Text(stringResource(R.string.delete_event_body, pendingDelete.text)) },
            confirmButton = {
                TextButton(onClick = {
                    editSchedule { it.remove(pendingDelete.id) }
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun DayArrow(symbol: String, description: String, select: () -> Unit) {
    IconButton(onClick = select, modifier = Modifier.size(48.dp)
        .semantics { contentDescription = description }) {
        Text(symbol, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun markerColor(event: ScheduleEvent): Color =
    event.tint.color?.let(::Color) ?: MaterialTheme.colorScheme.primary

@Composable
private fun EventDialog(
    event: ScheduleEvent?, initialDay: WeekDay, use24Hours: Boolean, locale: Locale, close: () -> Unit,
    save: (WeekDay, String, Int, EventTint, Boolean) -> Unit, copy: (() -> Unit)?, delete: (() -> Unit)?
) {
    val context = LocalContext.current
    var label by rememberSaveable(event?.id) { mutableStateOf(event?.text.orEmpty()) }
    var day by rememberSaveable(event?.id) { mutableStateOf(event?.day ?: initialDay) }
    var time by rememberSaveable(event?.id) { mutableStateOf(event?.minute ?: DEFAULT_EVENT_TIME) }
    var showTime by rememberSaveable(event?.id) { mutableStateOf(event?.showTime ?: false) }
    var tint by rememberSaveable(event?.id) { mutableStateOf(event?.tint ?: EventTint.DEFAULT) }
    val sample = ScheduleEvent("", day, label, time, tint)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (event == null) stringResource(R.string.new_event) else stringResource(R.string.edit_event)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(label, { label = it.take(100) }, label = { Text(stringResource(R.string.title)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().toggleable(showTime, role = Role.Checkbox) { showTime = it }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Checkbox(showTime, onCheckedChange = null)
                    Text(stringResource(R.string.show_event_time))
                }
                if (showTime) {
                    TextButton(onClick = {
                        TimePickerDialog(context, { _, hour, minute -> time = hour * 60 + minute },
                            time / 60, time % 60, use24Hours).show()
                    }) { Text(stringResource(R.string.event_time, scheduleTime(sample, use24Hours, locale))) }
                }
                Text(stringResource(R.string.day_of_week))
                ChoiceRow(WeekDay.entries, day, { stringResource(it.compact) }) { day = it }
                Text(stringResource(R.string.color))
                ChoiceRow(EventTint.entries, tint, { stringResource(it.label) }) { tint = it }
                if (copy != null || delete != null) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        if (copy != null) TextButton(onClick = copy) { Text(stringResource(R.string.copy)) }
                        if (delete != null) TextButton(onClick = delete) { Text(stringResource(R.string.delete)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { save(day, label, time, tint, showTime) }, enabled = label.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun CopyEventDialog(event: ScheduleEvent, close: () -> Unit, copy: (Set<WeekDay>) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.copy_event_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WeekDay.entries.filterNot { it == event.day }.forEach { day ->
                    val bit = 1 shl day.ordinal
                    val dayDescription = stringResource(day.label)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(selected and bit != 0, { selected = selected xor bit },
                            modifier = Modifier.semantics { contentDescription = dayDescription })
                        Text(stringResource(day.label))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { copy(WeekDay.entries.filter { selected and (1 shl it.ordinal) != 0 }.toSet()) },
                enabled = selected != 0) { Text(stringResource(R.string.copy)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}


@Composable
internal fun RecordedSchedule(widgetIds: List<Int>, initialWidget: Int?) {
    val context = LocalContext.current
    var choice by rememberSaveable { mutableStateOf(initialWidget) }
    val selectedWidget = widgetIds.singleOrNull() ?: choice?.takeIf { it in widgetIds }
    if (widgetIds.size > 1 && selectedWidget == null) {
        widgetIds.forEachIndexed { index, id ->
            GlassPanel(onClick = { choice = id }) {
                Text(stringResource(R.string.numbered_schedule, index + 1))
            }
        }
        return
    }
    if (widgetIds.size > 1) {
        TextButton(onClick = { choice = null }) {
            Text("‹ " + stringResource(R.string.numbered_schedule, widgetIds.indexOf(selectedWidget) + 1))
        }
    }
    androidx.compose.runtime.key(selectedWidget) {
        val schedule = rememberWeekSchedule(selectedWidget)
        var date by rememberSaveable {
            mutableStateOf((selectedWidget?.let { ScheduleStore(context).selection(it).date } ?: LocalDate.now()).toString())
        }
        ScheduleFields(schedule, parseScheduleDate(date) ?: LocalDate.now(), { date = it.toString() }, widgetId = selectedWidget)
    }
}
