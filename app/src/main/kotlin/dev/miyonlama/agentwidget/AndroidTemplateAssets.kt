package dev.miyonlama.agentwidget

import android.content.Context

class AndroidTemplateAssets(private val context: Context) : TemplateAssets {

    override fun names(): List<String> =
        context.assets.list("templates")?.sorted() ?: emptyList()

    override fun read(name: String): String =
        context.assets.open("templates/$name/widget.html").bufferedReader().use { it.readText() }
}
