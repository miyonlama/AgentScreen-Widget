package dev.miyonlama.agentwidget

object WidgetSizing {
    fun interactiveFrame(estimated: Pair<Int, Int>, hostPackage: String?, verticalPaddingPx: Int): Pair<Int, Int> {
        // shortcut: tested Nova reports height before vertical host padding; revisit if its size contract changes.
        val inset = if (hostPackage == "com.teslacoilsw.launcher") verticalPaddingPx.coerceAtLeast(0) else 0
        return estimated.first to (estimated.second - inset).coerceAtLeast(1)
    }

    private const val MIN_SIZE_PX = 64
    private const val PREVIEW_WIDTH_PX = 720
    private const val PREVIEW_HEIGHT_PX = 360

    fun currentFrame(
        minWidthDp: Int?, minHeightDp: Int?, maxWidthDp: Int?, maxHeightDp: Int?,
        density: Float, landscape: Boolean
    ): Pair<Int, Int> = previewSize(
        if (landscape) maxWidthDp?.takeIf { it > 0 } ?: minWidthDp else minWidthDp,
        if (landscape) minHeightDp else maxHeightDp?.takeIf { it > 0 } ?: minHeightDp,
        density
    )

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
