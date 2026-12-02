package dev.miyonlama.agentwidget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorGuardsTest {
    @Test fun oldEditorAndPreviewTokensAreRejected() {
        val guards = EditorGuards()
        val firstEditor = guards.newEditor()
        val firstPreview = guards.newPreview()
        val secondEditor = guards.newEditor()
        val secondPreview = guards.newPreview()
        assertFalse(guards.editorValid(firstEditor))
        assertTrue(guards.editorValid(secondEditor))
        assertFalse(guards.previewValid(firstPreview))
        assertTrue(guards.previewValid(secondPreview))
        guards.invalidateEditor()
        assertFalse(guards.editorValid(secondEditor))
        assertTrue(guards.previewValid(secondPreview))
    }
}
