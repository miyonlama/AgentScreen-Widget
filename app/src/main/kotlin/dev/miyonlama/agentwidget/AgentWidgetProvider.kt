package dev.miyonlama.agentwidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class AgentWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context, ids)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        refresh(context, intArrayOf(appWidgetId))
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        val base = WidgetConfig.filesDir(context)
        oldWidgetIds.zip(newWidgetIds).forEach { (oldId, newId) ->
            WidgetInstances.restore(base, oldId, newId)
        }
        super.onRestored(context, oldWidgetIds, newWidgetIds)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetInstances.directory(WidgetConfig.filesDir(context), it).deleteRecursively() }
        super.onDeleted(context, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        try {
            when (intent.action) {
                AgentActions.ACTION_SET -> setValue(context, intent)
                AgentActions.ACTION_REFRESH -> refreshCommand(context, intent)
                AgentActions.ACTION_RENDER_TEST -> renderTest(context, intent)
                AgentActions.ACTION_DUMP -> dump(context, intent)
                else -> super.onReceive(context, intent)
            }
        } catch (e: IllegalArgumentException) {
            WidgetConfig.lastError(context).writeText(e.message ?: "Invalid widget ID", Charsets.UTF_8)
            AgentSync.notify(context)
        }
    }

    private fun setValue(context: Context, intent: Intent) {
        val key = intent.getStringExtra(AgentActions.EXTRA_KEY) ?: return
        val value = intent.getStringExtra(AgentActions.EXTRA_VALUE) ?: ""
        val base = WidgetConfig.filesDir(context)
        val installed = installedIds(context)
        val requested = requestedId(intent)
        if (requested == null) {
            WidgetConfig.writeData(base, AgentData.merge(WidgetConfig.readData(base), key, value))
            val legacyIds = installed.filter { WidgetInstances.readRoot(base, it) == base }.toIntArray()
            refresh(context, legacyIds)
        } else {
            val target = WidgetInstances.targets(requested, installed)
            val root = WidgetInstances.ensure(base, target.single())
            WidgetConfig.writeData(root, AgentData.merge(WidgetConfig.readData(root), key, value))
            refresh(context, target)
        }
        AgentSync.notify(context)
    }

    private fun refreshCommand(context: Context, intent: Intent) {
        val requested = requestedId(intent)
        val targets = requested?.let { WidgetInstances.targets(it, installedIds(context)) }
        refresh(context, targets)
    }

    private fun renderTest(context: Context, intent: Intent) {
        val base = WidgetConfig.filesDir(context)
        val requested = requestedId(intent)
        val root = if (requested == null) base else {
            WidgetInstances.targets(requested, installedIds(context))
            WidgetInstances.ensure(base, requested)
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val outcome = WidgetRenderer(context, root).render(
                    720, 360, WidgetConfig.readLayout(root), WidgetConfig.readData(root)
                )
                when (outcome) {
                    is RenderOutcome.Success -> {
                        writeSuccess(root, outcome.bitmap)
                        AgentSync.notify(context)
                    }
                    is RenderOutcome.Failure -> {
                        writeFailure(root, outcome.message)
                        AgentSync.notify(context)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun dump(context: Context, intent: Intent) {
        val base = WidgetConfig.filesDir(context)
        val requested = requestedId(intent)
        val root = if (requested == null) base else {
            WidgetInstances.targets(requested, installedIds(context))
            WidgetInstances.ensure(base, requested)
        }
        val error = WidgetConfig.lastError(root).takeIf { it.exists() }?.readText()
        if (error != null) WidgetConfig.lastError(root).writeText(error, Charsets.UTF_8)
    }

    private fun refresh(context: Context, requestedIds: IntArray? = null) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            refreshMutex.withLock {
                try {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = requestedIds ?: installedIds(context, manager)
                    if (ids.isEmpty()) return@withLock
                    val base = WidgetConfig.filesDir(context)
                    val outcome = withTimeoutOrNull(9_000L) {
                        coroutineScope {
                            ids.map { id ->
                                async {
                                    val root = WidgetInstances.readRoot(base, id)
                                    val (width, height) = widgetSize(context, manager, id)
                                    id to root to WidgetRenderer(context, root).render(
                                        width, height, WidgetConfig.readLayout(root), WidgetConfig.readData(root)
                                    )
                                }
                            }.awaitAll()
                        }
                    }
                    if (outcome == null) {
                        ids.forEach { id -> writeFailure(WidgetInstances.readRoot(base, id), "Render timed out", manager, id, context) }
                    } else {
                        outcome.forEach { (idRoot, result) ->
                            val (id, root) = idRoot
                            when (result) {
                                is RenderOutcome.Success -> publish(context, manager, id, root, result.bitmap)
                                is RenderOutcome.Failure -> writeFailure(root, result.message, manager, id, context)
                            }
                        }
                    }
                    AgentSync.notify(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    private fun publish(context: Context, manager: AppWidgetManager, id: Int, root: java.io.File, bitmap: Bitmap) {
        writeSuccess(root, bitmap)
        val views = RemoteViews(context.packageName, R.layout.widget_image)
        views.setImageViewBitmap(R.id.image, bitmap)
        manager.updateAppWidget(id, views)
    }

    private fun writeSuccess(root: java.io.File, bitmap: Bitmap) {
        WidgetConfig.lastPng(root).outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        WidgetConfig.lastError(root).delete()
    }

    private fun writeFailure(root: java.io.File, message: String) {
        WidgetConfig.lastError(root).writeText(message, Charsets.UTF_8)
    }

    private fun writeFailure(
        root: java.io.File,
        message: String,
        manager: AppWidgetManager,
        id: Int,
        context: Context
    ) {
        writeFailure(root, message)
        val views = RemoteViews(context.packageName, R.layout.widget_error)
        views.setTextViewText(R.id.message, message)
        manager.updateAppWidget(id, views)
    }

    private fun widgetSize(context: Context, manager: AppWidgetManager, id: Int): Pair<Int, Int> {
        val options = manager.getAppWidgetOptions(id)
        val density = context.resources.displayMetrics.density
        return WidgetSizing.size(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 250),
            density
        )
    }

    private fun requestedId(intent: Intent): Int? =
        if (intent.hasExtra(AgentActions.EXTRA_WIDGET_ID)) {
            intent.getIntExtra(AgentActions.EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        } else null

    private fun installedIds(context: Context): IntArray =
        installedIds(context, AppWidgetManager.getInstance(context))

    private fun installedIds(context: Context, manager: AppWidgetManager): IntArray =
        manager.getAppWidgetIds(ComponentName(context, AgentWidgetProvider::class.java))

    companion object {
        private val refreshMutex = Mutex()
    }
}
