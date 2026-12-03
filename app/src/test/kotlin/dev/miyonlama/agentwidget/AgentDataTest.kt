package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AgentDataTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun merge_emptyData_returnsSingleKey() {
        assertEquals("{\"city\":\"Dhaka\"}", AgentData.merge(null, "city", "Dhaka"))
    }

    @Test
    fun merge_existingKeys_arePreserved() {
        assertEquals(
            "{\"a\":\"1\",\"b\":\"2\"}",
            AgentData.merge("{\"a\":\"1\"}", "b", "2")
        )
    }

    @Test
    fun merge_existingKey_isOverwritten() {
        assertEquals("{\"a\":\"9\"}", AgentData.merge("{\"a\":\"1\"}", "a", "9"))
    }

    @Test
    fun merge_corruptJson_fallsBackToNewObject() {
        assertEquals("{\"k\":\"v\"}", AgentData.merge("{ not json", "k", "v"))
    }

    @Test
    fun merge_escapesQuotesAndNewlines() {
        val json = AgentData.merge(null, "x", "a\"b\nc")
        assertEquals("a\"b\nc", JSONObject(json).getString("x"))
    }

    @Test
    fun script_wrapsDataForWebView() {
        val js = AgentData.script("{\"a\":1}")
        assertTrue(js.startsWith("window.agentData = "))
        assertTrue(js.contains("{\"a\":1}"))
    }

    @Test
    fun script_escapesClosingScriptTag() {
        val js = AgentData.script("{\"x\":\"</script>\"}")
        assertTrue(!js.contains("</script>"))
    }

    @Test
    fun script_keepsHtmlTokenizerSequencesInsideJsonStrings() {
        val title = "<!--<script></script><script>untrusted</script>"
        val js = AgentData.script(JSONObject().put("media.title", title).toString())
        assertTrue("Inline data must not contain HTML opening delimiters", '<' !in js)
        val restored = JSONObject(js.removePrefix("window.agentData = ").removeSuffix(";"))
        assertEquals(title, restored.getString("media.title"))
    }

    @Test
    fun readLayout_missingFile_returnsDefault() {
        assertEquals(WidgetConfig.defaultHtml(), WidgetConfig.readLayout(tempFolder.root))
    }

    @Test
    fun readData_missingFile_returnsEmptyObject() {
        assertEquals("{}", WidgetConfig.readData(tempFolder.root))
    }
}
