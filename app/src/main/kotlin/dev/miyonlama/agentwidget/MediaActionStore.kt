package dev.miyonlama.agentwidget

import org.json.JSONObject
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

data class ActionRequest(val widgetId: Int, val revision: String, val regionId: Int) {
    fun uri(): String {
        require(widgetId > 0 && canonicalRevision(revision) && regionId in 0..7) { "Invalid media action identity" }
        return "agentwidget://media/$widgetId/$revision/$regionId"
    }
    companion object {
        fun parse(uri: String): ActionRequest? = runCatching {
            val parsed = URI(uri)
            require(parsed.scheme == "agentwidget" && parsed.rawAuthority == "media" && parsed.rawQuery == null && parsed.rawFragment == null)
            val parts = parsed.rawPath.split('/')
            require(parts.size == 4 && parts[0].isEmpty())
            val result = ActionRequest(parts[1].toInt(), parts[2], parts[3].toInt())
            require(result.uri() == uri)
            result
        }.getOrNull()
    }
}

data class ActionAuthority(val widgetId: Int, val revision: String, val epoch: String,
    val sessionId: String?, val regions: Map<Int, MediaAction>)

private fun canonicalRevision(value: String): Boolean = runCatching { UUID.fromString(value).toString() == value }.getOrDefault(false)

class MediaActionStore(private val privateRoot: File) {
    fun stage(record: ActionAuthority): Unit = synchronized(lock) {
        validate(record)
        val directory = directory(record.widgetId).apply { check(isDirectory || mkdirs()) { "Cannot create media authority directory" } }
        atomic(File(directory, record.revision + ".json"), JSONObject().apply {
            put("widgetId", record.widgetId); put("revision", record.revision); put("epoch", record.epoch)
            put("sessionId", record.sessionId ?: JSONObject.NULL)
            put("regions", JSONObject().apply { record.regions.forEach { (id, action) -> put(id.toString(), action.wire) } })
        }.toString())
        clean(directory, current(record.widgetId)?.revision, record.revision)
    }

    fun activate(widgetId: Int, revision: String): Unit = synchronized(lock) {
        require(canonicalRevision(revision)) { "Invalid media revision" }
        val record = read(widgetId, revision)
        require(record != null) { "Cannot activate an unstaged media revision" }
        val directory = directory(widgetId)
        atomic(File(directory, "active.json"), JSONObject().put("revision", revision).toString())
        val latest = directory.listFiles()?.filter { isRecord(it) }?.maxByOrNull { it.lastModified() }?.nameWithoutExtension
        clean(directory, revision, latest)
    }

    fun current(widgetId: Int): ActionAuthority? = synchronized(lock) {
        runCatching {
            val revision = JSONObject(File(directory(widgetId), "active.json").readText()).getString("revision")
            read(widgetId, revision)
        }.getOrNull()
    }

    fun invalidate(widgetId: Int): Unit = synchronized(lock) {
        val directory = directory(widgetId)
        directory.listFiles()?.filter { it.name == "active.json" || isRecord(it) }?.forEach { it.delete() }
        directory.delete()
        Unit
    }

    private fun read(widgetId: Int, revision: String): ActionAuthority? = runCatching {
        require(canonicalRevision(revision))
        val value = JSONObject(File(directory(widgetId), revision + ".json").readText())
        val regions = value.getJSONObject("regions")
        val record = ActionAuthority(value.getInt("widgetId"), value.getString("revision"), value.getString("epoch"),
            if (value.isNull("sessionId")) null else value.getString("sessionId"),
            regions.keys().asSequence().associate { key -> key.toInt() to requireNotNull(MediaAction.fromWire(regions.getString(key))) })
        validate(record)
        require(record.widgetId == widgetId && record.revision == revision)
        record
    }.getOrNull()

    private fun directory(id: Int): File {
        require(id > 0) { "Invalid widget ID" }
        return File(privateRoot, id.toString())
    }

    private fun validate(record: ActionAuthority) {
        require(record.widgetId > 0 && canonicalRevision(record.revision)) { "Invalid media authority identity" }
        require(record.epoch.isNotBlank() && record.epoch.length <= 160) { "Invalid media epoch" }
        require(record.sessionId == null || record.sessionId.isNotBlank() && record.sessionId.length <= 160) { "Invalid media session identity" }
        require(record.regions.size <= 8 && record.regions.keys.all { it in 0..7 }) { "Invalid media authority regions" }
    }

    private fun isRecord(file: File): Boolean = file.extension == "json" && canonicalRevision(file.nameWithoutExtension)
    private fun clean(directory: File, active: String?, staged: String?) {
        directory.listFiles()?.filter { isRecord(it) && it.nameWithoutExtension != active && it.nameWithoutExtension != staged }?.forEach { it.delete() }
    }
    private fun atomic(target: File, text: String) {
        val temporary = File(target.parentFile, target.name + ".tmp")
        try {
            temporary.writeText(text, Charsets.UTF_8)
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { temporary.delete() }
    }
    companion object { private val lock = Any() }
}

object MediaActionPolicy {
    fun authorize(request: ActionRequest, record: ActionAuthority?, installedIds: Set<Int>,
        sourceEnabled: Boolean, current: MediaSnapshot): MediaAction? {
        if (!sourceEnabled || request.widgetId !in installedIds || record == null ||
            record.widgetId != request.widgetId || record.revision != request.revision ||
            record.epoch != current.epoch || record.sessionId == null || record.sessionId != current.sessionId ||
            current.status !in setOf(MediaStatus.PLAYING, MediaStatus.PAUSED)) return null
        val action = record.regions[request.regionId] ?: return null
        return action.takeIf { it in setOf(MediaAction.PREVIOUS, MediaAction.PLAY, MediaAction.PAUSE, MediaAction.NEXT) && it in current.actions }
    }
}
