package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EditorStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val assets = object : TemplateAssets {
        override fun names(): List<String> = listOf("Clock")
        override fun read(name: String): String = "<h1>clock</h1>"
    }

    private fun store() = EditorStore(tempFolder.root, assets)

    @Test
    fun load_missingFiles_returnsDefaults() {
        val state = store().load()
        assertEquals(WidgetConfig.defaultHtml(), state.html)
        assertEquals("{}", state.dataJson)
        assertTrue(state.isDefault)
    }

    @Test
    fun load_existingFiles_returnsFileContents() {
        val editor = store()
        editor.saveHtml("<h1>x</h1>")
        editor.saveData("{\"a\":\"1\"}")
        val state = editor.load()
        assertEquals("<h1>x</h1>", state.html)
        assertEquals("{\"a\":\"1\"}", state.dataJson)
        assertFalse(state.isDefault)
    }

    @Test
    fun selectTemplate_doesNotWriteLiveFile() {
        val editor = store()
        assertEquals(listOf("Clock"), editor.templateNames())
        assertEquals("<h1>clock</h1>", editor.templateHtml("Clock"))
        assertEquals(WidgetConfig.defaultHtml(), WidgetConfig.readLayout(tempFolder.root))
    }

    @Test
    fun saveHtml_writesAtomicFile() {
        store().saveHtml("<h1>z</h1>")
        assertEquals("<h1>z</h1>", WidgetConfig.readLayout(tempFolder.root))
        val dir = WidgetConfig.layoutDir(tempFolder.root)
        assertEquals(0, dir.listFiles()?.count { it.name.endsWith(".tmp") } ?: 0)
    }
}
