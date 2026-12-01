package dev.miyonlama.agentwidget

import android.content.Context
import java.io.File

object WidgetConfig {

    fun filesDir(context: Context): File = context.getExternalFilesDir(null) ?: context.filesDir

    fun layoutDir(filesDir: File): File = File(filesDir, "layout")

    fun layoutDir(context: Context): File = layoutDir(filesDir(context))

    fun assetsDir(filesDir: File): File = File(layoutDir(filesDir), "assets")

    fun assetsDir(context: Context): File = assetsDir(filesDir(context))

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

    fun writeData(context: Context, json: String) = writeData(filesDir(context), json)

    fun writeData(filesDir: File, json: String) {
        val dir = layoutDir(filesDir)
        dir.mkdirs()
        val target = File(dir, "data.json")
        val tmp = File(dir, "data.json.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun lastPng(filesDir: File): File = File(filesDir, "last-render.png")

    fun lastPng(context: Context): File = lastPng(filesDir(context))

    fun lastError(filesDir: File): File = File(filesDir, "last-error.txt")

    fun lastError(context: Context): File = lastError(filesDir(context))

    fun defaultHtml(): String = """<!doctype html>
<html><head><meta charset="utf-8"><style>
html,body{margin:0;height:100%;background:#111;color:#eee;font:32px sans-serif;display:flex;align-items:center;justify-content:center}
</style></head><body><div id="v">Agent Widget</div><script>
var a=window.agentData||{};document.getElementById('v').textContent=a.city||'Agent Widget';
</script></body></html>"""
}
