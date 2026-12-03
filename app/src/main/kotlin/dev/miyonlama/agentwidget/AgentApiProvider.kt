package dev.miyonlama.agentwidget

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class AgentApiProvider : ContentProvider() {
    private val requests by lazy { AgentRequestStore(File(requireNotNull(context).filesDir, "agent-api/requests")) }
    private val api by lazy { AgentApi(requireNotNull(context).applicationContext) }
    private val uploads = ConcurrentHashMap<String, CompletableFuture<Unit>>()
    private val workers = Executors.newFixedThreadPool(2) { task -> Thread(task, "agent-upload").apply { isDaemon = true } }
    private val deadlines = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, "agent-upload-timeout").apply { isDaemon = true } }

    override fun onCreate() = true

    private fun authorize() {
        if (Binder.getCallingUid() != 2000) throw SecurityException("Agent authoring API requires an authorized ADB shell")
        requireNotNull(context).enforceCallingPermission("android.permission.DUMP", "ADB shell permission required")
    }

    private fun target(uri: Uri): Pair<String, String> {
        val parts = uri.pathSegments
        agentRequire(uri.scheme == "content" && uri.authority == AgentProtocol.AUTHORITY &&
            uri.query == null && uri.fragment == null && parts.size == 3 && parts[0] == "v1" &&
            parts[1] in setOf("requests", "responses"), message = "Unknown agent endpoint")
        AgentProtocol.validateId(parts[2])
        return parts[1] to parts[2]
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        authorize()
        val (kind, id) = target(uri)
        if (mode == "w" && kind == "requests") {
            agentRequire(uploads.size < 4, "busy", "Too many uploads are active")
            val ready = CompletableFuture<Unit>()
            agentRequire(uploads.putIfAbsent(id, ready) == null, "conflict", "Request upload already active")
            val pipe = ParcelFileDescriptor.createReliablePipe()
            val deadline = deadlines.schedule({ runCatching { pipe[0].closeWithError("Upload timed out") } }, 30, TimeUnit.SECONDS)
            workers.execute {
                try {
                    ParcelFileDescriptor.AutoCloseInputStream(pipe[0]).use { requests.upload(id, it) }
                    ready.complete(Unit)
                } catch (e: Exception) { ready.completeExceptionally(e) }
                finally { deadline.cancel(false); uploads.remove(id, ready) }
            }
            return pipe[1]
        }
        agentRequire(mode == "r" && kind == "responses", message = "Write requests; read responses")
        runCatching { uploads[id]?.get(35, TimeUnit.SECONDS) }
        val result = requests.response(id, api::recoverForRequest, api::execute)
        return ParcelFileDescriptor.open(result, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        authorize()
        val (kind, id) = target(uri)
        agentRequire(kind == "requests" && selection == null && selectionArgs == null, message = "Delete only a complete request ID")
        runCatching { uploads[id]?.get(35, TimeUnit.SECONDS) }
        return if (requests.delete(id)) 1 else 0
    }

    override fun getType(uri: Uri): String { authorize(); target(uri); return "application/json" }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        authorize(); throw UnsupportedOperationException("Use streamed agent requests")
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? { authorize(); throw UnsupportedOperationException() }
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        authorize(); throw UnsupportedOperationException()
    }
}
