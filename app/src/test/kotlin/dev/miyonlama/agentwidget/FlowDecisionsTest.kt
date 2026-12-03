package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowDecisionsTest {
    @Test fun accessStateDrivesConnectedAndRequiredCopy() {
        assertEquals("Playing · Tap to adjust", FlowDecisions.statusText(true))
        assertEquals("Permission required · Tap to set up", FlowDecisions.statusText(false))
        assertTrue(FlowDecisions.resultLabel(true).contains("connected"))
        assertFalse(FlowDecisions.resultLabel(false).contains("connected"))
        assertEquals(FlowOverlay.None, FlowDecisions.overlayFor(EntryMode.LauncherConfig))
        assertEquals(FlowOverlay.None, FlowDecisions.overlayFor(EntryMode.AgentPin))
    }

    @Test fun mediaSetupStartsInAccessAndNormalStartsClear() {
        assertEquals(FlowOverlay.MediaAccess, FlowDecisions.overlayFor(EntryMode.MediaSetup))
        assertEquals(FlowOverlay.None, FlowDecisions.overlayFor(EntryMode.Normal))
    }
}
