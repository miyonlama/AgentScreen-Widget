package dev.miyonlama.agentwidget

import org.junit.Assert.*
import org.junit.Test

class AgentPublicationSnapshotTest {
    @Test fun recoveryRejectsChangedContentFramePlayerAndRenderGeneration() {
        val media = MediaSnapshot("epoch", "player-A", MediaStatus.PLAYING)
        val captured = AgentPublicationSnapshot("original", 720 to 360, media)
        captured.requireCurrent(captured, true)
        for (changed in listOf(captured.copy(revision = "human edit"), captured.copy(frame = 328 to 388),
            captured.copy(media = media.copy(sessionId = "player-B")))) {
            assertEquals("conflict", assertThrows(AgentFailure::class.java) {
                captured.requireCurrent(changed, true)
            }.code)
        }
        assertEquals("conflict", assertThrows(AgentFailure::class.java) {
            captured.requireCurrent(captured, false)
        }.code)
    }
}
