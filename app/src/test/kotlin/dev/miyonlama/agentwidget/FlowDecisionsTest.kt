package dev.miyonlama.agentwidget

import org.junit.Assert.*
import org.junit.Test

import dev.miyonlama.agentwidget.EntryRouter
import dev.miyonlama.agentwidget.ui.AppDestination
import dev.miyonlama.agentwidget.EntryMode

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

    @Test fun pinCompletionPreservesChangedOrUnrelatedDraftAndConfiguration() {
        assertTrue(FlowDecisions.mayFinishPin(null, "draft-a", "submitted", "draft-a", "submitted"))
        assertTrue(FlowDecisions.mayFinishPin(null, null, null, "draft-a", "submitted"))
        assertFalse(FlowDecisions.mayFinishPin(null, "draft-a", "edited", "draft-a", "submitted"))
        assertFalse(FlowDecisions.mayFinishPin(null, "draft-b", "submitted", "draft-a", "submitted"))
        assertFalse(FlowDecisions.mayFinishPin(46, null, null, "draft-a", "submitted"))
        assertFalse(FlowDecisions.mayFinishPin(null, "draft-a", "submitted", null, null))
    }

    @Test fun runtimeConflictAllowsRetryButAuthoredChangesRequireReload() {
        assertFalse(FlowDecisions.saveConflictRequiresReload("saved", "saved"))
        assertTrue(FlowDecisions.saveConflictRequiresReload("saved", "agent-edit"))
        assertTrue(FlowDecisions.saveConflictRequiresReload("saved", null))
    }

    @Test fun busyOperationsAlwaysInterceptSystemBack() {
        assertTrue(FlowDecisions.interceptBack(editorOpen = true, busy = true))
        assertTrue(FlowDecisions.interceptBack(editorOpen = false, busy = true))
        assertTrue(FlowDecisions.interceptBack(editorOpen = true, busy = false))
        assertFalse(FlowDecisions.interceptBack(editorOpen = false, busy = false))
    }
}
