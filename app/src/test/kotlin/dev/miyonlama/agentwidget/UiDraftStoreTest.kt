package dev.miyonlama.agentwidget

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UiDraftStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private fun source() = AgentBundle(
        "<html>Authored</html>", "{\"city\":\"old\",\"custom\":\"keep\"}",
        mapOf("photo.png" to byteArrayOf(1, 2, 3)), null)

    @Test fun recreatedStoreRestoresDraftAndExactInstanceRevision() {
        val source = source()
        val store = UiDraftStore(temp.root)
        val id = store.create(source, 46, source.revision(), null)
        store.edit(id, html = "<html>Unsaved</html>", dataJson = FriendlyFields.apply(source.dataJson, mapOf("city" to "new")))
        val restored = UiDraftStore(temp.root).load(id)
        assertEquals(46, restored.widgetId)
        assertEquals(source.revision(), restored.expectedRevision)
        assertEquals("<html>Unsaved</html>", restored.bundle.html)
        assertTrue(restored.bundle.dataJson.contains("keep"))
        assertNull(restored.bundle.name)
        assertArrayEquals(byteArrayOf(1, 2, 3), restored.bundle.assets.getValue("photo.png"))
        assertTrue(restored.dirty)
        assertEquals("<html>Authored</html>", source.html)
    }

    @Test fun editingBackToOriginalClearsDirtyAndSavedRevisionAdvances() {
        val store = UiDraftStore(temp.root)
        val source = source()
        val id = store.create(source, 47, source.revision(), null)
        assertFalse(store.load(id).dirty)
        store.edit(id, name = "Snow 雪", rename = true)
        assertTrue(store.load(id).dirty)
        store.edit(id, name = null, rename = true)
        assertFalse(store.load(id).dirty)
        store.edit(id, html = "<html>Saved</html>")
        val revision = store.load(id).bundle.revision()
        store.markSaved(id, revision)
        assertFalse(store.load(id).dirty)
        assertEquals(revision, store.load(id).expectedRevision)
    }

    @Test fun absentOrUnsafeRestoredReferencesFailClosed() {
        val store = UiDraftStore(temp.root)
        assertThrows(IllegalArgumentException::class.java) { store.load("../widgets/46") }
        assertThrows(IllegalStateException::class.java) { store.load("00000000-0000-0000-0000-000000000000") }
    }

    @Test fun replacementRetainsExactTargetAndLoadedRevisionWithoutChangingOldDraft() {
        val store = UiDraftStore(temp.root)
        val source = source()
        val id = store.create(source, 46, source.revision(), null)
        store.edit(id, html = "<html>Unsaved edit</html>")
        val replacement = AgentBundle("<html>Calendar</html>", "{\"month\":\"December\"}",
            mapOf("calendar.png" to byteArrayOf(9, 8)), "Calendar")
        val next = store.load(store.replace(id, replacement, "calendar"))
        assertEquals(46, next.widgetId)
        assertEquals(source.revision(), next.expectedRevision)
        assertEquals("calendar", next.templateDirectory)
        assertEquals(replacement.html, next.bundle.html)
        assertArrayEquals(byteArrayOf(9, 8), next.bundle.assets.getValue("calendar.png"))
        assertFalse(next.bundle.assets.containsKey("photo.png"))
        assertTrue(next.dirty)
        assertEquals("<html>Unsaved edit</html>", store.load(id).bundle.html)
    }
}
