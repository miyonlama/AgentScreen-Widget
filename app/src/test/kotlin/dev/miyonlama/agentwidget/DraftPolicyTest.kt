package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DraftPolicyTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun dirtyDraftKeepsUnknownKeysAndRejectsSilentTemplateReplacement() {
        val base = Draft(
            temp.root,
            "<html/>",
            """{"city":"old","custom":"keep"}""",
            "Clock",
            "clock",
            true,
            false,
        )
        assertFalse(DraftPolicy.isDirty(base, emptyMap()))
        assertTrue(DraftPolicy.isDirty(base, mapOf("city" to "new")))
        val json = JSONObject(DraftPolicy.editedData(base, mapOf("city" to "new")))
        assertEquals("new", json.getString("city"))
        assertEquals("keep", json.getString("custom"))
        assertFalse(DraftPolicy.mayLoadTemplate(base.copy(dirty = true), "calendar"))
        assertTrue(DraftPolicy.mayLoadTemplate(base, "calendar"))
    }

    @Test fun unchangedAndReadOnlyValuesDoNotDirtyDraft() {
        val base = Draft(
            temp.root,
            "<html/>",
            """{"city":"old","media.title":"live"}""",
            "Clock",
            "clock",
            true,
            false,
        )
        assertFalse(DraftPolicy.isDirty(base, mapOf("city" to "old")))
        assertFalse(DraftPolicy.isDirty(base, mapOf("media.title" to "fake")))
    }
}
