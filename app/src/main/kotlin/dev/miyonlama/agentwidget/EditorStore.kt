package dev.miyonlama.agentwidget

import java.io.File

interface TemplateAssets {
    fun names(): List<String>
    fun read(name: String): String
    fun data(name: String): String = "{}"
    fun copyAssets(name: String, destination: File) {}
}

data class EditorState(val html: String, val dataJson: String, val isDefault: Boolean)

class EditorStore(private val filesDir: File, private val assets: TemplateAssets) {

    fun load(): EditorState {
        val html = WidgetConfig.readLayout(filesDir)
        return EditorState(html, WidgetConfig.readData(filesDir), html == WidgetConfig.defaultHtml())
    }

    fun saveHtml(html: String) {
        val dir = WidgetConfig.layoutDir(filesDir)
        dir.mkdirs()
        val target = File(dir, "widget.html")
        val tmp = File(dir, "widget.html.tmp")
        tmp.writeText(html, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(html, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun saveData(json: String) = WidgetConfig.writeData(filesDir, json)

    fun templateNames(): List<String> = assets.names()

    fun templateHtml(name: String): String = assets.read(name)

    fun templateData(name: String): String = assets.data(name)

    fun saveTemplate(name: String, html: String) {
        assets.copyAssets(name, WidgetConfig.assetsDir(filesDir))
        saveData(assets.data(name))
        saveHtml(html)
        File(filesDir, "name.txt").writeText(name, Charsets.UTF_8)
    }
}
