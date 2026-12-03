package dev.miyonlama.agentwidget

import java.io.File

data class WidgetItem(
    val id: Int,
    val label: String,
    val directory: String?,
    val broken: Boolean,
)

object WidgetList {

    fun items(installed: IntArray, base: File): List<WidgetItem> =
        installed.filter { it > 0 }.map { id ->
            val root = WidgetInstances.directory(base, id)
            WidgetItem(
                id = id,
                label = WidgetInstances.label(base, id),
                directory = null,
                broken = WidgetConfig.lastError(root).isFile,
            )
        }
}
