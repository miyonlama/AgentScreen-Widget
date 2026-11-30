package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizingTest {

    @Test
    fun tinyLauncherOptions_usePreviewSize() {
        assertEquals(720 to 360, WidgetSizing.size(164, 13, 2f))
    }

    @Test
    fun largerLauncherOptions_areRespected() {
        assertEquals(1000 to 600, WidgetSizing.size(500, 300, 2f))
    }
}
