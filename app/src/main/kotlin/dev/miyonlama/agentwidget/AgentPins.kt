package dev.miyonlama.agentwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

class AgentPinStore(private val root: File, private val now: () -> Long = System::currentTimeMillis) {
    companion object { private val lock = Any() }

    fun directory(id: String): File { AgentProtocol.validateId(id); return File(root, id) }

    private fun state(id: String): JSONObject {
        val folder = directory(id)
        val file = File(folder, "pin.json")
        agentRequire(file.isFile, "expired", "Pin request does not exist or expired")
        val state = JSONObject(file.readText(Charsets.UTF_8))
        if (now() - state.getLong("createdAt") > AgentRequestStore.TTL_MILLIS) {
            folder.deleteRecursively()
            throw AgentFailure("expired", "Pin request expired")
        }
        return state
    }

    fun create(bundle: AgentBundle): String = synchronized(lock) {
        check(root.isDirectory || root.mkdirs()) { "Cannot create pin storage" }
        root.listFiles()?.filter { it.isDirectory }?.forEach { folder ->
            runCatching { state(folder.name) }.onFailure { if (now() - folder.lastModified() > AgentRequestStore.TTL_MILLIS) folder.deleteRecursively() }
        }
        val folders = root.listFiles().orEmpty().filter { it.isDirectory }
        agentRequire(folders.count { runCatching { state(it.name).getString("status") == "pending" }.getOrDefault(true) } < 8,
            "busy", "At most eight pending pin requests are retained for 30 minutes")
        if (folders.size >= 64) folders.filter { runCatching { state(it.name).getString("status") != "pending" }.getOrDefault(false) }
            .minByOrNull { it.lastModified() }?.deleteRecursively()
        val id = UUID.randomUUID().toString()
        val folder = directory(id)
        check(folder.mkdir()) { "Cannot stage pin request" }
        try {
            save(id, JSONObject().put("status", "pending").put("createdAt", now()))
            bundle.write(folder)
            id
        } catch (e: Exception) { folder.deleteRecursively(); throw e }
    }

    fun status(id: String): JSONObject = synchronized(lock) {
        val state = try { state(id) } catch (e: AgentFailure) {
            if (e.code == "expired") return@synchronized JSONObject().put("requestId", id).put("status", "expired")
            throw e
        }
        val result = JSONObject().put("requestId", id).put("status", state.getString("status"))
        if (state.getString("status") == "installed") {
            result.put("widgetId", state.getInt("widgetId"))
            state.optJSONObject("receipt")?.keys()?.forEach { key -> result.put(key, state.getJSONObject("receipt").get(key)) }
        }
        state.optJSONObject("error")?.let { result.put("error", it) }
        result
    }

    fun beginRequest(id: String, installed: IntArray): Boolean = synchronized(lock) {
        val state = state(id)
        if (state.getString("status") != "pending" || state.optBoolean("launched")) return@synchronized false
        state.put("launched", true).put("beforeIds", JSONArray(installed.toList()))
        save(id, state)
        true
    }

    fun claim(id: String, widgetId: Int, installed: IntArray): Boolean = synchronized(lock) {
        val state = state(id)
        if (state.getString("status") != "pending" || state.optBoolean("completing")) return@synchronized false
        agentRequire(state.optBoolean("launched"), "conflict", "Pin was not requested in the foreground")
        val previous = state.getJSONArray("beforeIds")
        agentRequire(widgetId > 0 && widgetId in installed && (0 until previous.length()).none { previous.getInt(it) == widgetId },
            "conflict", "Pin callback did not supply a newly installed widget")
        state.put("completing", true).put("claimedId", widgetId)
        save(id, state)
        true
    }

    fun complete(id: String, widgetId: Int, receipt: JSONObject) = synchronized(lock) {
        val state = state(id)
        agentRequire(state.getString("status") == "pending" && state.optBoolean("completing") && state.optInt("claimedId") == widgetId,
            "conflict", "Pin callback was not claimed")
        save(id, state.put("status", "installed").put("widgetId", widgetId).put("receipt", receipt))
        releaseBundle(id)
    }

    fun fail(id: String, code: String, message: String) = synchronized(lock) {
        val state = state(id)
        if (state.getString("status") == "installed") return@synchronized
        save(id, state.put("status", if (code == "unsupported") "unsupported" else "failed")
            .put("error", JSONObject().put("code", code).put("message", message)))
        releaseBundle(id)
    }

    fun discard(id: String) = synchronized(lock) { directory(id).deleteRecursively() }

    private fun releaseBundle(id: String) {
        val folder = directory(id)
        File(folder, "layout").deleteRecursively(); File(folder, "name.txt").delete(); File(folder, "preview.png").delete()
    }

    private fun save(id: String, state: JSONObject) {
        val file = File(directory(id), "pin.json")
        val temporary = File(directory(id), "pin.json.tmp")
        FileOutputStream(temporary).use { it.write(state.toString().toByteArray(Charsets.UTF_8)); it.fd.sync() }
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}

object AgentPins {
    const val LAUNCH_ACTION = "dev.miyonlama.agentwidget.AGENT_PIN"
    const val EXTRA_REQUEST = "agentPinRequest"
    fun store(context: Context) = AgentPinStore(File(context.filesDir, "agent-pins"))

    suspend fun stage(context: Context, bundle: AgentBundle): JSONObject {
        agentRequire(AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported, "unsupported", "Launcher does not support widget pinning")
        val store = store(context)
        val id = store.create(bundle)
        var success: RenderOutcome.Success? = null
        try {
            val outcome = WidgetRenderer(context, store.directory(id)).render(720, 360, bundle.html, bundle.dataJson)
            if (outcome is RenderOutcome.Failure) throw AgentFailure("render_failed", outcome.message)
            success = outcome as RenderOutcome.Success
            File(store.directory(id), "preview.png").outputStream().use {
                check(outcome.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Cannot encode pin preview" }
            }
            return JSONObject().put("requestId", id).put("status", "pending").put("launchAction", LAUNCH_ACTION)
        } catch (e: Exception) { store.discard(id); throw e }
        finally { success?.artworkLease?.close() }
    }

    fun request(context: Context, id: String) {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, AgentWidgetProvider::class.java)
        val store = store(context)
        if (!store.beginRequest(id, manager.getAppWidgetIds(component))) return
        try {
            if (!manager.isRequestPinAppWidgetSupported) { store.fail(id, "unsupported", "Launcher does not support widget pinning"); return }
            val callback = PendingIntent.getBroadcast(context, 0, Intent(context, AgentPinReceiver::class.java)
                .setData(Uri.parse("agentwidget://pin/$id")), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT)
            val extras = Bundle()
            BitmapFactory.decodeFile(File(store.directory(id), "preview.png").path)?.let { bitmap ->
                val views = RemoteViews(context.packageName, R.layout.widget_image)
                views.setImageViewBitmap(R.id.image, bitmap)
                views.removeAllViews(R.id.action_regions)
                extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, views)
            }
            if (!manager.requestPinAppWidget(component, extras, callback)) store.fail(id, "unsupported", "Launcher rejected the pin request")
        } catch (e: Exception) { store.fail(id, "pin_failed", e.message ?: "Cannot request widget addition") }
    }
}

class AgentPinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        if (uri.scheme != "agentwidget" || uri.host != "pin" || uri.pathSegments.size != 1) return
        val id = uri.pathSegments.single()
        val store = AgentPins.store(context)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        try {
            val manager = AppWidgetManager.getInstance(context)
            val installed = manager.getAppWidgetIds(ComponentName(context, AgentWidgetProvider::class.java))
            agentRequire(!WidgetInstances.directory(WidgetConfig.filesDir(context), widgetId).exists(), "conflict", "Pin cannot overwrite an existing workspace")
            if (!store.claim(id, widgetId, installed)) return
        } catch (e: Exception) { runCatching { store.fail(id, (e as? AgentFailure)?.code ?: "pin_failed", e.message ?: "Invalid pin callback") }; return }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val base = WidgetConfig.filesDir(context)
                val expected = AgentBundle.read(WidgetInstances.readRoot(base, widgetId)).revision()
                val receipt = AgentApi(context.applicationContext).apply(widgetId, expected, AgentBundle.read(store.directory(id)))
                store.complete(id, widgetId, receipt)
            } catch (e: Exception) { runCatching { store.fail(id, (e as? AgentFailure)?.code ?: "pin_failed", e.message ?: "Widget addition failed") } }
            finally { pending.finish() }
        }
    }
}
