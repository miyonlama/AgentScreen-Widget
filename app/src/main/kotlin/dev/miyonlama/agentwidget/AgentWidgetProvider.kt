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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AgentWidgetProvider : AppWidgetProvider() {

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AgentActions.ACTION_SET -> {
                val key = intent.getStringExtra(AgentActions.EXTRA_KEY) ?: return
                val value = intent.getStringExtra(AgentActions.EXTRA_VALUE) ?: ""
                val merged = AgentData.merge(WidgetConfig.readData(context), key, value)
                WidgetConfig.writeData(context, merged)
                refresh(context)
                AgentSync.notify(context)
            }
            AgentActions.ACTION_REFRESH -> refresh(context)
            AgentActions.ACTION_RENDER_TEST -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    try {
                        val outcome = WidgetRenderer(context).render(
                            720, 360, WidgetConfig.readLayout(context), WidgetConfig.readData(context)
                        )
                        when (outcome) {
                            is RenderOutcome.Success -> {
                                WidgetConfig.lastPng(context).outputStream().use { out ->
                                    outcome.bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                                }
                                lastErrorText = null
                                WidgetConfig.lastError(context).delete()
                                AgentSync.notify(context)
                            }
                            is RenderOutcome.Failure -> {
                                lastErrorText = outcome.message
                                WidgetConfig.lastError(context).writeText(outcome.message, Charsets.UTF_8)
                                AgentSync.notify(context)
                            }
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
            AgentActions.ACTION_DUMP -> {
                val error = lastErrorText
                if (error != null) {
                    WidgetConfig.lastError(context).writeText(error, Charsets.UTF_8)
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    private fun refresh(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, AgentWidgetProvider::class.java))
                if (ids.isEmpty()) return@launch
                val html = WidgetConfig.readLayout(context)
                val data = WidgetConfig.readData(context)
                val outcome = withTimeoutOrNull(9_000L) {
                    ids.map { id ->
                        val (width, height) = widgetSize(context, manager, id)
                        id to WidgetRenderer(context).render(width, height, html, data)
                    }
                }
                if (outcome == null) {
                    fail(context, manager, ids, "Render timed out")
                    AgentSync.notify(context)
                    return@launch
                }
                val failures = outcome.filter { it.second is RenderOutcome.Failure }
                if (failures.isNotEmpty()) {
                    val message = (failures.first().second as RenderOutcome.Failure).message
                    fail(context, manager, ids, message)
                    AgentSync.notify(context)
                } else {
                    outcome.forEach { (id, result) ->
                        val bitmap = (result as RenderOutcome.Success).bitmap
                        WidgetConfig.lastPng(context).outputStream().use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                        }
                        val views = RemoteViews(context.packageName, R.layout.widget_image)
                        views.setImageViewBitmap(R.id.image, bitmap)
                        manager.updateAppWidget(id, views)
                    }
                    lastErrorText = null
                    WidgetConfig.lastError(context).delete()
                    AgentSync.notify(context)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun widgetSize(
        context: Context,
        manager: AppWidgetManager,
        id: Int
    ): Pair<Int, Int> {
        val options: Bundle = manager.getAppWidgetOptions(id)
        val density = context.resources.displayMetrics.density
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 250)
        return WidgetSizing.size(widthDp, heightDp, density)
    }

    private fun fail(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        message: String
    ) {
        lastErrorText = message
        WidgetConfig.lastError(context).writeText(message, Charsets.UTF_8)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_error)
            views.setTextViewText(R.id.message, message)
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        @Volatile
        private var lastErrorText: String? = null
    }
}
