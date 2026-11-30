package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WidgetConfigTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writeData_atomic_replacesFileWithFullJson() {
        val filesDir = tempFolder.root
        val first = "{\"a\":\"1\"}"
        val second = "{\"a\":\"1\",\"b\":\"2\"}"
        WidgetConfig.writeData(filesDir, first)
        WidgetConfig.writeData(filesDir, second)
        assertEquals(second, WidgetConfig.readData(filesDir))
    }

    @Test
    fun writeData_noTempFileLeftBehind() {
        WidgetConfig.writeData(tempFolder.root, "{\"a\":\"1\"}")
        val dir = WidgetConfig.layoutDir(tempFolder.root)
        assertEquals(1, dir.listFiles()?.count { it.name == "data.json" } ?: 0)
        assertTrue((dir.listFiles()?.count { it.name.endsWith(".tmp") } ?: 0) == 0)
    }
}
