package dev.miyonlama.agentwidget

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WidgetAssetResolverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun assetsDir(): File = File(tempFolder.root, "layout/assets").apply { mkdirs() }

    private fun resolver(): WidgetAssetResolver = WidgetAssetResolver(assetsDir())

    @Test
    fun resolve_png_returnsFileAndMimeType() {
        val assetsDir = assetsDir()
        val resolver = WidgetAssetResolver(assetsDir)
        val file = File(assetsDir, "photo.png").apply { writeBytes(byteArrayOf(1)) }

        val asset = resolver.resolve("https://agentwidget.local/assets/photo.png")

        assertEquals(file.canonicalFile, asset?.file)
        assertEquals("image/png", asset?.mimeType)
    }

    @Test
    fun resolve_woff2_returnsFontMimeType() {
        val resolver = resolver()
        File(assetsDir(), "display.woff2").writeBytes(byteArrayOf(1))

        val asset = resolver.resolve("https://agentwidget.local/assets/display.woff2")

        assertEquals("font/woff2", asset?.mimeType)
    }

    @Test
    fun resolve_encodedFilename_returnsAsset() {
        val assetsDir = assetsDir()
        val resolver = WidgetAssetResolver(assetsDir)
        val file = File(assetsDir, "photo one.webp").apply { writeBytes(byteArrayOf(1)) }

        val asset = resolver.resolve("https://agentwidget.local/assets/photo%20one.webp")

        assertEquals(file.canonicalFile, asset?.file)
    }

    @Test
    fun resolve_encodedTraversal_returnsNull() {
        val resolver = resolver()
        File(tempFolder.root, "secret.png").writeBytes(byteArrayOf(1))

        assertNull(
            resolver.resolve(
                "https://agentwidget.local/assets/%2e%2e/%2e%2e/%2e%2e/secret.png"
            )
        )
    }

    @Test
    fun resolve_missingOrUnsupportedAsset_returnsNull() {
        val assetsDir = assetsDir()
        val resolver = WidgetAssetResolver(assetsDir)
        File(assetsDir, "unsupported.svg").writeText("<svg/>")

        assertNull(resolver.resolve("https://agentwidget.local/assets/missing.png"))
        assertNull(resolver.resolve("https://agentwidget.local/assets/unsupported.svg"))
    }

    @Test
    fun resolve_externalHost_returnsNull() {
        val resolver = resolver()

        assertNull(resolver.resolve("https://example.com/assets/photo.png"))
    }

    @Test
    fun isBlocked_remoteRequest_returnsTrue() {
        val resolver = resolver()

        assertTrue(resolver.isBlocked("https://example.com/photo.png"))
        assertTrue(resolver.isBlocked("http://example.com/photo.png"))
        assertTrue(resolver.isBlocked("file:///data/data/private.txt"))
        assertTrue(resolver.isBlocked("content://provider/private.txt"))
        assertTrue(resolver.isBlocked("https://agentwidget.local/assets/missing.png"))
        assertTrue(resolver.isBlocked("https://agentwidget.local/assets/photo.svg"))
    }

    @Test
    fun isBlocked_localOrInlineRequest_returnsFalse() {
        val resolver = resolver()
        File(assetsDir(), "photo.png").writeBytes(byteArrayOf(1))

        assertFalse(resolver.isBlocked("https://agentwidget.local/assets/photo.png"))
        assertFalse(resolver.isBlocked("data:image/png;base64,AA=="))
        assertFalse(resolver.isBlocked("blob:https://agentwidget.local/id"))
    }
}
