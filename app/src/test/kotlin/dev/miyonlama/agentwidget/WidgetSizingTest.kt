package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizingTest {
    @Test fun novaInteractiveFrameRemovesItsExtraReportedVerticalPadding() {
        assertEquals(328 to 356, WidgetSizing.interactiveFrame(328 to 388, "com.teslacoilsw.launcher", 32))
        assertEquals(360 to 388, WidgetSizing.interactiveFrame(360 to 420, "com.teslacoilsw.launcher", 32))
    }

    @Test fun otherHostsKeepTheirReportedContentFrame() {
        assertEquals(328 to 388, WidgetSizing.interactiveFrame(328 to 388, "com.android.launcher3", 32))
        assertEquals(328 to 388, WidgetSizing.interactiveFrame(328 to 388, null, 32))
    }


    @Test
    fun portraitFrame_usesPortraitHeightInsteadOfLandscapeMinimum() {
        assertEquals(328 to 356, WidgetSizing.currentFrame(164, 84, 340, 178, 2f, false))
    }

    @Test
    fun landscapeFrame_usesLandscapeWidthAndExistingAspectFloor() {
        assertEquals(680 to 170, WidgetSizing.currentFrame(164, 84, 340, 178, 2f, true))
    }

    @Test
    fun currentFrame_missingMaximums_fallsBackToReportedMinimums() {
        assertEquals(328 to 168, WidgetSizing.currentFrame(164, 84, null, 0, 2f, false))
        assertEquals(328 to 168, WidgetSizing.currentFrame(164, 84, 0, null, 2f, true))
    }

    @Test
    fun currentFrame_withoutWidget_usesStableCanvas() {
        assertEquals(720 to 360, WidgetSizing.currentFrame(null, null, null, null, 2f, false))
    }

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
