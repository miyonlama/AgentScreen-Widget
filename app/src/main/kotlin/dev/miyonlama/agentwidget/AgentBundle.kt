package dev.miyonlama.agentwidget

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

class AgentFailure(val code: String, message: String) : IllegalArgumentException(message)

internal fun agentRequire(condition: Boolean, code: String = "invalid_request", message: String) {
    if (!condition) throw AgentFailure(code, message)
}

data class AgentBundle(
    val html: String,
    val dataJson: String,
    val assets: Map<String, ByteArray> = emptyMap(),
    val name: String? = null,
) {
    private fun validate(content: Boolean = true) {
        agentRequire((!content || html.isNotBlank()) && html.toByteArray(Charsets.UTF_8).size <= MAX_TEXT, message = "HTML must contain 1–1048576 UTF-8 bytes")
        agentRequire(dataJson.toByteArray(Charsets.UTF_8).size <= MAX_TEXT, message = "Data exceeds 1048576 UTF-8 bytes")
        agentRequire(!content || name == null || name.length <= 80 && name.none { it.isISOControl() }, message = "Name must be at most 80 printable characters")
        if (content) validateData(dataJson)
        agentRequire(assets.size <= MAX_ASSETS, message = "At most 128 assets are allowed")
        var total = html.toByteArray(Charsets.UTF_8).size.toLong() + dataJson.toByteArray(Charsets.UTF_8).size
        assets.forEach { (path, bytes) ->
            validatePath(path)
            agentRequire(bytes.size <= MAX_ASSET, message = "Asset exceeds 8 MiB: $path")
            total += bytes.size
            var prefix = path.substringBeforeLast('/', "")
            while (prefix.isNotEmpty()) {
                agentRequire(prefix !in assets, message = "Asset path is also a file: $prefix")
                prefix = prefix.substringBeforeLast('/', "")
            }
        }
        agentRequire(total <= MAX_TOTAL, message = "Authored bundle exceeds 16 MiB")
    }

    fun toJson(): JSONObject = JSONObject().put("html", html).put("dataJson", dataJson)
        .put("assets", JSONObject().apply { assets.toSortedMap().forEach { (path, bytes) ->
            put(path, Base64.getEncoder().encodeToString(bytes))
        } }).also { if (name != null) it.put("name", name) }

    fun revision(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun add(bytes: ByteArray) { digest.update(ByteBuffer.allocate(8).putLong(bytes.size.toLong()).array()); digest.update(bytes) }
        add("agent-widget-bundle-v1".toByteArray(Charsets.UTF_8))
        add(html.toByteArray(Charsets.UTF_8)); add(dataJson.toByteArray(Charsets.UTF_8))
        add(if (name == null) byteArrayOf(0) else byteArrayOf(1) + name.toByteArray(Charsets.UTF_8))
        assets.toSortedMap().forEach { (path, bytes) -> add(path.toByteArray(Charsets.UTF_8)); add(bytes) }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun write(root: File) {
        validate()
        val layout = WidgetConfig.layoutDir(root)
        check(layout.isDirectory || layout.mkdirs()) { "Cannot create bundle layout" }
        rejectLinks(root, layout)
        File(layout, "widget.html").also { rejectLinks(root, it); it.writeText(html, Charsets.UTF_8) }
        File(layout, "data.json").also { rejectLinks(root, it); it.writeText(dataJson, Charsets.UTF_8) }
        assets.forEach { (path, bytes) ->
            val file = File(WidgetConfig.assetsDir(root), path)
            rejectLinks(root, file)
            check(file.parentFile!!.isDirectory || file.parentFile!!.mkdirs()) { "Cannot create asset directory" }
            file.writeBytes(bytes)
        }
        val label = File(root, "name.txt").also { rejectLinks(root, it) }
        if (name != null) label.writeText(name, Charsets.UTF_8) else label.delete()
    }

    companion object {
        const val MAX_TEXT = 1_048_576
        const val MAX_ASSET = 8_388_608
        const val MAX_TOTAL = 16_777_216
        const val MAX_ASSETS = 128
        private val extensions = setOf("png", "jpg", "jpeg", "webp", "ttf", "otf", "woff", "woff2", "txt", "md")

        private fun validateData(text: String) {
            var index = 0
            fun whitespace() { while (index < text.length && text[index] in " \t\r\n") index++ }
            fun expect(character: Char) {
                whitespace()
                agentRequire(index < text.length && text[index] == character, message = "Data must be a strict JSON string map")
                index++
            }
            fun quoted() {
                expect('\"')
                while (index < text.length) {
                    val character = text[index++]
                    if (character == '\"') return
                    agentRequire(character.code >= 32, message = "Control character in data string")
                    if (character == '\\') {
                        agentRequire(index < text.length, message = "Incomplete JSON escape")
                        val escape = text[index++]
                        agentRequire(escape in "\"\\/bfnrtu", message = "Invalid JSON escape")
                        if (escape == 'u') {
                            agentRequire(index + 4 <= text.length && text.substring(index, index + 4).all { it in "0123456789abcdefABCDEF" }, message = "Invalid Unicode escape")
                            index += 4
                        }
                    }
                }
                throw AgentFailure("invalid_request", "Unclosed data string")
            }
            expect('{'); whitespace()
            if (index < text.length && text[index] != '}') {
                while (true) {
                    quoted(); expect(':'); quoted(); whitespace()
                    if (index < text.length && text[index] == '}') break
                    expect(',')
                }
            }
            expect('}'); whitespace()
            agentRequire(index == text.length, message = "Trailing content after data JSON")
        }

        fun fromJson(json: JSONObject): AgentBundle {
            agentRequire(json.keys().asSequence().all { it in setOf("html", "dataJson", "assets", "name") }, message = "Unknown bundle field")
            val html = json.opt("html")
            val data = json.opt("dataJson")
            val name = json.opt("name")
            val files = json.opt("assets")
            agentRequire(html is String && data is String && (name == null || name is String) &&
                (files == null || files is JSONObject), message = "Bundle needs HTML/dataJson strings and an assets object")
            val assets = linkedMapOf<String, ByteArray>()
            val objectFiles = files as? JSONObject ?: JSONObject()
            agentRequire(objectFiles.length() <= MAX_ASSETS, message = "At most 128 assets are allowed")
            var total = 0L
            objectFiles.keys().forEach { path ->
                validatePath(path)
                val value = objectFiles.get(path)
                agentRequire(value is String && value.length <= ((MAX_ASSET + 2L) / 3 * 4), message = "Invalid or oversized asset: $path")
                val bytes = try { Base64.getDecoder().decode(value as String) }
                catch (_: IllegalArgumentException) { throw AgentFailure("invalid_request", "Invalid base64 asset: $path") }
                total += bytes.size
                agentRequire(total <= MAX_TOTAL, message = "Authored bundle exceeds 16 MiB")
                assets[path] = bytes
            }
            return AgentBundle(html as String, data as String, assets, name as String?).also { it.validate() }
        }

        fun read(root: File): AgentBundle {
            val layout = WidgetConfig.layoutDir(root)
            fun text(file: File, limit: Int, fallback: String): String {
                rejectLinks(root, file)
                if (!file.exists()) return fallback
                agentRequire(file.isFile && file.length() <= limit, message = "Invalid or oversized file: ${file.name}")
                return try { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.readBytes())).toString() }
                catch (_: Exception) { throw AgentFailure("invalid_request", "File is not UTF-8: ${file.name}") }
            }
            val html = text(File(layout, "widget.html"), MAX_TEXT, WidgetConfig.defaultHtml())
            val data = text(File(layout, "data.json"), MAX_TEXT, "{}")
            val assets = linkedMapOf<String, ByteArray>()
            val assetRoot = WidgetConfig.assetsDir(root)
            rejectLinks(root, assetRoot)
            var total = 0L
            if (assetRoot.exists()) {
                agentRequire(assetRoot.isDirectory, message = "Assets must be a directory")
                assetRoot.walkTopDown().forEach { file ->
                    rejectLinks(root, file)
                    if (file.isFile) {
                        val path = file.relativeTo(assetRoot).invariantSeparatorsPath
                        validatePath(path)
                        total += file.length()
                        agentRequire(assets.size < MAX_ASSETS && file.length() <= MAX_ASSET && total <= MAX_TOTAL, message = "Stored assets exceed bundle limits")
                        assets[path] = file.readBytes()
                    }
                }
            }
            val label = File(root, "name.txt")
            val name = if (label.exists()) text(label, 320, "") else null
            return AgentBundle(html, data, assets, name).also { it.validate(content = false) }
        }

        private fun validatePath(path: String) {
            val parts = path.split('/')
            agentRequire(path.length in 1..512 && parts.all { part ->
                part.isNotEmpty() && part != "." && part != ".." &&
                    part.none { it.isISOControl() || it in "\\:*?\"<>|" } && part.last() !in " ."
            } && path.substringAfterLast('.').lowercase() in extensions, message = "Unsafe or unsupported asset path: $path")
        }

        internal fun rejectLinks(root: File, file: File) {
            agentRequire(file.toPath().normalize().startsWith(root.toPath().normalize()), message = "File escapes bundle root")
            var current: File? = file
            while (current != null) {
                agentRequire(!Files.isSymbolicLink(current.toPath()), message = "Symlinks are not allowed in bundles")
                if (current == root) break
                current = current.parentFile
            }
        }
    }
}

object AgentWorkspace {
    private val activeStages = mutableSetOf<String>()
    private fun journal(root: File) = File(root.parentFile, ".agent-${root.name}-transaction.json")
    private fun recovery(root: File) = File(root.parentFile, ".agent-${root.name}-recovery")

    @Synchronized fun stage(root: File, bundle: AgentBundle): File {
        check(root.parentFile!!.isDirectory || root.parentFile!!.mkdirs()) { "Cannot create widget parent" }
        cleanAbandonedStages(root.parentFile!!)
        val staged = Files.createTempDirectory(root.parentFile!!.toPath(), ".agent-${root.name}-stage-").toFile()
        activeStages.add(staged.absolutePath)
        try {
            val known = setOf("layout", "name.txt", "last-render.png", "last-error.txt", "last-interactions.json")
            var copied = 0L
            root.listFiles()?.filter { it.name !in known }?.forEach { source ->
                source.walkTopDown().forEach { file ->
                    AgentBundle.rejectLinks(root, file)
                    if (file.isFile) copied += file.length()
                    agentRequire(copied <= 67_108_864, message = "Unrecognized instance files exceed preservation limit")
                }
                check(source.copyRecursively(File(staged, source.name))) { "Cannot preserve instance files" }
            }
            bundle.write(staged)
            return staged
        } catch (e: Exception) { releaseStage(staged); throw e }
    }

    @Synchronized fun releaseStage(staged: File) {
        staged.deleteRecursively()
        activeStages.remove(staged.absolutePath)
    }

    private fun cleanAbandonedStages(parent: File) {
        parent.listFiles().orEmpty().forEach { staged ->
            val match = Regex("\\.agent-([1-9][0-9]*)-stage-[A-Za-z0-9-]+").matchEntire(staged.name)
                ?: return@forEach
            if (staged.absolutePath !in activeStages && !Files.isSymbolicLink(staged.toPath()) &&
                !journal(File(parent, match.groupValues[1])).exists()) {
                check(staged.deleteRecursively()) { "Cannot reclaim abandoned staging" }
            }
        }
    }

    @Synchronized fun install(root: File, staged: File, expectedRevision: String, publish: () -> Unit) {
        recover(root)
        val original = if (root.exists()) root else null
        agentRequire(original == null || AgentBundle.read(root).revision() == expectedRevision, "conflict", "Widget changed; export it again")
        check(staged.parentFile!!.canonicalFile == root.parentFile!!.canonicalFile && staged.isDirectory) { "Staging must be beside the widget" }
        val backup = File(root.parentFile, ".agent-${root.name}-backup-${UUID.randomUUID()}")
        val record = JSONObject().put("stage", staged.name).put("backup", backup.name)
            .put("hadRoot", root.exists()).put("committed", false)
        saveJournal(root, record)
        try {
            if (root.exists()) check(root.renameTo(backup)) { "Cannot preserve previous widget" }
            check(staged.renameTo(root)) { "Cannot install staged widget" }
            publish()
            saveJournal(root, record.put("committed", true))
        } catch (e: Exception) {
            try { recover(root) } catch (recovery: Exception) { e.addSuppressed(recovery) }
            throw e
        }
        recover(root)
    }

    @Synchronized fun recover(root: File): Boolean {
        val marker = journal(root)
        if (!marker.exists()) { cleanAbandonedStages(root.parentFile!!); return false }
        val record = JSONObject(marker.readText(Charsets.UTF_8))
        fun sibling(key: String, kind: String): File {
            val name = record.getString(key)
            check(name.matches(Regex("\\.agent-${Regex.escape(root.name)}-$kind-[A-Za-z0-9-]+"))) { "Invalid transaction journal" }
            return File(root.parentFile, name)
        }
        val staged = sibling("stage", "stage")
        val backup = sibling("backup", "backup")
        val committed = record.getBoolean("committed")
        var restored = false
        if (!committed) {
            FileOutputStream(recovery(root)).use {
                it.write("publication required".toByteArray(Charsets.UTF_8))
                it.fd.sync()
            }
            if (backup.exists()) {
                check(!root.exists() || root.deleteRecursively()) { "Cannot remove interrupted candidate" }
                check(backup.renameTo(root)) { "Cannot restore previous widget" }
                restored = true
            } else if (!record.getBoolean("hadRoot") && !staged.exists() && root.exists()) {
                check(root.deleteRecursively()) { "Cannot remove interrupted new instance" }
                restored = true
            }
        } else check(root.isDirectory) { "Committed widget is missing; backup retained" }
        check(!staged.exists() || staged.deleteRecursively()) { "Cannot clean staging" }
        check(!backup.exists() || backup.deleteRecursively()) { "Cannot clean backup" }
        check(marker.delete()) { "Cannot finish transaction recovery" }
        cleanAbandonedStages(root.parentFile!!)
        return restored
    }

    fun needsPublication(root: File): Boolean = recovery(root).exists()
    fun publicationRestored(root: File) { recovery(root).delete() }

    @Synchronized fun discard(root: File) {
        recover(root)
        check(!root.exists() || root.deleteRecursively()) { "Cannot delete widget" }
        recovery(root).delete()
    }

    private fun saveJournal(root: File, record: JSONObject) {
        val target = journal(root)
        val temp = File(target.path + ".tmp")
        FileOutputStream(temp).use { it.write(record.toString().toByteArray(Charsets.UTF_8)); it.fd.sync() }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
