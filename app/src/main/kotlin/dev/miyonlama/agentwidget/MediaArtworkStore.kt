package dev.miyonlama.agentwidget

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

class ArtworkLease internal constructor(val key: String, private val release: () -> Unit) : AutoCloseable {
    val url: String get() = "https://agentwidget.local/runtime/media/$key.png"
    private var closed = false
    @Synchronized override fun close() {
        if (!closed) { closed = true; release() }
    }
}

object MediaArtworkStore {
    private val managedName = Regex("[0-9a-f]{64}\\.png")
    private data class References(var published: String? = null, val leases: MutableMap<String, Int> = mutableMapOf())
    private val references = mutableMapOf<String, References>()

    fun encode(bitmap: Bitmap): EncodedArtwork {
        require(!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) { "Invalid session artwork" }
        val ratio = minOf(1.0, 512.0 / max(bitmap.width, bitmap.height))
        val scaled = if (ratio < 1) Bitmap.createScaledBitmap(bitmap,
            max(1, (bitmap.width * ratio).roundToInt()), max(1, (bitmap.height * ratio).roundToInt()), true) else bitmap
        try {
            val bytes = ByteArrayOutputStream().use { output ->
                check(scaled.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Cannot encode session artwork" }
                output.toByteArray()
            }
            return EncodedArtwork(hash(bytes), bytes)
        } finally { if (scaled !== bitmap) scaled.recycle() }
    }

    @Synchronized fun acquire(directory: File, artwork: EncodedArtwork): ArtworkLease {
        require(artwork.key.matches(Regex("[0-9a-f]{64}")) && artwork.key == hash(artwork.png)) { "Invalid artwork key" }
        require(artwork.png.isNotEmpty() && artwork.png.size <= 4 * 1024 * 1024) { "Artwork exceeds cache limit" }
        val root = directory.canonicalFile
        check(root.isDirectory || root.mkdirs()) { "Cannot create artwork cache" }
        val target = File(root, artwork.key + ".png")
        require(target.canonicalFile.parentFile == root && !Files.isSymbolicLink(target.toPath())) { "Artwork path escapes instance" }
        if (!target.isFile || !target.readBytes().contentEquals(artwork.png)) {
            val temporary = File(root, ".media-" + UUID.randomUUID() + ".tmp")
            try {
                temporary.outputStream().use { it.write(artwork.png) }
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally { temporary.delete() }
        }
        val refs = references.getOrPut(root.path) { References() }
        refs.leases[artwork.key] = (refs.leases[artwork.key] ?: 0) + 1
        clean(root, refs)
        return ArtworkLease(artwork.key) { release(root, artwork.key) }
    }

    @Synchronized fun markPublished(directory: File, key: String?) {
        require(key == null || key.matches(Regex("[0-9a-f]{64}"))) { "Invalid artwork key" }
        val root = directory.canonicalFile
        val refs = references.getOrPut(root.path) { References() }
        refs.published = key
        clean(root, refs)
    }

    @Synchronized fun clear(directory: File) {
        val root = directory.canonicalFile
        references.remove(root.path)
        root.listFiles()?.filter { it.name.matches(managedName) }?.forEach { it.delete() }
    }

    @Synchronized private fun release(root: File, key: String) {
        val refs = references[root.path] ?: return
        val count = (refs.leases[key] ?: 0) - 1
        if (count <= 0) refs.leases.remove(key) else refs.leases[key] = count
        clean(root, refs)
    }

    private fun clean(root: File, refs: References) {
        root.listFiles()?.filter { it.name.matches(managedName) }?.forEach {
            val key = it.name.removeSuffix(".png")
            if (key != refs.published && key !in refs.leases) it.delete()
        }
        if (refs.published == null && refs.leases.isEmpty()) references.remove(root.path)
    }

    private fun hash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
}
