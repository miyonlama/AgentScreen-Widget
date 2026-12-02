package dev.miyonlama.agentwidget

import org.json.JSONObject

object AgentData {

    fun merge(dataJson: String?, key: String, value: String): String {
        val obj = try {
            JSONObject(dataJson ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        obj.put(key, value)
        return obj.toString()
    }

    fun script(dataJson: String): String {
        val json = try {
            JSONObject(dataJson).toString()
        } catch (_: Exception) {
            "{}"
        }
        return "window.agentData = " + json.replace("<", "\\u003c") + ";"
    }
}
