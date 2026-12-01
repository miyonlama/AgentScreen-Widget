package dev.miyonlama.agentwidget

object WidgetSizing {
    private const val MIN_SIZE_PX = 64
    private const val PREVIEW_WIDTH_PX = 720
    private const val PREVIEW_HEIGHT_PX = 360

    fun previewSize(widthDp: Int?, heightDp: Int?, density: Float): Pair<Int, Int> =
        if (widthDp == null || heightDp == null || widthDp <= 0 || heightDp <= 0) {
            PREVIEW_WIDTH_PX to PREVIEW_HEIGHT_PX
        } else {
            size(widthDp, heightDp, density)
        }

    fun size(widthDp: Int, heightDp: Int, density: Float): Pair<Int, Int> {
        val width = (widthDp * density).toInt().coerceAtLeast(MIN_SIZE_PX)
        val height = (heightDp * density).toInt().coerceAtLeast(width / 4).coerceAtLeast(MIN_SIZE_PX)
        return width to height
    }
}
