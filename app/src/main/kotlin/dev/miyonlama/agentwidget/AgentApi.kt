package dev.miyonlama.agentwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.UUID

class AgentApi(private val context: Context) {
    private val manager get() = AppWidgetManager.getInstance(context)
    private val base get() = WidgetConfig.filesDir(context)
    private fun installed() = manager.getAppWidgetIds(ComponentName(context, AgentWidgetProvider::class.java))
    private fun requireWidget(id: Int) { agentRequire(id in installed(), "unknown_widget", "Widget $id is not installed") }

    fun execute(request: JSONObject): JSONObject {
        check(Looper.myLooper() != Looper.getMainLooper()) { "Agent execution requires a Binder worker" }
        val command = AgentProtocol.parse(request)
        val args = command.parameters
        return runBlocking {
            when (command.operation) {
                "capabilities" -> capabilities()
                "list" -> withContext(Dispatchers.Main) {
                    JSONObject().put("widgets", JSONArray().apply { installed().forEach { id ->
                        val row = JSONObject().put("widgetId", id)
                        try {
                            val bundle = AgentBundle.read(WidgetInstances.readRoot(base, id))
                            val live = MediaFields.enabled(bundle.dataJson)
                            val frame = WidgetPublisher.frame(context, id, live)
                            row.put("name", bundle.name ?: "Custom layout").put("revision", bundle.revision())
                                .put("width", frame.first).put("height", frame.second).put("liveMedia", live)
                                .put("recoveryRequired", AgentWorkspace.needsPublication(WidgetInstances.directory(base, id)))
                        } catch (e: Exception) {
                            row.put("error", JSONObject().put("code", (e as? AgentFailure)?.code ?: "read_failed").put("message", e.message))
                        }
                        put(row)
                    } })
                }
                "export" -> export(args)
                "preview" -> preview(AgentBundle.fromJson(args.getJSONObject("bundle")), args.getInt("width"), args.getInt("height"))
                "apply" -> apply(args.getInt("widgetId"), args.getString("expectedRevision"), AgentBundle.fromJson(args.getJSONObject("bundle")))
                "pin" -> AgentPins.stage(context, AgentBundle.fromJson(args.getJSONObject("bundle")))
                "pin_status" -> AgentPins.store(context).status(args.getString("requestId"))
                else -> throw AgentFailure("unsupported", "Operation is not available in this build")
            }
        }
    }

    private fun capabilities(): JSONObject = JSONObject()
        .put("protocolVersion", AgentProtocol.VERSION).put("appVersion", BuildConfig.VERSION_NAME)
        .put("appVersionCode", BuildConfig.VERSION_CODE).put("debuggable", BuildConfig.DEBUG)
        .put("operations", JSONArray(AgentProtocol.operations))
        .put("templates", JSONArray(AndroidTemplateAssets(context).names()))
        .put("nativeSources", JSONArray(listOf("media")))
        .put("nativeActions", JSONArray(MediaAction.entries.map { it.wire }))
        .put("pinSupported", manager.isRequestPinAppWidgetSupported)
        .put("limits", JSONObject().put("htmlBytes", AgentBundle.MAX_TEXT).put("dataBytes", AgentBundle.MAX_TEXT)
            .put("assetCount", AgentBundle.MAX_ASSETS).put("assetBytes", AgentBundle.MAX_ASSET)
            .put("bundleBytes", AgentBundle.MAX_TOTAL).put("requestBytes", AgentRequestStore.MAX_REQUEST_BYTES)
            .put("minPreviewSide", 64).put("maxPreviewSide", 2048))

    private suspend fun export(args: JSONObject): JSONObject {
        if (args.has("widgetId")) return withContext(Dispatchers.Main) {
            val id = args.getInt("widgetId")
            requireWidget(id)
            val bundle = AgentBundle.read(WidgetInstances.readRoot(base, id))
            JSONObject().put("widgetId", id).put("revision", bundle.revision()).put("bundle", bundle.toJson()).also {
                if (AgentWorkspace.needsPublication(WidgetInstances.directory(base, id))) {
                    it.put("recoveryRequired", true).put("recoveryError", JSONObject().put("code", "recovery_failed")
                        .put("message", "Previous content still needs publication; repair the exported bundle and apply it"))
                }
            }
        }
        val name = args.getString("template")
        val assets = AndroidTemplateAssets(context)
        agentRequire(name in assets.names(), message = "Unknown template: $name")
        val staged = Files.createTempDirectory(context.cacheDir.toPath(), "agent-template-").toFile()
        return try {
            EditorStore(staged, assets).saveTemplate(name, assets.read(name))
            JSONObject().put("template", name).put("bundle", AgentBundle.read(staged).toJson())
        } finally { staged.deleteRecursively() }
    }

    private suspend fun preview(bundle: AgentBundle, width: Int, height: Int): JSONObject {
        val staged = Files.createTempDirectory(context.cacheDir.toPath(), "agent-preview-").toFile()
        var success: RenderOutcome.Success? = null
        return try {
            bundle.write(staged)
            val outcome = WidgetRenderer(context, staged).render(width, height, bundle.html, bundle.dataJson)
            if (outcome is RenderOutcome.Failure) throw AgentFailure("render_failed", outcome.message)
            success = outcome as RenderOutcome.Success
            val bytes = ByteArrayOutputStream().also {
                check(outcome.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Cannot encode preview" }
            }.toByteArray()
            JSONObject().put("width", outcome.bitmap.width).put("height", outcome.bitmap.height)
                .put("frameWidth", width).put("frameHeight", height)
                .put("image", JSONObject().put("mimeType", "image/png").put("base64", Base64.getEncoder().encodeToString(bytes)))
                .put("regions", JSONArray().apply { outcome.interaction?.layout?.regions?.forEach { region ->
                    put(JSONObject().put("id", region.id).put("action", region.action.wire).put("label", region.label)
                        .put("bounds", JSONObject().put("left", region.box.left).put("top", region.box.top)
                            .put("right", region.box.right).put("bottom", region.box.bottom)))
                } })
        } finally { success?.artworkLease?.close(); staged.deleteRecursively() }
    }

    internal suspend fun apply(id: Int, expected: String, bundle: AgentBundle): JSONObject {
        val frame = withContext(Dispatchers.Main) {
            requireWidget(id)
            agentRequire(AgentBundle.read(WidgetInstances.readRoot(base, id)).revision() == expected, "conflict", "Widget changed; export it again")
            WidgetPublisher.frame(context, id, MediaFields.enabled(bundle.dataJson))
        }
        val root = WidgetInstances.directory(base, id)
        val staged = AgentWorkspace.stage(root, bundle)
        val media = if (MediaFields.enabled(bundle.dataJson)) withContext(Dispatchers.Main) { MediaRuntime.current(context) } else null
        var success: RenderOutcome.Success? = null
        try {
            val outcome = WidgetRenderer(context, staged).render(frame.first, frame.second, bundle.html, bundle.dataJson, media)
            if (outcome is RenderOutcome.Failure) throw AgentFailure("render_failed", outcome.message)
            success = outcome as RenderOutcome.Success
            val publication = UUID.randomUUID().toString()
            WidgetPublisher.writeSuccess(staged, outcome, publication)
            withContext(Dispatchers.Main) {
                requireWidget(id)
                agentRequire(AgentBundle.read(WidgetInstances.readRoot(base, id)).revision() == expected, "conflict", "Widget changed during preview; export it again")
                agentRequire(WidgetPublisher.frame(context, id, MediaFields.enabled(bundle.dataJson)) == frame, "conflict", "Widget resized during preview; retry")
                agentRequire(media == null || MediaRuntime.current(context).snapshot == media.snapshot, "conflict", "Media source changed during preview; retry")
                MediaRuntime.invalidateRender(id)
                AgentWorkspace.install(root, staged, expected) {
                    check(WidgetPublisher.publishPrepared(context, id, publication, outcome)) { "Native publication was superseded" }
                }
                AgentWorkspace.publicationRestored(root)
                AgentSync.notify(context)
                MediaRuntime.resync(context)
            }
            return JSONObject().put("widgetId", id).put("revision", bundle.revision())
                .put("publicationRevision", publication).put("publicationState", "accepted_by_system")
                .put("width", frame.first).put("height", frame.second)
        } catch (e: Exception) {
            if (AgentWorkspace.needsPublication(root)) {
                try { restorePublication(id) }
                catch (restore: Exception) { throw AgentFailure("recovery_failed", "Previous files restored; publication needs recovery: ${restore.message}") }
                throw AgentFailure("publication_failed", e.message ?: "Publication failed; previous widget restored")
            }
            throw e
        } finally { success?.artworkLease?.close(); AgentWorkspace.releaseStage(staged) }
    }

    fun recoverForRequest(command: AgentCommand) = runBlocking {
        val id = command.recoveryWidgetId() ?: return@runBlocking
        if (id !in installed()) return@runBlocking
        val root = WidgetInstances.directory(base, id)
        try { withContext(Dispatchers.Main) { AgentWorkspace.recover(root) } }
        catch (e: Exception) { throw AgentFailure("recovery_failed", e.message ?: "Cannot restore previous files") }
        if (AgentWorkspace.needsPublication(root)) runCatching { restorePublication(id) }
    }

    private data class RecoveryRender(val root: File, val bundle: AgentBundle, val media: MediaFrame?,
        val snapshot: AgentPublicationSnapshot, val isCurrent: () -> Boolean)

    private suspend fun restorePublication(id: Int) {
        val prepared = withContext(Dispatchers.Main) {
            requireWidget(id)
            val root = WidgetInstances.readRoot(base, id)
            val bundle = AgentBundle.read(root)
            val live = MediaFields.enabled(bundle.dataJson)
            val media = if (live) MediaRuntime.current(context) else null
            val frame = WidgetPublisher.frame(context, id, live)
            MediaRuntime.invalidateRender(id)
            MediaActionStore(File(context.filesDir, "media-actions")).invalidate(id)
            RecoveryRender(root, bundle, media, AgentPublicationSnapshot(bundle.revision(), frame, media?.snapshot),
                MediaRuntime.renderCheckpoint(id))
        }
        val frame = prepared.snapshot.frame
        val outcome = WidgetRenderer(context, prepared.root).render(frame.first, frame.second,
            prepared.bundle.html, prepared.bundle.dataJson, prepared.media)
        if (outcome is RenderOutcome.Failure) throw AgentFailure("recovery_failed", outcome.message)
        outcome as RenderOutcome.Success
        try {
            val revision = UUID.randomUUID().toString()
            withContext(Dispatchers.Main) {
                requireWidget(id)
                val current = AgentBundle.read(WidgetInstances.readRoot(base, id))
                val live = MediaFields.enabled(current.dataJson)
                val media = if (live) MediaRuntime.current(context) else null
                prepared.snapshot.requireCurrent(AgentPublicationSnapshot(current.revision(),
                    WidgetPublisher.frame(context, id, live), media?.snapshot), prepared.isCurrent())
                check(WidgetPublisher.publishPrepared(context, id, revision, outcome, prepared.isCurrent))
                WidgetPublisher.writeSuccess(prepared.root, outcome, revision)
                AgentWorkspace.publicationRestored(WidgetInstances.directory(base, id))
                AgentSync.notify(context)
                MediaRuntime.resync(context)
            }
        } finally { outcome.artworkLease?.close() }
    }
}
