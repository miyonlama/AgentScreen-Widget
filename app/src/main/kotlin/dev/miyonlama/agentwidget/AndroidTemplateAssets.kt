package dev.miyonlama.agentwidget

import android.content.Context
import java.io.File
import java.util.Locale

class AndroidTemplateAssets(private val context: Context) : TemplateAssets {

    override fun names(): List<String> =
        context.assets.list("templates")?.map {
            if (it == "spotify") "Spotify demo" else it.replaceFirstChar { c -> c.uppercase() }
        }?.sorted() ?: emptyList()

    override fun read(name: String): String =
        context.assets.open(path(name) + "/widget.html").bufferedReader().use { it.readText() }

    override fun data(name: String): String =
        if (context.assets.list(path(name))?.contains("data.json") == true) {
            context.assets.open(path(name) + "/data.json").bufferedReader().use { it.readText() }
        } else "{}"

    override fun copyAssets(name: String, destination: File) {
        fun copy(source: String, target: File) {
            val children = context.assets.list(source).orEmpty()
            if (children.isNotEmpty()) {
                check(target.isDirectory || target.mkdirs()) { "Cannot create assets directory" }
                children.forEach { copy("$source/$it", File(target, it)) }
            } else {
                context.assets.open(source).use { input -> target.outputStream().use { input.copyTo(it) } }
            }
        }
        if (context.assets.list(path(name))?.contains("assets") == true) {
            copy(path(name) + "/assets", destination)
        }
    }

    fun previewAssets(name: String): File {
        val destination = File(context.cacheDir, "template-preview/" + path(name).substringAfterLast('/') + "/assets")
        copyAssets(name, destination)
        return destination
    }

    private fun path(name: String): String {
        require(name in names()) { "Unknown template" }
        val directory = if (name == "Spotify demo") "spotify" else name.lowercase(Locale.ROOT)
        return "templates/$directory"
    }
}
