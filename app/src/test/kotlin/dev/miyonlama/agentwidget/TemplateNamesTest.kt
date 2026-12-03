package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TemplateNamesTest {
    @Test fun setupSelectsOnlyAnInstalledPositiveWidgetId() {
        assertEquals(49, mediaSetupId(49, intArrayOf(46, 49)))
        assertNull(mediaSetupId(50, intArrayOf(46, 49)))
        assertNull(mediaSetupId(-1, intArrayOf(46, 49)))
        assertNull(mediaSetupId(0, intArrayOf(0)))
    }
    @Test fun liveAndStaticMediaRemainSeparate() {
        assertEquals("Live media", TemplateNames.label("media"))
        assertEquals("media", TemplateNames.directory("Live media"))
        assertEquals("Spotify demo", TemplateNames.label("spotify"))
        assertEquals("spotify", TemplateNames.directory("Spotify demo"))
    }
    @Test fun existingTemplateLabelsKeepTheirDirectories() {
        for ((directory, label) in listOf("calendar" to "Calendar", "clock" to "Clock", "prayer" to "Prayer")) {
            assertEquals(label, TemplateNames.label(directory))
            assertEquals(directory, TemplateNames.directory(label))
        }
    }
}
