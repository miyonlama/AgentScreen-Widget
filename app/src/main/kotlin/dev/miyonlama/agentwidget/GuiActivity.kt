package dev.miyonlama.agentwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.miyonlama.agentwidget.ui.AppDestination
import dev.miyonlama.agentwidget.ui.AppShell
import dev.miyonlama.agentwidget.ui.CatalogScreen
import dev.miyonlama.agentwidget.ui.MyWidgetsScreen
import dev.miyonlama.agentwidget.ui.SettingsScreen
import dev.miyonlama.agentwidget.ui.OverlayHost
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class GuiActivity : ComponentActivity() {

    private val base get() = WidgetConfig.filesDir(applicationContext)
    private val publisher = WidgetPublisher
    private val guards = EditorGuards()

    private var currentDestination by mutableStateOf(AppDestination.Browse)
    private var currentOverlay by mutableStateOf(FlowOverlay.None)
    private var catalogFilter by mutableStateOf(CatalogFilter.All)
    private var detailEntry by mutableStateOf<CatalogEntry?>(null)
    private var myWidgetsSelectedId by mutableStateOf<Int?>(null)
    private var showRegions by mutableStateOf(false)
    private var mediaAccess by mutableStateOf(false)

    // Draft state for editor
    private var draftHtml by mutableStateOf("")
    private var draftDataJson by mutableStateOf("{}")
    private var draftName by mutableStateOf("")

    private val notificationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            mediaAccess = MediaRuntime.hasAccess(applicationContext)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mediaAccess = MediaRuntime.hasAccess(applicationContext)

        val entryMode = parseEntryMode(intent)
        val installed = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, AgentWidgetProvider::class.java))
        val requestedId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) 
            ?: AppWidgetManager.INVALID_APPWIDGET_ID

        currentDestination = EntryRouter.destination(entryMode, installed, requestedId)
        currentOverlay = FlowDecisions.overlayFor(entryMode)

        if (entryMode == EntryMode.MediaSetup) {
            currentOverlay = FlowOverlay.MediaAccess
        }

        val setupId = EntryRouter.validSetupId(requestedId, installed)
        if (setupId != null) {
            myWidgetsSelectedId = setupId
            loadWidgetIntoDraft(setupId)
        } else if (installed.isNotEmpty()) {
            val first = installed[0]
            myWidgetsSelectedId = first
            loadWidgetIntoDraft(first)
        } else {
            loadCatalogDefault(1)
        }

        setContent {
            val title = when (currentDestination) {
                AppDestination.Browse -> "Browse widgets"
                AppDestination.MyWidgets -> "My widgets"
                AppDestination.Settings -> "Settings"
            }

            AppShell(
                destination = currentDestination,
                title = title,
                expanded = false,
                onDestination = { currentDestination = it },
            ) {
                when (currentDestination) {
                    AppDestination.Browse -> CatalogScreen(
                        entries = Catalog.filter(Catalog.entries(), catalogFilter),
                        filter = catalogFilter,
                        onFilter = { catalogFilter = it },
                        onOpen = { entry ->
                            detailEntry = entry
                            draftHtml = WidgetConfig.defaultHtml()
                            draftDataJson = "{}"
                            draftName = entry.label
                        },
                        thumbnail = { null },
                        failed = emptySet(),
                        onRetry = {},
                        expanded = false,
                    )
                    AppDestination.MyWidgets -> MyWidgetsScreen(
                        items = WidgetList.items(AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, AgentWidgetProvider::class.java)), base),
                        onOpen = { id ->
                            myWidgetsSelectedId = id
                            loadWidgetIntoDraft(id)
                        },
                        onBrowse = { currentDestination = AppDestination.Browse },
                        expanded = false,
                    )
                    AppDestination.Settings -> SettingsScreen(
                        onHelp = { },
                        onMedia = { currentOverlay = FlowOverlay.MediaAccess },
                        onAgent = { },
                        onAbout = { },
                    )
                }
            }

            OverlayHost(
                overlay = currentOverlay,
                mediaAccess = mediaAccess,
                onAdd = {
                    currentOverlay = FlowOverlay.None
                    performAddWidget()
                },
                onCancel = { currentOverlay = FlowOverlay.None },
                onOpenSettings = {
                    currentOverlay = FlowOverlay.None
                    openNotificationSettings()
                },
                onKeepEditing = { currentOverlay = FlowOverlay.None },
                onReviewSaved = { currentOverlay = FlowOverlay.None },
                onDiscard = { currentOverlay = FlowOverlay.None },
                onDismiss = { currentOverlay = FlowOverlay.None },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        mediaAccess = MediaRuntime.hasAccess(applicationContext)
        val filter = IntentFilter(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        registerReceiver(notificationReceiver, filter, Context.RECEIVER_EXPORTED)
    }

    override fun onPause() {
        super.onPause()
        runCatching { unregisterReceiver(notificationReceiver) }
    }

    private fun parseEntryMode(intent: Intent?): EntryMode {
        val action = intent?.action ?: return EntryMode.Normal
        return when {
            action.contains("CONFIG") || action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE -> EntryMode.LauncherConfig
            action.contains("MEDIA") -> EntryMode.MediaSetup
            action.contains("PIN") -> EntryMode.AgentPin
            else -> EntryMode.Normal
        }
    }

    private fun loadCatalogDefault(catalogId: Int) {
        val entry = Catalog.entries().find { it.directory == "clock" } ?: Catalog.entries().first()
        draftHtml = WidgetConfig.defaultHtml()
        draftDataJson = "{}"
        draftName = entry.label
    }

    private fun loadWidgetIntoDraft(widgetId: Int) {
        val root = WidgetInstances.readRoot(base, widgetId)
        draftHtml = WidgetConfig.readLayout(root)
        draftDataJson = WidgetConfig.readData(root)
        draftName = WidgetInstances.label(base, widgetId)
    }

    private fun saveCurrentDraft() {
        val id = myWidgetsSelectedId
        val installed = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, AgentWidgetProvider::class.java))
        if (id != null && id in installed) {
            val root = WidgetInstances.readRoot(base, id)
            WidgetConfig.layoutDir(root).mkdirs()
            File(WidgetConfig.layoutDir(root), "widget.html").writeText(draftHtml, Charsets.UTF_8)
            WidgetConfig.writeData(root, draftDataJson)
            File(root, "name.txt").writeText(draftName, Charsets.UTF_8)
            CoroutineScope(Dispatchers.Main).launch {
                publisher.update(this@GuiActivity, id)
            }
        }
    }

    private fun performAddWidget() {
        val id = (1000..9999).random()
        val root = WidgetInstances.ensure(base, id)
        File(WidgetConfig.layoutDir(root), "widget.html").writeText(draftHtml, Charsets.UTF_8)
        WidgetConfig.writeData(root, draftDataJson)
        File(root, "name.txt").writeText(draftName.ifEmpty { "Widget" }, Charsets.UTF_8)
        myWidgetsSelectedId = id
        currentDestination = AppDestination.MyWidgets
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        runCatching { startActivity(intent) }
    }
}
