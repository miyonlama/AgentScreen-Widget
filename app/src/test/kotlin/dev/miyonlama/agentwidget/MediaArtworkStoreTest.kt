package dev.miyonlama.agentwidget

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class MediaArtworkStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private fun art(value: String): EncodedArtwork {
        val bytes = value.toByteArray()
        return EncodedArtwork(MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }, bytes)
    }
    @Test fun acquirePublishesCompleteContentAndRepairsCorruptCacheAtomically() {
        val image = art("png fixture")
        val lease = MediaArtworkStore.acquire(temp.root, image)
        val file = File(temp.root, image.key + ".png")
        assertArrayEquals(image.png, file.readBytes())
        assertEquals("https://agentwidget.local/runtime/media/" + image.key + ".png", lease.url)
        file.writeText("corrupt")
        MediaArtworkStore.acquire(temp.root, image).close()
        assertArrayEquals(image.png, file.readBytes())
        assertEquals(listOf(image.key + ".png"), temp.root.list()!!.toList())
        lease.close()
        assertFalse(file.exists())
    }
    @Test fun currentAndInflightArtworkSurviveUntilBothReferencesEnd() {
        val first = art("first")
        val second = art("second")
        val one = MediaArtworkStore.acquire(temp.root, first)
        MediaArtworkStore.markPublished(temp.root, first.key)
        one.close()
        val two = MediaArtworkStore.acquire(temp.root, second)
        val duplicate = MediaArtworkStore.acquire(temp.root, second)
        assertTrue(File(temp.root, first.key + ".png").exists())
        MediaArtworkStore.markPublished(temp.root, second.key)
        assertFalse(File(temp.root, first.key + ".png").exists())
        two.close()
        two.close()
        MediaArtworkStore.markPublished(temp.root, null)
        assertTrue(File(temp.root, second.key + ".png").exists())
        duplicate.close()
        assertFalse(File(temp.root, second.key + ".png").exists())
    }
    @Test fun cleanupPreservesAuthoredFilesAndOtherInstances() {
        val authored = File(temp.root, "keep.png").apply { writeText("authored") }
        val other = File(temp.root, "other").apply { mkdirs() }
        val otherLease = MediaArtworkStore.acquire(other, art("other"))
        val lease = MediaArtworkStore.acquire(temp.root, art("local"))
        MediaArtworkStore.markPublished(temp.root, lease.key)
        lease.close()
        MediaArtworkStore.clear(temp.root)
        assertEquals("authored", authored.readText())
        assertTrue(File(other, otherLease.key + ".png").exists())
        assertFalse(File(temp.root, lease.key + ".png").exists())
        otherLease.close()
    }
    @Test fun cacheRejectsTraversalAndMismatchedHashesBeforeWriting() {
        listOf("../escape", "A".repeat(64), "a".repeat(64)).forEach { key ->
            assertThrows(IllegalArgumentException::class.java) {
                MediaArtworkStore.acquire(temp.root, EncodedArtwork(key, byteArrayOf(1)))
            }
        }
        assertTrue(temp.root.list()!!.isEmpty())
    }
}
