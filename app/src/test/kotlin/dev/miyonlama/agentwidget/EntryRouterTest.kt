package dev.miyonlama.agentwidget

import dev.miyonlama.agentwidget.ui.AppDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryRouterTest {
    @Test fun firstRunBrowsesAndPopulatedRunOpensCollection() {
        assertEquals(AppDestination.Browse, EntryRouter.destination(EntryMode.Normal, intArrayOf(), null))
        assertEquals(AppDestination.MyWidgets, EntryRouter.destination(EntryMode.Normal, intArrayOf(41), null))
        assertEquals(AppDestination.Browse, EntryRouter.destination(EntryMode.LauncherConfig, intArrayOf(41), null))
        assertNull(EntryRouter.validSetupId(99, intArrayOf(41)))
        assertEquals(41, EntryRouter.validSetupId(41, intArrayOf(41)))
    }

    @Test fun mediaSetupKeepsTheRequestedValidId() {
        assertEquals(41, EntryRouter.validSetupId(41, intArrayOf(41, 42)))
        assertNull(EntryRouter.validSetupId(-1, intArrayOf(41)))
        assertNull(EntryRouter.validSetupId(0, intArrayOf(41)))
    }
}
