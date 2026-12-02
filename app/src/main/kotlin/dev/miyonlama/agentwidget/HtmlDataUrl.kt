package dev.miyonlama.agentwidget

import java.util.Base64

object HtmlDataUrl {
    fun encode(html: String): String =
        "data:text/html;base64," +
            Base64.getEncoder().encodeToString(html.toByteArray(Charsets.UTF_8))
}
