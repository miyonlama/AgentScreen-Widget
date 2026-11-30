package dev.miyonlama.agentwidget

import android.content.Context
import java.io.File

object WidgetConfig {

    fun filesDir(context: Context): File = context.getExternalFilesDir(null)!!

    fun layoutDir(filesDir: File): File = File(filesDir, "layout")

    fun layoutDir(context: Context): File = layoutDir(filesDir(context))

    fun readLayout(filesDir: File): String {
        val file = File(layoutDir(filesDir), "widget.html")
        return if (file.exists()) file.readText(Charsets.UTF_8) else defaultHtml()
    }

    fun readLayout(context: Context): String = readLayout(filesDir(context))

    fun readData(filesDir: File): String {
        val file = File(layoutDir(filesDir), "data.json")
        return if (file.exists()) file.readText(Charsets.UTF_8) else "{}"
    }

    fun readData(context: Context): String = readData(filesDir(context))

    fun writeData(context: Context, json: String) {
        val dir = layoutDir(context)
        dir.mkdirs()
        File(dir, "data.json").writeText(json, Charsets.UTF_8)
    }

    fun lastPng(context: Context): File = File(filesDir(context), "last-render.png")

    fun lastError(context: Context): File = File(filesDir(context), "last-error.txt")

    fun defaultHtml(): String = """<!doctype html>
<html><head><meta charset="utf-8"><style>
html,body{margin:0;height:100%;background:#111;color:#eee;font:32px sans-serif;display:flex;align-items:center;justify-content:center}
</style></head><body><div id="v">Agent Widget</div><script>
var a=window.agentData||{};document.getElementById('v').textContent=a.city||'Agent Widget';
</script></body></html>"""
}
