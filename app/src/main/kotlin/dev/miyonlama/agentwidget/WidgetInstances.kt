package dev.miyonlama.agentwidget

import java.io.File
import java.nio.file.Files

object WidgetInstances {
    fun directory(base: File, id: Int): File {
        require(id > 0) { "Invalid widget ID" }
        return File(base, "widgets/$id")
    }

    fun readRoot(base: File, id: Int?): File =
        id?.let { directory(base, it) }?.takeIf { WidgetConfig.layoutDir(it).isDirectory } ?: base

    @Synchronized
    fun ensure(base: File, id: Int): File {
        val root = directory(base, id)
        if (WidgetConfig.layoutDir(root).isDirectory) return root
        check(root.parentFile!!.isDirectory || root.parentFile!!.mkdirs()) { "Cannot create widget directory" }
        val staging = Files.createTempDirectory(root.parentFile!!.toPath(), ".$id-").toFile()
        try {
            val source = WidgetConfig.layoutDir(base)
            val layout = WidgetConfig.layoutDir(staging)
            if (source.exists()) check(source.copyRecursively(layout)) { "Cannot copy existing layout" }
            check(layout.isDirectory || layout.mkdirs()) { "Cannot create layout directory" }
            val html = File(layout, "widget.html")
            if (!html.exists()) html.writeText(WidgetConfig.defaultHtml(), Charsets.UTF_8)
            val data = File(layout, "data.json")
            if (!data.exists()) data.writeText("{}", Charsets.UTF_8)
            if (root.exists()) {
                check(layout.renameTo(WidgetConfig.layoutDir(root))) { "Cannot initialize widget layout" }
            } else {
                check(staging.renameTo(root)) { "Cannot initialize widget" }
            }
        } finally {
            staging.deleteRecursively()
        }
        return root
    }

    fun targets(requested: Int?, installed: IntArray): IntArray {
        if (requested == null) return installed
        require(requested > 0 && requested in installed) { "Unknown widget ID: $requested" }
        return intArrayOf(requested)
    }

    @Synchronized
    fun restore(base: File, oldId: Int, newId: Int) {
        val source = directory(base, oldId)
        val target = directory(base, newId)
        if (source.exists() && !target.exists()) {
            check(source.renameTo(target)) { "Cannot restore widget $newId" }
        }
    }

    fun label(base: File, id: Int): String {
        val file = File(directory(base, id), "name.txt")
        return if (file.isFile) file.readText(Charsets.UTF_8).trim().take(80) else "Custom layout"
    }

    @Synchronized
    fun commit(base: File, id: Int, staged: File): File {
        val root = ensure(base, id)
        val stagedLayout = WidgetConfig.layoutDir(staged)
        check(stagedLayout.isDirectory) { "Staged widget has no layout" }
        stagedLayout.copyRecursively(WidgetConfig.layoutDir(root), overwrite = true)
        File(staged, "name.txt").takeIf { it.isFile }?.copyTo(File(root, "name.txt"), overwrite = true)
        return root
    }
}

object WidgetSelection {
    fun ids(installed: IntArray): List<Int> = installed.filter { it > 0 }

    fun selected(requested: Int?, installed: IntArray): Int? =
        requested?.takeIf { it in installed } ?: installed.firstOrNull()
}
