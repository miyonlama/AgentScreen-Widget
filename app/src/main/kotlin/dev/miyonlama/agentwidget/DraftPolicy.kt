package dev.miyonlama.agentwidget

import org.json.JSONObject
import java.io.File

data class Draft(
    val root: File,
    val html: String,
    val dataJson: String,
    val name: String,
    val templateDirectory: String?,
    val isNew: Boolean,
    val dirty: Boolean,
)

object DraftPolicy {

    fun isDirty(base: Draft, edits: Map<String, String>): Boolean {
        if (base.dirty) return true
        val before = runCatching { JSONObject(base.dataJson) }.getOrDefault(JSONObject())
        val after = runCatching { JSONObject(editedData(base, edits)) }.getOrDefault(JSONObject())
        return before.toString() != after.toString()
    }

    fun editedData(base: Draft, edits: Map<String, String>): String =
        FriendlyFields.apply(base.dataJson, edits)

    fun mayLoadTemplate(current: Draft, incomingDirectory: String): Boolean = !current.dirty
}
