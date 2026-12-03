package dev.miyonlama.agentwidget

import java.io.File
import java.net.URI

data class WidgetAsset(val file: File, val mimeType: String)

class WidgetAssetResolver(assetsDir: File, managedMediaDir: File? = null) {
    private val root = assetsDir.canonicalFile
    private val mediaRoot = managedMediaDir?.canonicalFile

    fun resolve(url: String): WidgetAsset? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            !uri.host.equals(ASSET_HOST, ignoreCase = true) ||
            uri.port != -1 || uri.rawUserInfo != null
        ) return null
        val path = uri.path ?: return null
        if (path.startsWith("/runtime/media/")) {
            val directory = mediaRoot ?: return null
            if (uri.rawQuery != null || uri.rawFragment != null) return null
            val filename = uri.rawPath.removePrefix("/runtime/media/")
            if (!filename.matches(Regex("[0-9a-f]{64}\\.png"))) return null
            val candidate = File(directory, filename)
            val file = candidate.canonicalFile
            if (file.parentFile != directory || java.nio.file.Files.isSymbolicLink(candidate.toPath()) || !file.isFile) return null
            return WidgetAsset(file, "image/png")
        }
        if (!path.startsWith(ASSET_PREFIX)) return null

        val relativePath = path.removePrefix(ASSET_PREFIX)
        if (relativePath.isBlank()) return null

        val file = File(root, relativePath).canonicalFile
        if (!file.toPath().startsWith(root.toPath()) || !file.isFile) return null
        val mimeType = mimeType(file.extension) ?: return null
        return WidgetAsset(file, mimeType)
    }

    fun isBlocked(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return true
        return when (uri.scheme?.lowercase()) {
            "data", "blob" -> false
            "https" -> resolve(url) == null
            else -> true
        }
    }

    private fun mimeType(extension: String): String? = when (extension.lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        else -> null
    }

    private companion object {
        const val ASSET_HOST = "agentwidget.local"
        const val ASSET_PREFIX = "/assets/"
    }
}
