package dev.miyonlama.agentwidget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import dev.miyonlama.agentwidget.ui.*
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GuiActivity : ComponentActivity() {
    private var registered = false
    private var configuringId: Int? = null
    private var requestedSetupId: Int? = null
    private var agentPinRequest: String? = null
    private val editorActive = mutableStateOf(false)
    private val agentVersion = mutableIntStateOf(0)
    private val agentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { agentVersion.intValue++ }
    }

    private fun installedIds(): IntArray = AppWidgetManager.getInstance(this)
        .getAppWidgetIds(ComponentName(this, AgentWidgetProvider::class.java))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent.action == AgentPins.LAUNCH_ACTION) {
            agentPinRequest = intent.getStringExtra(AgentPins.EXTRA_REQUEST)
            if (agentPinRequest == null) finish()
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (intent.action == WidgetActionViews.SETUP_ACTION) {
            requestedSetupId = EntryRouter.validSetupId(intent.getIntExtra(WidgetActionViews.SETUP_WIDGET_ID, -1), installedIds())
        } else if (intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE || id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_CANCELED)
            if (id <= 0 || id !in installedIds()) { finish(); return }
            configuringId = id
        }
        setContent { AppTheme { LibraryScreen() } }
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
        agentVersion.intValue++
        MediaRuntime.resync(this)
        if (!registered) {
            val filter = IntentFilter(AgentSync.ACTION_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(agentReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(agentReceiver, filter)
            registered = true
        }
    }

    override fun onPause() {
        editorActive.value = false
        if (registered) { unregisterReceiver(agentReceiver); registered = false }
        super.onPause()
    }

    @Composable
    private fun LibraryScreen() {
        val base = remember { WidgetConfig.filesDir(this) }
        val assets = remember { AndroidTemplateAssets(this) }
        val drafts = remember { UiDraftStore(File(filesDir, "ui-drafts")) }
        val preferences = remember { getPreferences(MODE_PRIVATE) }
        val initialIds = remember { installedIds() }
        val scope = rememberCoroutineScope()
        val guards = remember { EditorGuards() }
        var destination by rememberSaveable { mutableStateOf(EntryRouter.destination(EntryMode.Normal, initialIds, null)) }
        var filter by rememberSaveable { mutableStateOf(CatalogFilter.All) }
        var page by rememberSaveable { mutableStateOf("main") }
        var sessionId by rememberSaveable { mutableStateOf<String?>(null) }
        var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
        var pendingPin by rememberSaveable { mutableStateOf(preferences.getString("pendingPinRequestId", null)) }
        var submittedPinSession by rememberSaveable { mutableStateOf(preferences.getString("pendingPinSession", null)) }
        var submittedPinRevision by rememberSaveable { mutableStateOf(preferences.getString("pendingPinRevision", null)) }
        var pendingStatus by remember { mutableStateOf("Waiting for launcher confirmation. This addition is not yet confirmed.") }
        var overlay by rememberSaveable { mutableStateOf(FlowOverlay.None) }
        var nextDestination by rememberSaveable { mutableStateOf<AppDestination?>(null) }
        var info by rememberSaveable { mutableStateOf("Help") }
        var showRegions by rememberSaveable { mutableStateOf(false) }
        // Draft state for editor
        var session by remember { mutableStateOf<UiDraftState?>(null) }
        var items by remember { mutableStateOf(emptyList<WidgetItem>()) }
        var preview by remember { mutableStateOf<ImageBitmap?>(null) }
        var previewLayout by remember { mutableStateOf<ActionLayout?>(null) }
        var previewError by remember { mutableStateOf<String?>(null) }
        var previewRatio by remember { mutableFloatStateOf(2f) }
        var previewVersion by remember { mutableIntStateOf(0) }
        var retryVersion by remember { mutableIntStateOf(0) }
        var thumbnailsVersion by remember { mutableIntStateOf(0) }
        val thumbnails = remember { LruCache<ImageBitmap>(10) }
        var failed by remember { mutableStateOf(emptySet<String>()) }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf<String?>(null) }
        var conflicted by remember { mutableStateOf(false) }
        var reviewSaved by remember { mutableStateOf(false) }
        var replacementTemplate by rememberSaveable { mutableStateOf<String?>(null) }
        var retryPin by remember { mutableStateOf(false) }
        var mediaAccess by remember { mutableStateOf(MediaRuntime.hasAccess(this)) }
        var mediaFrame by remember { mutableStateOf<MediaFrame?>(null) }
        val expanded = useRail(LocalConfiguration.current.screenWidthDp)

        fun clearPendingPin() {
            preferences.edit().remove("pendingPinRequestId").remove("pendingPinSession").remove("pendingPinRevision").apply()
            pendingPin = null
            submittedPinSession = null
            submittedPinRevision = null
        }

        fun report(error: Exception) {
            if (error is CancellationException) throw error
            message = error.message ?: "Could not complete this action. Your widget files were not replaced."
        }
        fun installSession(id: String) {
            guards.invalidateEditor()
            guards.newPreview()
            sessionId = id
            session = drafts.load(id)
            selectedId = session?.widgetId
            selectedId?.let { preferences.edit().putInt("selectedWidgetId", it).apply() }
            conflicted = false
            preview = null
            previewError = null
            previewLayout = null
            page = "detail"
            message = null
        }
        fun identify(html: String): String? = Catalog.identify(html) { directory -> assets.read(TemplateNames.label(directory)) }
        fun openInstalled(id: Int) {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    check(configuringId == null || configuringId == id) { "Configuration is scoped to widget $configuringId." }
                    check(id in installedIds()) { "This widget is no longer installed." }
                    val draftId = withContext(Dispatchers.Default) {
                        val bundle = AgentBundle.read(WidgetInstances.readRoot(base, id))
                        drafts.create(bundle, id, bundle.revision(), identify(bundle.html))
                    }
                    installSession(draftId)
                } catch (error: Exception) { report(error) }
                finally { busy = false }
            }
        }
        fun templateBundle(entry: CatalogEntry): Pair<File, AgentBundle> {
            val root = assets.previewAssets(entry.label).parentFile!!.parentFile!!
            val store = EditorStore(root, assets)
            store.saveTemplate(entry.label, assets.read(entry.label))
            return root to AgentBundle.read(root)
        }
        fun openTemplate(entry: CatalogEntry) {
            if (busy) return
            val replacing = sessionId.takeIf { page == "layouts" }
            busy = true
            scope.launch {
                try {
                    val draftId = withContext(Dispatchers.Default) {
                        val bundle = templateBundle(entry).second
                        if (replacing != null) drafts.replace(replacing, bundle, entry.directory)
                        else {
                            val id = configuringId
                            val revision = id?.let { AgentBundle.read(WidgetInstances.readRoot(base, it)).revision() }
                            drafts.create(bundle, id, revision, entry.directory)
                        }
                    }
                    installSession(draftId)
                } catch (error: Exception) { report(error) }
                finally { busy = false }
            }
        }
        fun editDraft(html: String? = null, data: String? = null, name: String? = null, rename: Boolean = false) {
            if (busy) return
            val id = sessionId ?: return
            try {
                drafts.edit(id, html, data, name, rename)
                session = drafts.load(id)
            } catch (error: Exception) { report(error) }
        }
        fun leaveEditor(target: AppDestination = destination) {
            if (busy) return
            if (session?.dirty == true) { nextDestination = target; overlay = FlowOverlay.Discard }
            else { page = "main"; destination = target; sessionId = null; session = null }
        }
        fun saveDraft() {
            val current = session ?: return
            val draftId = sessionId ?: return
            val id = current.widgetId ?: return
            check(configuringId == null || configuringId == id) { "Configuration target changed." }
            if (busy) return
            if (conflicted) { overlay = FlowOverlay.Conflict; return }
            busy = true
            val token = guards.newEditor()
            scope.launch {
                try {
                    val receipt = withContext(Dispatchers.Default) {
                        AgentApi(applicationContext).apply(id, requireNotNull(current.expectedRevision), current.bundle)
                    }
                    if (!guards.editorValid(token)) return@launch
                    drafts.markSaved(draftId, receipt.getString("revision"))
                    session = drafts.load(draftId)
                    agentVersion.intValue++
                    message = "Saved to widget $id."
                    if (configuringId != null) {
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                        finish()
                    }
                } catch (error: Exception) {
                    if (error is AgentFailure && error.code == "conflict") {
                        val savedRevision = withContext(Dispatchers.Default) {
                            runCatching { AgentBundle.read(WidgetInstances.readRoot(base, id)).revision() }.getOrNull()
                        }
                        if (FlowDecisions.saveConflictRequiresReload(requireNotNull(current.expectedRevision), savedRevision)) {
                            conflicted = true
                            overlay = FlowOverlay.Conflict
                            report(error)
                        } else message = "The widget size or media changed while saving. Your edits are kept. Try Save changes again."
                    } else report(error)
                } finally { busy = false }
            }
        }
        fun stagePin() {
            val current = session ?: return
            if (configuringId != null) { saveDraft(); return }
            if (pendingPin != null) { page = "pending"; return }
            if (busy) return
            busy = true
            overlay = FlowOverlay.None
            scope.launch {
                try {
                    val receipt = withContext(Dispatchers.Default) { AgentPins.stage(applicationContext, current.bundle) }
                    val id = receipt.getString("requestId")
                    submittedPinSession = sessionId
                    submittedPinRevision = current.bundle.revision()
                    preferences.edit().putString("pendingPinRequestId", id)
                        .putString("pendingPinSession", submittedPinSession)
                        .putString("pendingPinRevision", submittedPinRevision).apply()
                    pendingPin = id
                    pendingStatus = "Waiting for launcher confirmation. This addition is not yet confirmed."
                    page = "pending"
                    AgentPins.request(this@GuiActivity, id)
                } catch (error: Exception) {
                    report(error)
                    if (error is AgentFailure && error.code == "unsupported") {
                        message = "Your launcher does not support pin requests. Long-press the home screen, choose Widgets, then AgentScreen Widget."
                    }
                } finally { busy = false }
            }
        }
        fun startAdd() {
            if (pendingPin != null) { page = "pending"; return }
            overlay = if (session?.bundle?.dataJson?.let(MediaFields::enabled) == true && !mediaAccess)
                FlowOverlay.MediaLauncher else FlowOverlay.Launcher
        }

        LaunchedEffect(Unit) {
            try {
                if (sessionId != null) session = drafts.load(sessionId!!)
                else if (configuringId != null) openInstalled(configuringId!!)
                else if (intent.action == WidgetActionViews.SETUP_ACTION) {
                    requestedSetupId?.let(::openInstalled)
                    overlay = FlowOverlay.MediaAccess
                } else if (pendingPin != null) page = "pending"
            } catch (error: Exception) { report(error); page = "main"; sessionId = null }
        }
        LaunchedEffect(agentVersion.intValue) {
            mediaAccess = MediaRuntime.hasAccess(this@GuiActivity)
            items = withContext(Dispatchers.Default) { WidgetList.items(installedIds(), base) }
            items.forEach { thumbnails.remove("widget:${it.id}") }
            thumbnailsVersion++
            retryVersion++
            val current = session
            if (current?.widgetId != null && !busy) {
                try {
                    check(current.widgetId in installedIds()) { "This widget is no longer installed. Your draft is still available." }
                    val saved = withContext(Dispatchers.Default) { AgentBundle.read(WidgetInstances.readRoot(base, current.widgetId)) }
                    if (saved.revision() != current.expectedRevision) {
                        if (current.dirty) { conflicted = true; overlay = FlowOverlay.Conflict }
                        else openInstalled(current.widgetId)
                    }
                } catch (error: Exception) { conflicted = true; report(error) }
            }
        }
        LaunchedEffect(page, destination, agentVersion.intValue, retryVersion) {
            if (page != "main" && page != "layouts") return@LaunchedEffect
            val sources = when {
                page == "layouts" || destination == AppDestination.Browse -> Catalog.entries().map { it.directory to it }
                destination == AppDestination.MyWidgets -> items.map { "widget:${it.id}" to it }
                else -> emptyList()
            }
            for ((key, source) in sources) {
                if (thumbnails.get(key) != null) continue
                try {
                    val (root, bundle) = withContext(Dispatchers.Default) {
                        when (source) {
                            is CatalogEntry -> templateBundle(source)
                            is WidgetItem -> WidgetInstances.readRoot(base, source.id).let { it to AgentBundle.read(it) }
                            else -> error("Unknown preview source")
                        }
                    }
                    val frame = if (source is CatalogEntry) MediaFrame(MediaSnapshot("gallery", null, MediaStatus.PERMISSION_REQUIRED))
                        else MediaRuntime.current(this@GuiActivity)
                    val outcome = withContext(Dispatchers.Default) {
                        WidgetRenderer(this@GuiActivity, root).render(720, 360, bundle.html, bundle.dataJson, frame)
                    }
                    try {
                        when (outcome) {
                            is RenderOutcome.Success -> {
                                thumbnails.put(key, outcome.bitmap.asImageBitmap())
                                thumbnailsVersion++
                                failed = failed - key
                            }
                            is RenderOutcome.Failure -> { failed = failed + key }
                        }
                    } finally { (outcome as? RenderOutcome.Success)?.artworkLease?.close() }
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    failed = failed + key
                }
            }
        }
        val liveDraft = session?.bundle?.dataJson?.let(MediaFields::enabled) == true
        LaunchedEffect(sessionId, liveDraft, editorActive.value) {
            if (liveDraft && editorActive.value) MediaRuntime.frames(this@GuiActivity).collect { mediaFrame = it }
            else mediaFrame = null
        }
        LaunchedEffect(sessionId, session?.bundle?.html, session?.bundle?.dataJson, mediaFrame, previewVersion) {
            val current = session ?: return@LaunchedEffect
            val token = guards.newPreview()
            previewError = null
            try {
                val frame = current.widgetId?.takeIf { it in installedIds() }?.let {
                    WidgetPublisher.frame(this@GuiActivity, it, liveDraft)
                } ?: (720 to 360)
                previewRatio = frame.first.toFloat() / frame.second.coerceAtLeast(1)
                val outcome = withContext(Dispatchers.Default) {
                    WidgetRenderer(this@GuiActivity, current.root).render(frame.first, frame.second,
                        current.bundle.html, current.bundle.dataJson, mediaFrame)
                }
                try {
                    if (guards.previewValid(token)) when (outcome) {
                        is RenderOutcome.Success -> {
                            preview = outcome.bitmap.asImageBitmap(); previewLayout = outcome.interaction?.layout
                        }
                        is RenderOutcome.Failure -> { preview = null; previewLayout = null; previewError = outcome.message }
                    }
                } finally { (outcome as? RenderOutcome.Success)?.artworkLease?.close() }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                previewError = error.message ?: "Preview unavailable. Use Refresh preview in Advanced tools."
            }
        }
        LaunchedEffect(pendingPin, editorActive.value) {
            val requestId = pendingPin ?: return@LaunchedEffect
            while (editorActive.value && pendingPin == requestId) {
                try {
                    val status = withContext(Dispatchers.Default) { AgentPins.store(applicationContext).status(requestId) }
                    when (status.getString("status")) {
                        "installed" -> {
                            val id = status.getInt("widgetId")
                            if (id in installedIds()) {
                                val showResult = page == "pending" && !busy && FlowDecisions.mayFinishPin(
                                    configuringId, sessionId, session?.bundle?.revision(), submittedPinSession, submittedPinRevision)
                                clearPendingPin()
                                if (showResult) {
                                    selectedId = id
                                    preferences.edit().putInt("selectedWidgetId", id).apply()
                                    sessionId = null; session = null
                                    destination = AppDestination.MyWidgets; page = "main"
                                }
                                message = "Widget added (ID $id)."
                                agentVersion.intValue++
                            } else pendingStatus = "The launcher confirmed widget $id, but it is no longer installed."
                            break
                        }
                        "failed", "unsupported", "expired" -> {
                            pendingStatus = status.optJSONObject("error")?.optString("message") ?: "This request has expired. Return to the draft to try again."
                            clearPendingPin()
                            break
                        }
                    }
                } catch (error: Exception) { report(error); break }
                delay(1_000)
            }
        }
        BackHandler(enabled = FlowDecisions.interceptBack(page != "main", busy)) {
            if (busy) return@BackHandler
            when (page) {
                "advanced" -> page = "detail"
                "layouts" -> page = "detail"
                "help", "info" -> page = "main"
                "pending" -> page = if (session != null) "detail" else "main"
                else -> if (configuringId != null && session?.dirty != true) finish() else leaveEditor()
            }
        }

        AppShell(destination, if (page == "main") "AgentScreen" else when (page) {
            "advanced" -> "Advanced tools"
            "layouts" -> "Change layout"
            "help" -> "Help"
            "info" -> info
            "pending" -> "Add widget"
            else -> session?.bundle?.name ?: "Widget details"
        }, expanded, onDestination = { target ->
            if (page == "detail" || page == "advanced" || page == "layouts") leaveEditor(target)
            else { destination = target; page = "main" }
        }) {
            Column(Modifier.fillMaxSize()) {
                message?.let { text ->
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(text, modifier = Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { message = null }) { Text("Dismiss") }
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    when (page) {
                        "detail" -> session?.let { current ->
                            WidgetDetailScreen(current.draft(), preview, previewError,
                                onEdit = { key, value -> editDraft(data = FriendlyFields.apply(current.bundle.dataJson, mapOf(key to value))) },
                                onName = { editDraft(name = it, rename = true) }, onAdd = ::startAdd, onSave = ::saveDraft,
                                onAdvanced = { page = "advanced" }, onBack = { leaveEditor() },
                                onChangeLayout = { page = "layouts" }, busy = busy,
                                previewRatio = previewRatio, mediaFrame = mediaFrame, onMediaSetup = { overlay = FlowOverlay.MediaAccess })
                        } ?: CircularProgressIndicator(Modifier.padding(24.dp))
                        "advanced" -> session?.let { current ->
                            AdvancedScreen(current.bundle.html, current.bundle.dataJson, showRegions, mediaFrame,
                                onHtml = { editDraft(html = it) }, onData = { editDraft(data = it) },
                                onToggleRegions = { showRegions = it }, onRefresh = { previewVersion++ },
                                onBack = { page = "detail" }, regions = previewLayout, onMediaSetup = { overlay = FlowOverlay.MediaAccess })
                        }
                        "layouts" -> Column(Modifier.fillMaxSize()) {
                            TextButton(onClick = { page = "detail" }, enabled = !busy) { Text("Back to current layout") }
                            Box(Modifier.weight(1f)) {
                                CatalogScreen(Catalog.filter(Catalog.entries(), filter), filter,
                                    onFilter = { filter = it }, onOpen = { replacementTemplate = it.directory },
                                    thumbnail = { thumbnailsVersion; thumbnails.get(it) }, failed = failed,
                                    onRetry = { thumbnails.remove(it); failed = failed - it; retryVersion++ }, expanded = expanded)
                            }
                        }
                        "help" -> HelpScreen(onBrowse = { destination = AppDestination.Browse; page = "main" }, onDismiss = { page = "main" })
                        "info" -> Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            TextButton(onClick = { page = "main" }) { Text("Back") }
                            Text(info, style = MaterialTheme.typography.headlineSmall)
                            Text(if (info == "Agent setup")
                                "Use an authorized ADB connection and the existing widgetctl.py CLI/MCP companion. Export a widget, edit its HTML, flat JSON fields and local assets, then apply with the exported revision. No account or network service is required."
                                else "AgentScreen Widget ${BuildConfig.VERSION_NAME}\nOpen-source under the MIT license. Bundled fonts and artwork retain their included licenses.")
                            Text("To remove a widget, long-press it on your home screen and use your launcher's Remove action.")
                        }
                        "pending" -> Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("Waiting for launcher", style = MaterialTheme.typography.headlineSmall)
                            Text(pendingStatus)
                            pendingPin?.let { Text("Request $it", style = MaterialTheme.typography.bodySmall) }
                            Button(onClick = { page = if (session != null) "detail" else "main" }) { Text("Back to draft") }
                            if (session != null) TextButton(onClick = { retryPin = true }) { Text("Start another attempt") }
                        }
                        else -> when (destination) {
                            AppDestination.Browse -> CatalogScreen(Catalog.filter(Catalog.entries(), filter), filter,
                                onFilter = { filter = it }, onOpen = {
                                    if (configuringId != null) replacementTemplate = it.directory else openTemplate(it)
                                },
                                thumbnail = { thumbnailsVersion; thumbnails.get(it) }, failed = failed,
                                onRetry = { thumbnails.remove(it); failed = failed - it; retryVersion++ }, expanded = expanded)
                            AppDestination.MyWidgets -> MyWidgetsScreen(items, onOpen = ::openInstalled,
                                onBrowse = { destination = AppDestination.Browse }, expanded = expanded,
                                thumbnail = { thumbnailsVersion; thumbnails.get("widget:$it") },
                                failed = items.filter { "widget:${it.id}" in failed }.map { it.id }.toSet())
                            AppDestination.Settings -> SettingsScreen(
                                onHelp = { page = "help" }, onMedia = { overlay = FlowOverlay.MediaAccess },
                                onAgent = { info = "Agent setup"; page = "info" }, onAbout = { info = "About"; page = "info" })
                        }
                    }
                }
            }
        }
        OverlayHost(overlay, mediaAccess,
            onAdd = { overlay = FlowOverlay.None; stagePin() },
            onCancel = { overlay = FlowOverlay.None },
            onOpenSettings = {
                overlay = FlowOverlay.MediaAccess
                runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }.onFailure { message = "Android notification settings are unavailable." }
            },
            onKeepEditing = { overlay = FlowOverlay.None },
            onReviewSaved = { overlay = FlowOverlay.None; reviewSaved = true },
            onDiscard = {
                overlay = FlowOverlay.None
                if (configuringId != null) finish()
                else { sessionId = null; session = null; destination = nextDestination ?: destination; page = "main" }
            }, onDismiss = { overlay = FlowOverlay.None })
        if (reviewSaved) AlertDialog(onDismissRequest = { reviewSaved = false },
            title = { Text("Saved version changed") },
            text = { Text("Your draft is kept separately. Reloading opens the current saved version and discards these unsaved edits. Keep editing to retain your draft.") },
            confirmButton = { TextButton(onClick = { reviewSaved = false; selectedId?.let(::openInstalled) }) { Text("Reload saved") } },
            dismissButton = { TextButton(onClick = { reviewSaved = false }) { Text("Keep editing") } })
        replacementTemplate?.let { directory ->
            AlertDialog(onDismissRequest = { replacementTemplate = null },
                title = { Text("Replace layout?") },
                text = { Text("Replace this draft's HTML, data and assets with ${TemplateNames.label(directory)}? Unsaved draft edits will be discarded. The installed widget changes only after Save changes.") },
                confirmButton = { TextButton(onClick = {
                    replacementTemplate = null
                    openTemplate(Catalog.entries().single { it.directory == directory })
                }) { Text("Replace layout") } },
                dismissButton = { TextButton(onClick = { replacementTemplate = null }) { Text("Keep current") } })
        }
        if (retryPin) AlertDialog(onDismissRequest = { retryPin = false },
            title = { Text("Start another attempt?") },
            text = { Text("The earlier request is unconfirmed and may still complete. Another attempt can create another independent widget.") },
            confirmButton = { TextButton(onClick = {
                retryPin = false; clearPendingPin()
                stagePin()
            }) { Text("Start another attempt") } },
            dismissButton = { TextButton(onClick = { retryPin = false }) { Text("Keep waiting") } })
    }
}
