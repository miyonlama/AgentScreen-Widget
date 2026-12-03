package dev.miyonlama.agentwidget

import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

data class UiDraftState(
    val root: File,
    val bundle: AgentBundle,
    val widgetId: Int?,
    val expectedRevision: String?,
    val templateDirectory: String?,
    val originalRevision: String,
) {
    val dirty: Boolean get() = bundle.revision() != originalRevision
    fun draft() = Draft(root, bundle.html, bundle.dataJson, bundle.name ?: "Custom layout",
        templateDirectory, widgetId == null, dirty)
}

// Only the small session ID goes in Android saved state; authored bytes stay in private files.
class UiDraftStore(private val directory: File) {
    private fun root(id: String): File {
        require(runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)) { "Invalid draft reference" }
        return File(directory, id)
    }

    fun create(bundle: AgentBundle, widgetId: Int? = null, expectedRevision: String? = null,
        templateDirectory: String? = null): String {
        require(widgetId == null || widgetId > 0 && expectedRevision != null) { "Missing instance revision" }
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create draft storage" }
        val id = UUID.randomUUID().toString()
        val target = root(id)
        try {
            // Reading an existing bundle may preserve unfinished authored HTML/data for repair.
            check(target.mkdir()) { "Cannot stage draft" }
            val layout = WidgetConfig.layoutDir(target).apply { mkdirs() }
            File(layout, "widget.html").writeText(bundle.html, Charsets.UTF_8)
            File(layout, "data.json").writeText(bundle.dataJson, Charsets.UTF_8)
            bundle.assets.forEach { (path, bytes) ->
                val file = File(WidgetConfig.assetsDir(target), path)
                AgentBundle.rejectLinks(target, file)
                file.parentFile!!.mkdirs()
                file.writeBytes(bytes)
            }
            bundle.name?.let { File(target, "name.txt").writeText(it, Charsets.UTF_8) }
            write(File(target, "session.json"), JSONObject()
                .put("widgetId", widgetId ?: JSONObject.NULL)
                .put("expectedRevision", expectedRevision ?: JSONObject.NULL)
                .put("templateDirectory", templateDirectory ?: JSONObject.NULL)
                .put("originalRevision", expectedRevision ?: bundle.revision()).toString())
            directory.listFiles().orEmpty().filter { it.isDirectory && it.name != id }
                .sortedByDescending { it.lastModified() }.drop(9).forEach { it.deleteRecursively() }
            return id
        } catch (e: Exception) { target.deleteRecursively(); throw e }
    }

    fun load(id: String): UiDraftState {
        val target = root(id)
        val file = File(target, "session.json")
        check(file.isFile && File(WidgetConfig.layoutDir(target), "widget.html").isFile) {
            "Draft is no longer available. Reopen the layout; no widget was changed."
        }
        val meta = JSONObject(file.readText(Charsets.UTF_8))
        return UiDraftState(target, AgentBundle.read(target),
            if (meta.isNull("widgetId")) null else meta.getInt("widgetId"),
            if (meta.isNull("expectedRevision")) null else meta.getString("expectedRevision"),
            if (meta.isNull("templateDirectory")) null else meta.getString("templateDirectory"),
            meta.getString("originalRevision"))
    }

    fun edit(id: String, html: String? = null, dataJson: String? = null, name: String? = null, rename: Boolean = false) {
        val target = load(id).root
        html?.let {
            require(it.toByteArray(Charsets.UTF_8).size <= AgentBundle.MAX_TEXT) { "HTML exceeds 1 MiB" }
            write(File(WidgetConfig.layoutDir(target), "widget.html"), it)
        }
        dataJson?.let {
            require(it.toByteArray(Charsets.UTF_8).size <= AgentBundle.MAX_TEXT) { "Data exceeds 1 MiB" }
            write(File(WidgetConfig.layoutDir(target), "data.json"), it)
        }
        if (rename) {
            require(name == null || name.length <= 80 && name.none { it.isISOControl() }) { "Use at most 80 printable characters" }
            if (name == null) File(target, "name.txt").delete() else write(File(target, "name.txt"), name)
        }
    }

    fun markSaved(id: String, revision: String) {
        val target = load(id).root
        val file = File(target, "session.json")
        val meta = JSONObject(file.readText(Charsets.UTF_8))
        write(file, meta.put("expectedRevision", revision).put("originalRevision", revision).toString())
    }

    fun replace(id: String, bundle: AgentBundle, templateDirectory: String): String {
        val current = load(id)
        check(current.widgetId != null && current.expectedRevision != null) { "Reopen the installed widget before replacing its layout." }
        return create(bundle, current.widgetId, current.expectedRevision, templateDirectory)
    }

    private fun write(file: File, text: String) {
        val temporary = File(file.parentFile, file.name + ".tmp")
        temporary.writeText(text, Charsets.UTF_8)
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
