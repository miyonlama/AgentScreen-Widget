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

    @Test
    fun saveTemplateInstallsDataAndAssetsOnlyOnExplicitSave() {
        val packageAssets = object : TemplateAssets {
            override fun names() = listOf("Spotify demo")
            override fun read(name: String) = """<img src="assets/cover.png">"""
            override fun data(name: String) = """{"title":"Demo"}"""
            override fun copyAssets(name: String, destination: java.io.File) {
                destination.mkdirs()
                java.io.File(destination, "cover.png").writeBytes(byteArrayOf(1, 2, 3))
            }
        }
        val editor = EditorStore(tempFolder.root, packageAssets)
        val html = editor.templateHtml("Spotify demo")
        assertEquals(WidgetConfig.defaultHtml(), editor.load().html)
        assertEquals("{}", editor.load().dataJson)
        editor.saveTemplate("Spotify demo", html)
        assertEquals("""{"title":"Demo"}""", editor.load().dataJson)
        assertEquals("""<img src="assets/cover.png">""", editor.load().html)
        assertTrue(java.io.File(WidgetConfig.assetsDir(tempFolder.root), "cover.png").exists())
    }
}
