package io.github.kenny322.mono

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var installed by mutableStateOf<List<Int>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = StyleStore(this)
        val externalId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val configuring = intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, externalId)
        if (configuring) setResult(RESULT_CANCELED, result)
        val format = providerFormat(this, externalId)
        if ((configuring || externalId != AppWidgetManager.INVALID_APPWIDGET_ID) && format == null) {
            finish()
            return
        }
        setContent {
            var editingId by rememberSaveable { mutableStateOf(externalId) }
            var editorState by rememberSaveable {
                mutableStateOf(format?.let { store.widget(externalId, store.draft(it)).serialize() })
            }
            var presets by remember { mutableStateOf(store.presets()) }
            var revision by remember { mutableStateOf(0) }
            val closeEditor = {
                if (externalId != AppWidgetManager.INVALID_APPWIDGET_ID) finish()
                else {
                    editorState = null
                    editingId = AppWidgetManager.INVALID_APPWIDGET_ID
                    refreshWidgets()
                }
            }
            BackHandler(editorState != null, closeEditor)
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF101113), surface = Color(0xFF1B1C20),
                surfaceVariant = Color(0xFF282A30), primary = Color(0xFFF0F1F4),
                onPrimary = Color(0xFF17181B), onSurface = Color(0xFFF1F1F4),
                onSurfaceVariant = Color(0xFFBBBCC5), outline = Color(0xFF64666F)
            )) {
                val serialized = editorState
                if (serialized == null) {
                    StudioHome(
                        installed = installed.map { it to store.widget(it) },
                        revision = revision,
                        presets = presets,
                        onNew = { editorState = it.serialize() },
                        onOpen = { id -> editingId = id; editorState = store.widget(id).serialize() },
                        onRemovePreset = { key -> store.removePreset(key); presets = store.presets() }
                    )
                } else {
                    val style = remember(serialized) { WidgetStyle.read(serialized) }
                    val editing = editingId != AppWidgetManager.INVALID_APPWIDGET_ID
                    StudioEditor(
                        style = style,
                        editing = editing,
                        change = { editorState = it.serialize() },
                        close = closeEditor,
                        savePreset = {
                            store.addPreset(style)
                            presets = store.presets()
                            Toast.makeText(this, "Шаблон сохранён", Toast.LENGTH_SHORT).show()
                        },
                        apply = {
                            if (editing) {
                                applyWidgetStyle(applicationContext, editingId, style)
                                if (configuring) setResult(RESULT_OK, result)
                                revision++
                                closeEditor()
                            } else {
                                store.saveDraft(style)
                                if (requestWidgetPin(this, style)) {
                                    closeEditor()
                                } else {
                                    Toast.makeText(
                                        this,
                                        "Удерживай рабочий стол, открой «Виджеты» и выбери MONO нужного размера.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshWidgets()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshWidgets()
    }

    private fun refreshWidgets() {
        installed = allWidgetIds(this)
    }
}

internal val studioBackground = Brush.verticalGradient(
    listOf(Color(0xFF24262C), Color(0xFF17181C), Color(0xFF101113))
)

@Composable
private fun StudioHome(
    installed: List<Pair<Int, WidgetStyle>>,
    revision: Int,
    presets: List<Pair<String, WidgetStyle>>,
    onNew: (WidgetStyle) -> Unit,
    onOpen: (Int) -> Unit,
    onRemovePreset: (String) -> Unit
) {
    var library by rememberSaveable { mutableStateOf(false) }
    var reveal by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { reveal = true }
    val entrance by animateFloatAsState(if (reveal) 1f else 0f, tween(240), label = "Появление студии")

    Scaffold(containerColor = Color.Transparent, modifier = Modifier.background(studioBackground)) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).graphicsLayer {
                alpha = entrance
                translationY = (1f - entrance) * 10.dp.toPx()
            }.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("MONO", fontSize = 34.sp, letterSpacing = 5.sp, fontWeight = FontWeight.SemiBold)
            Text("Студия виджетов", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!library, { library = false }, { Text("Каталог") })
                FilterChip(library, { library = true }, { Text("Мои виджеты") })
            }
            if (!library) {
                WidgetKind.entries.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { kind ->
                            GlassPanel(Modifier.weight(1f), onClick = { onNew(WidgetStyle.fresh(kind)) }) {
                                Text(kind.symbol, fontSize = 27.sp, color = Color(0xFFE0E2EA))
                                Text(kind.title, fontWeight = FontWeight.SemiBold)
                                Text(kind.description, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else {
                if (installed.isEmpty()) {
                    GlassPanel {
                        Text("На рабочем столе пока нет виджетов MONO.")
                        TextButton(onClick = { library = false }) { Text("Открыть каталог") }
                    }
                }
                androidx.compose.runtime.key(revision) {
                    installed.forEach { (id, style) ->
                        GlassPanel(onClick = { onOpen(id) }) {
                            Text(style.displayTitle, fontWeight = FontWeight.SemiBold)
                            Text("${style.kind.title} · ${style.backdrop.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (presets.isNotEmpty()) {
                Text("Мои шаблоны", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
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
        }
    }
}

@Composable
internal fun GlassPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val action = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Column(
        modifier.fillMaxWidth().clip(shape).background(
            Brush.linearGradient(listOf(Color(0x26FFFFFF), Color(0x0BFFFFFF)))
        ).then(action).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) { content() }
}
