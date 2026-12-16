package io.github.kenny322.mono

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun ScheduleFields(schedule: WeekSchedule, change: (WeekSchedule) -> Unit) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    Text("События", style = MaterialTheme.typography.titleLarge)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        schedule.days.forEach { day ->
            key(day) {
                GlassPanel(Modifier.width(212.dp)) {
                    Text(day.label, style = MaterialTheme.typography.titleMedium)
                    val events = schedule.eventsOn(day)
                    EntryField("Добавить событие", enabled = events.size < MAX_EVENTS_PER_DAY) { text ->
                        change(schedule.withEvents(day, events + ScheduleEvent.create(text)))
                    }
                    events.forEach { event ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(event.done, { checked ->
                                change(schedule.withEvents(day, events.map {
                                    if (it.id == event.id) it.copy(done = checked) else it
                                }))
                            })
                            TextButton(onClick = { editingId = event.id }, modifier = Modifier.weight(1f)) {
                                Text(event.text, modifier = Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    textDecoration = if (event.done) TextDecoration.LineThrough else TextDecoration.None)
                            }
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Добавить выходные", Modifier.weight(1f))
        Checkbox(schedule.weekends, { change(schedule.copy(weekends = it)) })
    }

    val editingDay = schedule.days.firstOrNull { day -> schedule.eventsOn(day).any { it.id == editingId } }
    val event = editingDay?.let { day -> schedule.eventsOn(day).firstOrNull { it.id == editingId } }
    if (editingDay != null && event != null) {
        key(event.id) {
            var label by rememberSaveable { mutableStateOf(event.text) }
            var tint by rememberSaveable { mutableStateOf(event.tint) }
            AlertDialog(
                onDismissRequest = { editingId = null },
                title = { Text(editingDay.label) },
                text = {
                    Column {
                        OutlinedTextField(label, { label = it.take(100) }, label = { Text("Событие") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true)
                        ChoiceRow(EventTint.entries, tint, EventTint::label) { tint = it }
                        TextButton(onClick = {
                            change(schedule.withEvents(editingDay, schedule.eventsOn(editingDay).filterNot { it.id == event.id }))
                            editingId = null
                        }) { Text("Удалить событие") }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        change(schedule.withEvents(editingDay, schedule.eventsOn(editingDay).map {
                            if (it.id == event.id) it.copy(text = label.trim(), tint = tint) else it
                        }))
                        editingId = null
                    }, enabled = label.isNotBlank()) { Text("Сохранить") }
                },
                dismissButton = { TextButton(onClick = { editingId = null }) { Text("Отмена") } }
            )
        }
    }
}
