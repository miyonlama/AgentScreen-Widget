package dev.miyonlama.agentwidget

import dev.miyonlama.agentwidget.ui.AppDestination
import dev.miyonlama.agentwidget.ui.destinationLabel
import dev.miyonlama.agentwidget.ui.useRail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationSpecTest {
    @Test fun labelsMatchApprovedDestinations() {
        assertEquals("Browse", destinationLabel(AppDestination.Browse))
        assertEquals("My widgets", destinationLabel(AppDestination.MyWidgets))
        assertEquals("Settings", destinationLabel(AppDestination.Settings))
    }

    @Test fun railStartsAtExpandedWidth() {
        assertFalse(useRail(599))
        assertTrue(useRail(600))
    }
}
