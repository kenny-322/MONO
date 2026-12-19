package io.github.kenny322.mono

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Build
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private var installed by mutableStateOf<List<Int>>(emptyList())
    private var revision by mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(SettingsStore(newBase).language().applyTo(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = StyleStore(this)
        val settingsStore = SettingsStore(this)
        val recordStore = RecordStore(this)
        val externalId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val shortcut = WidgetShortcut.entries.find { it.name == intent.getStringExtra(EXTRA_WIDGET_SHORTCUT) }
        val recordKind = when (shortcut) {
            WidgetShortcut.NOTE -> WidgetKind.NOTE
            WidgetShortcut.PLAN -> WidgetKind.PLAN
            WidgetShortcut.SCHEDULE -> WidgetKind.SCHEDULE
            else -> null
        }
        val configuring = intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, externalId)
        if (configuring) setResult(RESULT_CANCELED, result)
        val notificationRecord = intent.getStringExtra(EXTRA_PLAN_RECORD)?.let(recordStore::get)
            ?.takeIf { it.kind == WidgetKind.PLAN }
        val format = providerFormat(this, externalId)
        if ((configuring || externalId != AppWidgetManager.INVALID_APPWIDGET_ID) && format == null) {
            finish()
            return
        }
        if (shortcut?.openSystemApp(this) == true) {
            finish()
            return
        }
        val linkedRecord = recordKind?.takeIf { it != WidgetKind.SCHEDULE }
            ?.let { store.widget(externalId).recordId }?.let(recordStore::get)
        val initialRecord = notificationRecord ?: linkedRecord
        setContent {
            val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                revision++
                reconcilePlanReminders(applicationContext)
            }
            val scope = rememberCoroutineScope()
            var settings by remember { mutableStateOf(settingsStore.read()) }
            var section by rememberSaveable { mutableStateOf(if (initialRecord != null || recordKind != null) StudioSection.RECORDS else StudioSection.CATALOG) }
            var showSettings by rememberSaveable { mutableStateOf(false) }
            var showSchedule by rememberSaveable { mutableStateOf(false) }
            var showCities by rememberSaveable { mutableStateOf(false) }
            var editingId by rememberSaveable { mutableIntStateOf(if (recordKind == null) externalId else AppWidgetManager.INVALID_APPWIDGET_ID) }
            var editorState by rememberSaveable {
                mutableStateOf(format?.takeIf { recordKind == null }?.let { store.widget(externalId, store.draft(it)).serialize() })
            }
            var recordId by rememberSaveable { mutableStateOf(initialRecord?.id) }
            var recordState by rememberSaveable { mutableStateOf(initialRecord?.source?.serialize()) }
            var weatherRequest by remember { mutableIntStateOf(0) }
            var previewRevision by remember { mutableIntStateOf(0) }
            val presets = remember(revision) { store.presets() }
            val records = remember(revision) { recordStore.list() }
            val currentEditor = editorState?.let { serialized -> remember(serialized) { WidgetStyle.read(serialized) } }

            fun changeSettings(value: StudioSettings) {
                val previous = settings
                settingsStore.save(value)
                settings = value
                if (previous.copy(light = value.light) != value) {
                    refreshStudioWidgets(applicationContext)
                    if (value.background && (value.city != previous.city || !previous.background)) {
                        requestWeatherRefresh(applicationContext)
                    }
                }
                if (previous.language != value.language) recreate()
            }

            fun addWidget(style: WidgetStyle): Boolean {
                store.saveDraft(style)
                val requested = requestWidgetPin(this@MainActivity, style)
                if (!requested) {
                    Toast.makeText(this@MainActivity,
                        getString(R.string.pin_widget_help),
                        Toast.LENGTH_LONG).show()
                }
                return requested
            }

            val closeEditor = {
                if (externalId != AppWidgetManager.INVALID_APPWIDGET_ID) finish()
                else {
                    editorState = null
                    editingId = AppWidgetManager.INVALID_APPWIDGET_ID
                    refreshWidgets()
                }
            }
            val closeRecord = { recordId = null; recordState = null }
            val openRecord: (StudioRecord) -> Unit = {
                recordId = it.id
                recordState = it.source.serialize()
            }
            fun saveRecord(record: StudioRecord) {
                val previous = recordStore.get(record.id)?.source?.tasks.orEmpty().associateBy(PlanItem::id)
                val hasNewReminder = record.kind == WidgetKind.PLAN && record.source.tasks.any {
                    it.pendingReminder != null && it.pendingReminder != previous[it.id]?.pendingReminder
                }
                recordStore.save(record)
                revision++
                refreshStudioWidgets(applicationContext)
                if (hasNewReminder && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    val permissionState = getSharedPreferences("plan_reminder_access", MODE_PRIVATE)
                    if (!permissionState.getBoolean("asked", false)) {
                        permissionState.edit().putBoolean("asked", true).apply()
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            SideEffect {
                val bars = if (settings.light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    else SystemBarStyle.dark(Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            LaunchedEffect(currentEditor?.hasWeather, settings.city, weatherRequest) {
                if (currentEditor?.hasWeather == true) {
                    withContext(Dispatchers.IO) { WeatherStore(applicationContext).refresh(settings.city, force = weatherRequest > 0) }
                    previewRevision++
                    refreshStudioWidgets(applicationContext)
                }
            }
            BackHandler(editorState != null || recordId != null || showSettings || showSchedule) {
                when {
                    editorState != null -> closeEditor()
                    recordId != null -> closeRecord()
                    showSettings -> showSettings = false
                    else -> showSchedule = false
                }
            }
            val toggleTheme = { changeSettings(settings.copy(light = !settings.light)) }
            MaterialTheme(colorScheme = if (settings.light) studioLightColors else studioColors) {
                when {
                    showSettings -> SettingsPage(settings, ::changeSettings) { showSettings = false }
                    currentEditor != null -> {
                        val style = currentEditor
                        val editing = editingId != AppWidgetManager.INVALID_APPWIDGET_ID
                        StudioEditor(
                            style = style, editing = editing, settings = settings, toggleTheme = toggleTheme,
                            previewRevision = previewRevision, records = records,
                            initialScheduleDate = if (editing && style.kind == WidgetKind.SCHEDULE) {
                                ScheduleStore(applicationContext).selection(editingId).date
                            } else LocalDate.now(),
                            scheduleWidgetId = editingId.takeIf { editing },
                            startInScheduleDayPicker = externalId == editingId &&
                                intent.getBooleanExtra(EXTRA_SCHEDULE_DAY_PICKER, false),
                            chooseCity = { showCities = true }, refreshWeather = { weatherRequest++ },
                            change = { editorState = it.serialize() }, close = closeEditor,
                            savePreset = {
                                store.addPreset(style.copy(recordId = null))
                                revision++
                                Toast.makeText(this, getString(R.string.template_saved), Toast.LENGTH_SHORT).show()
                            },
                            apply = {
                                val ready = if (style.photos.size > 1 && style.slideshowSince == 0L) {
                                    style.copy(slideshowSince = System.currentTimeMillis())
                                } else style
                                ready.recordId?.let { saveRecord(StudioRecord(it, ready.copy(recordId = null))) }
                                if (editing) {
                                    applyWidgetStyle(applicationContext, editingId, ready)
                                    if (configuring) setResult(RESULT_OK, result)
                                    closeEditor()
                                } else if (addWidget(ready)) {
                                    closeEditor()
                                }
                            }
                        )
                        if (showCities) CityDialog(settings.city, { showCities = false }) {
                            changeSettings(settings.copy(city = it))
                            showCities = false
                        }
                    }
                    recordId != null -> {
                        val record = StudioRecord(requireNotNull(recordId), WidgetStyle.read(recordState))
                        RecordPage(record, settings.light, toggleTheme, records.any { it.id == record.id },
                            closeRecord, openRecord, reminderAccessRevision = revision,
                            save = { saveRecord(record); closeRecord() },
                            use = {
                                saveRecord(record)
                                editorState = record.merge(WidgetStyle.fresh(record.kind)).serialize()
                                closeRecord()
                            },
                            delete = {
                                recordStore.detachAndDelete(record.id)
                                revision++
                                refreshStudioWidgets(applicationContext)
                                closeRecord()
                            }
                        )
                    }
                    showSchedule -> SchedulePage(
                        settings.light, toggleTheme, close = { showSchedule = false },
                        addWidget = { addWidget(WidgetStyle.fresh(WidgetKind.SCHEDULE)) },
                        configure = { editorState = WidgetStyle.fresh(WidgetKind.SCHEDULE).serialize() }
                    )
                    else -> StudioHome(
                        section, { section = it }, settings.light, toggleTheme, { showSettings = true },
                        remember(installed, revision) { installed.map { it to store.widget(it) } }, presets,
                        records, openRecord, createNote = { openRecord(recordStore.add(WidgetKind.NOTE)) },
                        addPlan = { plan, reminder ->
                            val record = recordStore.add(WidgetKind.PLAN)
                            saveRecord(record.copy(source = record.source.copy(tasks = listOf(PlanItem.create(plan, reminder)))))
                        },
                        reminderAccessRevision = revision,
                        initialRecordsKind = recordKind ?: notificationRecord?.kind ?: WidgetKind.NOTE,
                        initialScheduleWidget = externalId.takeIf { recordKind == WidgetKind.SCHEDULE },
                        onNew = { editorState = store.resolve(it).serialize() },
                        onOpenSchedule = { showSchedule = true },
                        onOpen = { id -> editingId = id; editorState = store.widget(id).serialize() },
                        onRemoveWidget = { id ->
                            scope.launch {
                                val removed = withContext(Dispatchers.IO) { removeInstalledWidget(applicationContext, id) }
                                refreshWidgets()
                                val message = if (removed) getString(R.string.widget_removed)
                                    else getString(R.string.remove_widget_help)
                                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                            }
                        },
                        onRemovePreset = { key -> store.removePreset(key); revision++ }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshWidgets()
        reconcilePlanReminders(applicationContext)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshWidgets()
    }

    private fun refreshWidgets() {
        installed = allWidgetIds(this)
        revision++
    }
}
