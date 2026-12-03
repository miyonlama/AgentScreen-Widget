package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MediaModelsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun onlyExactAuthoredStringEnablesMedia() {
        assertTrue(MediaFields.enabled("""{"agent.media.enabled":"true"}"""))
        listOf("""{"agent.media.enabled":true}""", """{"agent.media.enabled":"TRUE"}""",
            """{"agent.media.enabled":"false"}""", "{}", "not json").forEach {
            assertFalse(it, MediaFields.enabled(it))
        }
    }

    @Test fun playingWinsOverConnectingAndPreviousPausedInPlatformOrder() {
        val candidates = listOf(SessionCandidate("buffer", SessionKind.BUFFERING),
            SessionCandidate("paused", SessionKind.PAUSED), SessionCandidate("first", SessionKind.PLAYING),
            SessionCandidate("second", SessionKind.PLAYING))
        assertEquals("first", MediaSelection.choose(candidates, "paused"))
        assertEquals("buffer", MediaSelection.choose(candidates.take(2), "paused"))
        assertEquals("connect", MediaSelection.choose(listOf(SessionCandidate("connect", SessionKind.CONNECTING)), null))
    }

    @Test fun previousPausedSurvivesPriorityChangesUntilRemovedOrStopped() {
        val candidates = listOf(SessionCandidate("first", SessionKind.PAUSED), SessionCandidate("old", SessionKind.PAUSED))
        assertEquals("old", MediaSelection.choose(candidates, "old"))
        assertEquals("first", MediaSelection.choose(candidates.take(1), "old"))
        assertNull(MediaSelection.choose(listOf(SessionCandidate("old", SessionKind.STOPPED)), "old"))
        assertNull(MediaSelection.choose(listOf(SessionCandidate("other", SessionKind.OTHER)), null))
        assertNull(MediaSelection.choose(emptyList(), null))
    }

    @Test fun actionAllowlistRejectsOtherCommands() {
        val expected = mapOf("media.previous" to MediaAction.PREVIOUS, "media.play" to MediaAction.PLAY,
            "media.pause" to MediaAction.PAUSE, "media.next" to MediaAction.NEXT,
            "media.open" to MediaAction.OPEN, "media.setup" to MediaAction.SETUP)
        expected.forEach { (wire, action) -> assertEquals(wire, action.wire); assertEquals(action, MediaAction.fromWire(wire)) }
        listOf("shell.exec", "media.toggle", "MEDIA.PLAY", " media.play").forEach { assertNull(MediaAction.fromWire(it)) }
    }

    @Test fun effectiveFieldsOverrideRuntimeValuesWithoutWritingSavedBytesOrLeakingIdentity() {
        val authored = File(temp.root, "data.json").apply {
            writeText("""{ "agent.media.enabled":"true", "custom":"keep", "media.title":"saved", "media.extra":"authored" }""")
        }
        val before = authored.readBytes()
        val snapshot = MediaSnapshot("private-epoch", "private-session", MediaStatus.PLAYING,
            title = "<img onerror=bad>", artist = "Artist", app = "Player", packageName = "player.example",
            actions = setOf(MediaAction.PAUSE, MediaAction.PREVIOUS), canOpen = true)
        val result = MediaFields.effective(authored.readText(), snapshot, "https://agentwidget.local/runtime/media/cover.png")
        val values = JSONObject(result)
        val runtime = mapOf("media.status" to "playing", "media.title" to "<img onerror=bad>",
            "media.artist" to "Artist", "media.app" to "Player", "media.package" to "player.example",
            "media.artwork" to "https://agentwidget.local/runtime/media/cover.png", "media.canPlay" to "false",
            "media.canPause" to "true", "media.canPrevious" to "true", "media.canNext" to "false", "media.canOpen" to "true")
        runtime.forEach { (key, value) -> assertEquals(value, values.get(key)); assertTrue(values.get(key) is String) }
        assertEquals("keep", values.getString("custom"))
        assertEquals("authored", values.getString("media.extra"))
        assertFalse(result.contains("private-"))
        assertArrayEquals(before, authored.readBytes())
    }

    @Test fun nonOptedInInputIsReturnedByteForByte() {
        listOf("""{  "media.title":"static" }""", "broken").forEach {
            assertEquals(it, MediaFields.effective(it, MediaSnapshot("e", null, MediaStatus.EMPTY), ""))
        }
    }

    @Test fun allStatusesAndAbsentCapabilitiesHaveHonestStringFields() {
        val names = listOf("playing", "paused", "connecting", "permission_required", "empty", "unavailable")
        MediaStatus.entries.zip(names).forEach { (status, name) ->
            val json = JSONObject(MediaFields.effective("""{"agent.media.enabled":"true"}""", MediaSnapshot("e", null, status), ""))
            assertEquals(name, json.getString("media.status"))
            assertEquals("", json.getString("media.title"))
            assertEquals("false", json.getString("media.canOpen"))
            assertEquals("false", json.getString("media.canPlay"))
        }
    }
}
