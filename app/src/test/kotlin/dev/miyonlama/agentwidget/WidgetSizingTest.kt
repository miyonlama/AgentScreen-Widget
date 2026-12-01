package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizingTest {

    @Test
    fun smallReportedFrame_followsSizeWithAspectFloor() {
        assertEquals(328 to 82, WidgetSizing.size(164, 13, 2f))
    }

    @Test
    fun normalFrame_isRespected() {
        assertEquals(1000 to 600, WidgetSizing.size(500, 300, 2f))
    }

    @Test
    fun tinyFrame_usesGuard() {
        assertEquals(64 to 64, WidgetSizing.size(1, 1, 2f))
    }

    @Test
    fun previewSize_usesCurrentWidgetFrame() {
        assertEquals(418 to 104, WidgetSizing.previewSize(209, 13, 2f))
    }

    @Test
    fun previewSize_withoutWidget_usesStableCanvas() {
        assertEquals(720 to 360, WidgetSizing.previewSize(null, null, 2f))
    }

    @Test
    fun previewSize_invalidDimensions_usesStableCanvas() {
        assertEquals(720 to 360, WidgetSizing.previewSize(0, 0, 2f))
        assertEquals(720 to 360, WidgetSizing.previewSize(-1, 13, 2f))
    }
}
