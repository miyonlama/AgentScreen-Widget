package dev.miyonlama.agentwidget

import org.json.JSONObject

enum class MediaAction(val wire: String) {
    PREVIOUS("media.previous"), PLAY("media.play"), PAUSE("media.pause"), NEXT("media.next"),
    OPEN("media.open"), SETUP("media.setup");

    companion object {
        fun fromWire(value: String): MediaAction? = entries.firstOrNull { it.wire == value }
    }
}

enum class MediaStatus(val wire: String) {
    PLAYING("playing"), PAUSED("paused"), CONNECTING("connecting"),
    PERMISSION_REQUIRED("permission_required"), EMPTY("empty"), UNAVAILABLE("unavailable")
}

enum class SessionKind { PLAYING, PAUSED, BUFFERING, CONNECTING, STOPPED, OTHER }
data class SessionCandidate(val id: String, val kind: SessionKind)

object MediaSelection {
    fun choose(candidates: List<SessionCandidate>, previousId: String?): String? =
        candidates.firstOrNull { it.kind == SessionKind.PLAYING }?.id
            ?: candidates.firstOrNull { it.kind == SessionKind.BUFFERING || it.kind == SessionKind.CONNECTING }?.id
            ?: candidates.firstOrNull { it.id == previousId && it.kind == SessionKind.PAUSED }?.id
            ?: candidates.firstOrNull { it.kind == SessionKind.PAUSED }?.id
}

data class MediaSnapshot(
    val epoch: String,
    val sessionId: String?,
    val status: MediaStatus,
    val title: String = "",
    val artist: String = "",
    val app: String = "",
    val packageName: String = "",
    val artworkKey: String? = null,
    val actions: Set<MediaAction> = emptySet(),
    val canOpen: Boolean = false,
)

data class EncodedArtwork(val key: String, val png: ByteArray)
data class MediaFrame(val snapshot: MediaSnapshot, val artwork: EncodedArtwork? = null)

object MediaFields {
    fun enabled(authoredJson: String): Boolean = try {
        JSONObject(authoredJson).opt("agent.media.enabled") == "true"
    } catch (_: Exception) {
        false
    }

    fun effective(authoredJson: String, snapshot: MediaSnapshot, artworkUrl: String): String {
        if (!enabled(authoredJson)) return authoredJson
        return JSONObject(authoredJson).apply {
            put("media.status", snapshot.status.wire)
            put("media.title", snapshot.title)
            put("media.artist", snapshot.artist)
            put("media.app", snapshot.app)
            put("media.package", snapshot.packageName)
            put("media.artwork", artworkUrl)
            put("media.canPlay", (MediaAction.PLAY in snapshot.actions).toString())
            put("media.canPause", (MediaAction.PAUSE in snapshot.actions).toString())
            put("media.canPrevious", (MediaAction.PREVIOUS in snapshot.actions).toString())
            put("media.canNext", (MediaAction.NEXT in snapshot.actions).toString())
            put("media.canOpen", snapshot.canOpen.toString())
        }.toString()
    }
}
