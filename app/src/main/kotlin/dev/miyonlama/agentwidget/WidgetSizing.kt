package dev.miyonlama.agentwidget

object WidgetSizing {
    const val MIN_WIDTH = 720
    const val MIN_HEIGHT = 360

    fun size(widthDp: Int, heightDp: Int, density: Float): Pair<Int, Int> {
        val width = (widthDp * density).toInt().coerceAtLeast(MIN_WIDTH)
        val height = (heightDp * density).toInt().coerceAtLeast(MIN_HEIGHT)
        return width to height
    }
}
