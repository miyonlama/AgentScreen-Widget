package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

data class AgentCommand(val operation: String, val parameters: JSONObject) {
    fun recoveryWidgetId(): Int? = if (operation == "export" && parameters.has("widgetId")) parameters.getInt("widgetId") else null
}

object AgentProtocol {
    const val VERSION = 1
    const val AUTHORITY = "dev.miyonlama.agentwidget.agent"
    val operations = listOf("capabilities", "list", "export", "preview", "apply", "pin", "pin_status")

    fun parse(request: JSONObject): AgentCommand {
        agentRequire(request.keys().asSequence().all { it in setOf("version", "operation", "parameters") }, message = "Unknown request field")
        agentRequire(request.opt("version") == VERSION, "unsupported_version", "Supported agent protocol version is 1")
        val operation = request.opt("operation")
        agentRequire(operation is String && operation in operations, "unsupported", "Unknown agent operation")
        val parameters = request.opt("parameters") ?: JSONObject()
        agentRequire(parameters is JSONObject, message = "Parameters must be an object")
        val args = parameters as JSONObject
        val allowed = when (operation) {
            "export" -> setOf("widgetId", "template")
            "preview" -> setOf("bundle", "width", "height")
            "apply" -> setOf("widgetId", "expectedRevision", "bundle")
            "pin" -> setOf("bundle")
            "pin_status" -> setOf("requestId")
            else -> emptySet()
        }
        agentRequire(args.keys().asSequence().all { it in allowed }, message = "Unknown parameter for $operation")
        fun integer(key: String, min: Int, max: Int): Int {
            val value = args.opt(key)
            agentRequire((value is Int || value is Long) && (value as Number).toLong() in min.toLong()..max.toLong(), message = "$key must be an integer from $min through $max")
            return (value as Number).toInt()
        }
        when (operation) {
            "export" -> {
                agentRequire(args.has("widgetId") != args.has("template"), message = "Specify exactly one widgetId or template")
                if (args.has("widgetId")) integer("widgetId", 1, Int.MAX_VALUE)
                else agentRequire(args.opt("template") is String && args.getString("template").length in 1..80, message = "Template name must be a string")
            }
            "preview" -> {
                integer("width", 64, 2048); integer("height", 64, 2048)
                agentRequire(args.opt("bundle") is JSONObject, message = "Bundle must be an object")
            }
            "apply" -> {
                integer("widgetId", 1, Int.MAX_VALUE)
                agentRequire(args.opt("expectedRevision") is String && args.getString("expectedRevision").matches(Regex("[0-9a-f]{64}")), message = "Apply requires expectedRevision from an export")
                agentRequire(args.opt("bundle") is JSONObject, message = "Bundle must be an object")
            }
            "pin" -> agentRequire(args.opt("bundle") is JSONObject, message = "Bundle must be an object")
            "pin_status" -> validateId(args.optString("requestId", ""))
        }
        return AgentCommand(operation as String, args)
    }

    fun validateId(id: String) {
        agentRequire(runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false), message = "Request ID must be a lowercase UUID")
    }

    fun failure(id: String, code: String, message: String): JSONObject = JSONObject()
        .put("version", VERSION).put("requestId", id).put("ok", false)
        .put("error", JSONObject().put("code", code).put("message", message))
}

class AgentRequestStore(private val root: File, private val now: () -> Long = System::currentTimeMillis) {
    companion object {
        const val MAX_REQUEST_BYTES = 33_554_432
        const val TTL_MILLIS = 1_800_000L
        const val MAX_REQUESTS = 32
    }

    @Synchronized fun upload(id: String, input: InputStream) {
        AgentProtocol.validateId(id)
        check(root.isDirectory || root.mkdirs()) { "Cannot create agent request storage" }
        root.listFiles()?.filter { it.isDirectory && now() - it.lastModified() > TTL_MILLIS }?.forEach { it.deleteRecursively() }
        agentRequire(root.listFiles().orEmpty().count { it.isDirectory } < MAX_REQUESTS, "busy", "Clean completed requests or wait for expiry")
        val directory = File(root, id)
        agentRequire(directory.mkdir(), "conflict", "Request ID already exists; read its result instead")
        try {
            val temporary = File(directory, "upload.part")
            temporary.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    agentRequire(total <= MAX_REQUEST_BYTES, message = "Request exceeds 32 MiB")
                    output.write(buffer, 0, count)
                }
            }
            Files.move(temporary.toPath(), File(directory, "request.json").toPath(), StandardCopyOption.ATOMIC_MOVE)
            directory.setLastModified(now())
        } catch (e: Exception) {
            File(directory, "upload.part").delete()
            val failure = e as? AgentFailure
            atomicText(File(directory, "response.json"), AgentProtocol.failure(id, failure?.code ?: "upload_failed",
                e.message ?: "Upload failed").toString())
            directory.setLastModified(now())
            throw e
        }
    }

    @Synchronized fun response(id: String, beforeExecute: (AgentCommand) -> Unit = {}, execute: (JSONObject) -> JSONObject): File {
        AgentProtocol.validateId(id)
        val directory = File(root, id)
        agentRequire(directory.isDirectory, "unknown_request", "Request does not exist or has expired")
        val response = File(directory, "response.json")
        if (response.isFile) return response
        val started = File(directory, "started")
        val result = try {
            agentRequire(!started.exists(), "outcome_unknown", "Process stopped without a durable result; export current content before another mutation")
            val requestFile = File(directory, "request.json")
            agentRequire(requestFile.isFile && requestFile.length() <= MAX_REQUEST_BYTES, message = "Request upload is incomplete")
            val text = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(requestFile.readBytes())).toString()
            val parser = JSONTokener(text)
            val request = parser.nextValue()
            agentRequire(request is JSONObject && parser.nextClean() == '\u0000', message = "Request must be one JSON object")
            val command = AgentProtocol.parse(request as JSONObject)
            atomicText(started, "started")
            beforeExecute(command)
            JSONObject().put("version", AgentProtocol.VERSION).put("requestId", id).put("ok", true)
                .put("result", execute(request))
        } catch (e: AgentFailure) { AgentProtocol.failure(id, e.code, e.message ?: e.code) }
        catch (e: org.json.JSONException) { AgentProtocol.failure(id, "invalid_request", e.message ?: "Invalid JSON") }
        catch (_: java.nio.charset.CharacterCodingException) { AgentProtocol.failure(id, "invalid_request", "Request is not UTF-8") }
        catch (e: Exception) { AgentProtocol.failure(id, "internal_error", e.message ?: "Agent operation failed") }
        atomicText(response, result.toString())
        return response
    }

    @Synchronized fun delete(id: String): Boolean {
        AgentProtocol.validateId(id)
        return File(root, id).deleteRecursively()
    }

    private fun atomicText(target: File, text: String) {
        val temporary = File(target.path + ".tmp")
        FileOutputStream(temporary).use { it.write(text.toByteArray(Charsets.UTF_8)); it.fd.sync() }
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
