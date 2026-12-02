package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class HtmlDataUrlTest {

    @Test
    fun encode_producesBase64DataUrl() {
        val url = HtmlDataUrl.encode("<h1>hi</h1>")
        assertTrue(url.startsWith("data:text/html;base64,"))
        val html = String(
            Base64.getDecoder().decode(url.removePrefix("data:text/html;base64,")),
            Charsets.UTF_8
        )
        assertEquals("<h1>hi</h1>", html)
    }

    @Test
    fun encode_unicodeSurvivesRoundTrip() {
        val original = "<html><body>COOH</body></html>"
        val url = HtmlDataUrl.encode(original)
        val decoded = String(
            Base64.getDecoder().decode(url.removePrefix("data:text/html;base64,")),
            Charsets.UTF_8
        )
        assertEquals(original, decoded)
    }
}
