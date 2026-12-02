package dev.miyonlama.agentwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

object WidgetPublisher {
    suspend fun update(context: Context, widgetId: Int, mediaFrame: MediaFrame? = null,
        notifyFileObservers: Boolean = true, isCurrent: () -> Boolean = { true }) {
        val root = WidgetInstances.readRoot(WidgetConfig.filesDir(context), widgetId)
        val mediaDirectory = artworkDirectory(context, widgetId)
        var captured: RenderOutcome.Success? = null
        try {
            val manager = AppWidgetManager.getInstance(context)
            if (!isCurrent() || widgetId !in manager.getAppWidgetIds(ComponentName(context, AgentWidgetProvider::class.java))) return
            val data = WidgetConfig.readData(root)
            val (width, height) = frame(context, widgetId, MediaFields.enabled(data))
            val outcome = WidgetRefresh.each(intArrayOf(widgetId), 9_000,
                render = {
                    WidgetRenderer(context, root, mediaDirectory).render(width, height, WidgetConfig.readLayout(root), data, mediaFrame)
                        .also { captured = it as? RenderOutcome.Success }
                }, failure = { _, message -> RenderOutcome.Failure(message) }).single()
            if (!isCurrent()) return
            when (outcome) {
                is RenderOutcome.Failure -> {
                    WidgetConfig.lastError(root).writeText(outcome.message, Charsets.UTF_8)
                    if (!MediaFields.enabled(data)) withContext(Dispatchers.Main) {
                        if (isCurrent()) {
                            val views = RemoteViews(context.packageName, R.layout.widget_error)
                            views.setTextViewText(R.id.message, outcome.message)
                            manager.updateAppWidget(widgetId, views)
                            MediaActionStore(File(context.filesDir, "media-actions")).invalidate(widgetId)
                        }
                    }
                }
                is RenderOutcome.Success -> {
                    val revision = UUID.randomUUID().toString()
                    val published = withContext(Dispatchers.Main) {
                        publishPrepared(context, widgetId, revision, outcome, isCurrent)
                    }
                    if (published && isCurrent()) writeSuccess(root, outcome, revision)
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (isCurrent()) WidgetConfig.lastError(root).writeText(e.message ?: "Widget publication failed", Charsets.UTF_8)
        } finally {
            captured?.artworkLease?.close()
            if (notifyFileObservers && isCurrent()) AgentSync.notify(context)
        }
    }

    internal fun publishPrepared(context: Context, widgetId: Int, revision: String,
        outcome: RenderOutcome.Success, isCurrent: () -> Boolean = { true }): Boolean {
        check(android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) { "Publish on the main thread" }
        if (!isCurrent()) return false
        val store = MediaActionStore(File(context.filesDir, "media-actions"))
        val interaction = outcome.interaction
        if (interaction != null) store.stage(ActionAuthority(widgetId, revision, interaction.epoch,
            interaction.sessionId, interaction.layout.regions.associate { it.id to it.action }))
        val views = WidgetActionViews.build(context, widgetId, revision, outcome)
        if (!isCurrent()) return false
        AppWidgetManager.getInstance(context).updateAppWidget(widgetId, views)
        if (!isCurrent()) return false
        if (interaction != null) store.activate(widgetId, revision) else store.invalidate(widgetId)
        MediaArtworkStore.markPublished(artworkDirectory(context, widgetId), outcome.artworkLease?.key)
        return true
    }

    fun frame(context: Context, widgetId: Int, interactive: Boolean): Pair<Int, Int> {
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val estimated = WidgetSizing.currentFrame(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 250),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0),
            context.resources.displayMetrics.density,
            context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
        if (!interactive) return estimated
        val home = context.packageManager.resolveActivity(android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory(android.content.Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        val padding = android.appwidget.AppWidgetHostView.getDefaultPaddingForWidget(context,
            ComponentName(context, AgentWidgetProvider::class.java), null)
        return WidgetSizing.interactiveFrame(estimated, home, padding.top + padding.bottom)
    }

    fun artworkDirectory(context: Context, widgetId: Int): File {
        require(widgetId > 0) { "Invalid widget ID" }
        return File(context.filesDir, "media-runtime/$widgetId/artwork")
    }

    fun writeSuccess(root: File, success: RenderOutcome.Success, revision: String? = null) {
        root.mkdirs()
        val temporary = File(root, ".last-render-" + UUID.randomUUID() + ".png")
        try {
            temporary.outputStream().use { check(success.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Cannot encode widget diagnostic" } }
            Files.move(temporary.toPath(), WidgetConfig.lastPng(root).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            val interaction = JSONObject().put("revision", revision ?: JSONObject.NULL)
            val layout = success.interaction?.layout
            if (layout != null) {
                interaction.put("frameWidthPx", layout.frameWidthPx).put("frameHeightPx", layout.frameHeightPx)
                    .put("contentBounds", boxJson(layout.contentBounds))
                    .put("regions", JSONArray().apply { layout.regions.forEach {
                        put(JSONObject().put("id", it.id).put("action", it.action.wire).put("bounds", boxJson(it.box)))
                    } })
            } else interaction.put("regions", JSONArray())
            File(root, "last-interactions.json").writeText(interaction.toString(2), Charsets.UTF_8)
            WidgetConfig.lastError(root).delete()
        } finally { temporary.delete() }
    }

    private fun boxJson(box: Box) = JSONObject().put("left", box.left).put("top", box.top)
        .put("right", box.right).put("bottom", box.bottom)
}
