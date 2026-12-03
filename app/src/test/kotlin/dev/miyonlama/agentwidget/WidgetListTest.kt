package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WidgetListTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun duplicateNamesStayDistinctAndBrokenInstanceRemainsVisible() {
        val a = WidgetInstances.ensure(temp.root, 41)
        val b = WidgetInstances.ensure(temp.root, 42)
        File(a, "name.txt").writeText("Clock")
        File(b, "name.txt").writeText("Clock")
        WidgetConfig.lastError(b).writeText("render failed")
        val items = WidgetList.items(intArrayOf(41, 42), temp.root)
        assertEquals(listOf(41, 42), items.map { it.id })
        assertEquals(listOf("Clock", "Clock"), items.map { it.label })
        assertFalse(items[0].broken)
        assertTrue(items[1].broken)
    }

    @Test fun ignoresInvalidIds() {
        assertEquals(emptyList<Int>(), WidgetList.items(intArrayOf(0, -1), temp.root).map { it.id })
    }
}
