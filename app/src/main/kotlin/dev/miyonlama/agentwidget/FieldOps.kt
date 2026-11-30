package dev.miyonlama.agentwidget

import org.json.JSONObject

object FieldOps {

    fun set(json: String, key: String, value: String): String {
        val obj = parse(json)
        obj.put(key, value)
        return obj.toString()
    }

    fun remove(json: String, key: String): String {
        val obj = parse(json)
        obj.remove(key)
        return obj.toString()
    }

    fun keys(json: String): List<String> {
        val names = parse(json).names() ?: return emptyList()
        return (0 until names.length()).map { names.getString(it) }.sorted()
    }

    private fun parse(json: String): JSONObject = try {
        JSONObject(json)
    } catch (e: Exception) {
        JSONObject()
    }
}
