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

@Test fun managedArtworkIsStrictAndInstanceScoped() {
        val media = File(tempFolder.root, "media").apply { mkdirs() }
        val filename = "a".repeat(64) + ".png"
        val file = File(media, filename).apply { writeBytes(byteArrayOf(1)) }
        val resolver = WidgetAssetResolver(assetsDir(), managedMediaDir = media)
        val url = "https://agentwidget.local/runtime/media/" + filename
        assertEquals(file.canonicalFile, resolver.resolve(url)?.file)
        assertEquals("image/png", resolver.resolve(url)?.mimeType)
        assertFalse(resolver.isBlocked(url))
        assertNull(WidgetAssetResolver(assetsDir()).resolve(url))
        assertNull(WidgetAssetResolver(assetsDir(), File(tempFolder.root, "other")).resolve(url))
        listOf("../secret.png", "%2e%2e/secret.png", "%2f" + filename, "a".repeat(64) + ".jpg",
            "A".repeat(64) + ".png", filename + "/more", filename + "?download=1").forEach {
            assertNull(it, resolver.resolve("https://agentwidget.local/runtime/media/" + it))
        }
        assertTrue(resolver.isBlocked("content://media/artwork"))
        assertTrue(resolver.isBlocked("https://example.com/cover.png"))
        File(assetsDir(), "photo.png").writeText("unchanged")
        assertEquals("unchanged", resolver.resolve("https://agentwidget.local/assets/photo.png")?.file?.readText())
    }

    @Test fun managedSymlinkCannotEscapeInstanceWhereLinksAreSupported() {
        val media = File(tempFolder.root, "media").apply { mkdirs() }
        val outside = File(tempFolder.root, "outside.png").apply { writeText("private") }
        val link = File(media, "b".repeat(64) + ".png")
        try {
            java.nio.file.Files.createSymbolicLink(link.toPath(), outside.toPath())
        } catch (e: Exception) {
            org.junit.Assume.assumeNoException("Host cannot create symbolic links", e)
        }
        assertNull(WidgetAssetResolver(assetsDir(), media).resolve("https://agentwidget.local/runtime/media/" + link.name))
    }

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
