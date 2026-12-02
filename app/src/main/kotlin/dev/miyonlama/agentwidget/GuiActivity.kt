package dev.miyonlama.agentwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GuiActivity : ComponentActivity() {

    private var registered = false
    private var configuringId: Int? = null
    private var stagingRoot: java.io.File? = null
    private var requestedSetupId: Int? = null
    private var agentPinRequest: String? = null
    private val editorActive = mutableStateOf(false)
    private var resumeRoot: java.io.File? = null
    private var pausedFiles: Map<String, Pair<Long, Long>>? = null
    private val agentVersion = mutableIntStateOf(0)
    private val agentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            agentVersion.intValue++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == AgentPins.LAUNCH_ACTION) {
            agentPinRequest = intent.getStringExtra(AgentPins.EXTRA_REQUEST)
            if (agentPinRequest == null) finish()
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (intent.action == WidgetActionViews.SETUP_ACTION) {
            val installed = AppWidgetManager.getInstance(this)
                .getAppWidgetIds(ComponentName(this, AgentWidgetProvider::class.java))
            requestedSetupId = mediaSetupId(intent.getIntExtra(WidgetActionViews.SETUP_WIDGET_ID, -1), installed)
        } else if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            configuringId = id
            stagingRoot = java.io.File(cacheDir, "widget-config/$id").apply {
                deleteRecursively()
                mkdirs()
            }
            WidgetInstances.seed(WidgetConfig.filesDir(this), id, stagingRoot!!)
            setResult(RESULT_CANCELED)
        }
        setContent { MaterialTheme { EditorScreen() } }
    }

    override fun onResume() {
        super.onResume()
        agentPinRequest?.let { requestId ->
            agentPinRequest = null
            window.decorView.post {
                runCatching { AgentPins.request(this, requestId) }
                finish()
            }
            return
        }
        editorActive.value = true
        MediaRuntime.resync(this)
        if (registered) return
        val filter = IntentFilter(AgentSync.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(agentReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(agentReceiver, filter)
        }
        registered = true
        val currentFiles = resumeRoot?.let(::fileRevision)
        if (pausedFiles != null && pausedFiles != currentFiles) agentVersion.intValue++
        pausedFiles = null
    }

    override fun onPause() {
        editorActive.value = false
        pausedFiles = resumeRoot?.let(::fileRevision)
        if (registered) {
            unregisterReceiver(agentReceiver)
            registered = false
        }
        super.onPause()
    }

    override fun onDestroy() {
        stagingRoot?.deleteRecursively()
        super.onDestroy()
    }

    private fun fileRevision(root: java.io.File): Map<String, Pair<Long, Long>> =
        WidgetConfig.layoutDir(root).walkTopDown().filter { it.isFile }.associate {
            it.relativeTo(root).path to (it.lastModified() to it.length())
        }

    @Composable
    private fun EditorScreen() {
        val base = remember { WidgetConfig.filesDir(this@GuiActivity) }
        val assets = remember { AndroidTemplateAssets(this@GuiActivity) }
        val manager = remember { AppWidgetManager.getInstance(this@GuiActivity) }
        val installedIds = remember(agentVersion.intValue) {
            manager.getAppWidgetIds(ComponentName(this@GuiActivity, AgentWidgetProvider::class.java))
        }
        val initialId = remember {
            configuringId ?: requestedSetupId ?: getPreferences(MODE_PRIVATE).getInt("selectedWidgetId", -1)
                .takeIf { it in installedIds } ?: installedIds.firstOrNull()
        }
        var selectedId by rememberSaveable { mutableStateOf(initialId) }
        val editorRoot = remember(selectedId, configuringId) {
            stagingRoot ?: selectedId?.let { WidgetInstances.ensure(base, it) } ?: base
        }
        val store = remember(editorRoot.path) { EditorStore(editorRoot, assets) }
        DisposableEffect(editorRoot.path) {
            resumeRoot = editorRoot
            onDispose { if (resumeRoot == editorRoot) resumeRoot = null }
        }
        var html by remember { mutableStateOf("") }
        var dataJson by remember { mutableStateOf("{}") }
        var isDefault by remember { mutableStateOf(false) }
        var preview by remember { mutableStateOf<ImageBitmap?>(null) }
        var previewError by remember { mutableStateOf<String?>(null) }
        var editorError by remember { mutableStateOf<String?>(null) }
        var tab by remember { mutableIntStateOf(0) }
        var confirmTemplate by remember { mutableStateOf<String?>(null) }
        var selectedTemplate by remember { mutableStateOf<String?>(null) }
        var newKey by remember { mutableStateOf("") }
        var newValue by remember { mutableStateOf("") }
        var editorToken by remember { mutableIntStateOf(0) }
        var previewJob by remember { mutableStateOf<Job?>(null) }
        var previewLayout by remember { mutableStateOf<ActionLayout?>(null) }
        var mediaFrame by remember { mutableStateOf<MediaFrame?>(null) }
        var showRegions by rememberSaveable { mutableStateOf(false) }
        var confirmMediaAccess by remember { mutableStateOf(false) }
        val guards = remember { EditorGuards() }
        val scope = androidx.compose.runtime.rememberCoroutineScope()

        fun reload() {
            val state = store.load()
            html = state.html
            dataJson = state.dataJson
            isDefault = state.isDefault
        }

        fun previewSize(): Pair<Int, Int> {
            val id = configuringId ?: selectedId
            if (id != null && MediaFields.enabled(dataJson)) return WidgetPublisher.frame(this@GuiActivity, id, true)
            val options = id?.let { manager.getAppWidgetOptions(it) }
            return WidgetSizing.currentFrame(
                options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
                options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
                options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0),
                options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0),
                resources.displayMetrics.density,
                resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            )
        }

        fun renderPreview(): Job {
            val token = guards.newPreview()
            previewJob?.cancel()
            val sourceHtml = html
            val sourceData = dataJson
            val sourceFrame = mediaFrame
            val sourceRoot = selectedTemplate?.let { assets.previewAssets(it).parentFile!!.parentFile!! } ?: editorRoot
            val (width, height) = previewSize()
            previewJob = scope.launch {
                val outcome = withContext(Dispatchers.Default) {
                    WidgetRenderer(this@GuiActivity, sourceRoot).render(width, height, sourceHtml, sourceData, sourceFrame)
                }
                try {
                    if (!guards.previewValid(token)) return@launch
                    when (outcome) {
                    is RenderOutcome.Success -> {
                        preview = outcome.bitmap.asImageBitmap()
                        previewLayout = outcome.interaction?.layout
                        previewError = null
                    }
                    is RenderOutcome.Failure -> {
                        preview = null
                        previewLayout = null
                        previewError = outcome.message
                    }
                    }
                } finally { (outcome as? RenderOutcome.Success)?.artworkLease?.close() }
            }
            return previewJob!!
        }

        fun refreshWidget() {
            if (configuringId != null) return
            val refresh = Intent(AgentActions.ACTION_REFRESH).setPackage(packageName)
            selectedId?.let { refresh.putExtra(AgentActions.EXTRA_WIDGET_ID, it) }
            sendBroadcast(refresh)
        }

        fun saveEditor() {
            if (!guards.editorValid(editorToken)) throw IllegalStateException("Selection changed; reload first")
            selectedTemplate?.let { store.saveTemplate(it, html) }
            store.saveData(dataJson)
            if (selectedTemplate == null) store.saveHtml(html)
            isDefault = false
        }

        fun confirmConfiguration() {
            val id = configuringId ?: return
            try {
                saveEditor()
                WidgetInstances.commit(base, id, editorRoot)
                sendBroadcast(
                    Intent(AgentActions.ACTION_REFRESH).setPackage(packageName)
                        .putExtra(AgentActions.EXTRA_WIDGET_ID, id)
                )
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            } catch (e: Exception) {
                editorError = e.message ?: "Could not save widget"
            }
        }

        fun stageTemplate(name: String) {
            val templateHtml = store.templateHtml(name)
            if (configuringId != null) store.saveTemplate(name, templateHtml)
            selectedTemplate = name
            html = templateHtml
            dataJson = store.templateData(name)
            isDefault = false
            confirmTemplate = null
            renderPreview()
        }

        LaunchedEffect(agentVersion.intValue, editorRoot.path) {
            previewJob?.cancel()
            editorToken = guards.newEditor()
            selectedTemplate = null
            editorError = null
            preview = null
            previewError = null
            html = ""
            dataJson = "{}"
            reload()
            renderPreview()
        }

        val liveDraft = MediaFields.enabled(dataJson)
        val currentRender by rememberUpdatedState { renderPreview() }
        LaunchedEffect(liveDraft, editorActive.value, editorRoot.path) {
            if (liveDraft && editorActive.value) {
                var collectedPreview: Job? = null
                try {
                    MediaRuntime.frames(this@GuiActivity).collect { frame ->
                        mediaFrame = frame
                        collectedPreview = currentRender()
                    }
                } finally { collectedPreview?.cancel() }
            }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Agent Widget", style = MaterialTheme.typography.titleLarge)
                if (configuringId != null) Button(onClick = { confirmConfiguration() }) { Text("Add widget") }
                else Button(onClick = { reload(); renderPreview() }) { Text("Refresh") }
            }
            configuringId?.let { Text("Configure widget $it", style = MaterialTheme.typography.labelMedium) }
            if (configuringId == null && installedIds.isNotEmpty()) {
                Text("Instances", style = MaterialTheme.typography.titleMedium)
                installedIds.forEach { id ->
                    OutlinedButton(
                        onClick = {
                            guards.invalidateEditor()
                            previewJob?.cancel()
                            preview = null
                            previewError = null
                            selectedId = id
                            getPreferences(MODE_PRIVATE).edit().putInt("selectedWidgetId", id).apply()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Widget $id — ${WidgetInstances.label(base, id)}") }
                }
            }
            Spacer(Modifier.height(8.dp))
            preview?.let {
                Box(Modifier.fillMaxWidth().height(180.dp)) {
                    Image(it, contentDescription = "Widget preview", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    if (showRegions) previewLayout?.let { layout -> ActionOverlay(layout, Modifier.matchParentSize()) }
                }
            } ?: Text(previewError?.let { "Preview error: $it" } ?: "Rendering preview...")
            if (liveDraft) {
                mediaFrame?.let { MediaSourcePanel(it, onSetup = { confirmMediaAccess = true }) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = showRegions, onCheckedChange = { showRegions = it })
                    Text("Show tap regions")
                }
            }
            editorError?.let { Text("Save error: $it", color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(8.dp))
            Text(if (isDefault) "Default template" else "Custom layout", style = MaterialTheme.typography.labelMedium)
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Templates") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Edit") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Fields") })
            }
            Spacer(Modifier.height(8.dp))
            when (tab) {
                0 -> {
                    Text("Tap a template to load it. Changes stay staged until Save or Add widget.")
                    store.templateNames().forEach { name ->
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = { confirmTemplate = name }, modifier = Modifier.fillMaxWidth()) { Text(name) }
                    }
                }
                1 -> {
                    OutlinedTextField(
                        value = html,
                        onValueChange = { html = it },
                        modifier = Modifier.fillMaxWidth().height(320.dp),
                        label = { Text("widget.html") }
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        try {
                            saveEditor()
                            refreshWidget()
                            renderPreview()
                        } catch (e: Exception) {
                            editorError = e.message ?: "Could not save widget"
                        }
                    }) { Text("Save") }
                }
                2 -> {
                    val saved = remember(dataJson) {
                        val obj = try { org.json.JSONObject(dataJson) } catch (_: Exception) { org.json.JSONObject() }
                        val names = obj.names()
                        val keys = if (names == null) emptyList() else (0 until names.length()).map { names.getString(it) }.sorted()
                        keys.associateWith { obj.optString(it) }
                    }
                    saved.filterKeys { !liveDraft || !it.startsWith("media.") }.forEach { (key, value) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(key, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = value, onValueChange = { dataJson = FieldOps.set(dataJson, key, it) }, modifier = Modifier.weight(1.6f), singleLine = true)
                            TextButton(onClick = { dataJson = FieldOps.remove(dataJson, key) }) { Text("Remove") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = newKey, onValueChange = { newKey = it }, label = { Text("Key") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = newValue, onValueChange = { newValue = it }, label = { Text("Value") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = {
                        if (newKey.isNotBlank()) {
                            dataJson = FieldOps.set(dataJson, newKey.trim(), newValue)
                            newKey = ""
                            newValue = ""
                        }
                    }) { Text("Add key") }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        try {
                            saveEditor()
                            refreshWidget()
                            renderPreview()
                        } catch (e: Exception) {
                            editorError = e.message ?: "Could not save fields"
                        }
                    }) { Text("Apply") }
                }
            }
        }
        confirmTemplate?.let { name ->
            AlertDialog(
                onDismissRequest = { confirmTemplate = null },
                title = { Text("Load $name?") },
                text = { Text("Replaces staged editor content. Live files change only on Save or Add widget.") },
                confirmButton = { TextButton(onClick = { stageTemplate(name) }) { Text("Load") } },
                dismissButton = { TextButton(onClick = { confirmTemplate = null }) { Text("Cancel") } }
            )
        }
        if (confirmMediaAccess) {
            AlertDialog(onDismissRequest = { confirmMediaAccess = false },
                title = { Text("Media access") },
                text = { Text("Android grants broad notification access. Agent Widget uses it for current media sessions and does not collect other notification contents. You can decline and keep using static widgets.") },
                confirmButton = { TextButton(onClick = {
                    confirmMediaAccess = false
                    startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }) { Text("Android settings") } },
                dismissButton = { TextButton(onClick = { confirmMediaAccess = false }) { Text("Keep editing") } })
        }
    }
}
