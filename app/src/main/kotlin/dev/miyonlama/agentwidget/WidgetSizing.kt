package dev.miyonlama.agentwidget

object WidgetSizing {
    private const val MIN_SIZE_PX = 64

    fun size(widthDp: Int, heightDp: Int, density: Float): Pair<Int, Int> {
        val width = (widthDp * density).toInt().coerceAtLeast(MIN_SIZE_PX)
        val height = (heightDp * density).toInt().coerceAtLeast(width / 4).coerceAtLeast(MIN_SIZE_PX)
        return width to height
    }
}
