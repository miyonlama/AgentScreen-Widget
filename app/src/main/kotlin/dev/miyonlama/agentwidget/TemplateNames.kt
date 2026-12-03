package dev.miyonlama.agentwidget

import java.util.Locale

object TemplateNames {
    fun label(directory: String): String = when (directory) {
        "media" -> "Live media"
        "spotify" -> "Spotify demo"
        else -> directory.replaceFirstChar { it.uppercase() }
    }
    fun directory(label: String): String = when (label) {
        "Live media" -> "media"
        "Spotify demo" -> "spotify"
        else -> label.lowercase(Locale.ROOT)
    }
}
