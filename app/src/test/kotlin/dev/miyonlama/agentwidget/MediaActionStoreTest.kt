package dev.miyonlama.agentwidget

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MediaActionStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val revision = "00000000-0000-0000-0000-000000000001"
    private val second = "00000000-0000-0000-0000-000000000002"
    private val third = "00000000-0000-0000-0000-000000000003"
    private fun authority() = ActionAuthority(101, revision, "epoch-a", "session-a", mapOf(0 to MediaAction.PAUSE))
    private fun snapshot() = MediaSnapshot("epoch-a", "session-a", MediaStatus.PLAYING, packageName = "same.player", actions = setOf(MediaAction.PAUSE))

    @Test fun stagedGenerationNeverReplacesActiveUntilSuccessfulPublication() {
        val store = MediaActionStore(temp.root)
        store.stage(authority())
        assertNull(store.current(101))
        store.activate(101, revision)
        store.stage(authority().copy(revision = second))
        assertEquals(authority(), MediaActionStore(temp.root).current(101))
        store.stage(authority().copy(revision = third))
        assertEquals(3, File(temp.root, "101").listFiles()!!.size)
        assertFalse(File(temp.root, "101/$second.json").exists())
        store.activate(101, third)
        assertEquals(third, store.current(101)?.revision)
        assertThrows(IllegalArgumentException::class.java) { store.activate(101, second) }
        assertEquals(third, store.current(101)?.revision)
    }
    @Test fun activePointersFailClosedAndInvalidationIsInstanceScoped() {
        val store = MediaActionStore(temp.root)
        store.stage(authority()); store.activate(101, revision)
        store.stage(authority().copy(widgetId = 102)); store.activate(102, revision)
        File(temp.root, "101/active.json").writeText("broken")
        assertNull(store.current(101))
        store.invalidate(101)
        assertNull(store.current(101))
        assertEquals(102, store.current(102)?.widgetId)
    }
    @Test fun immutableUriDistinguishesWidgetRevisionAndRegion() {
        val request = ActionRequest(101, revision, 0)
        assertEquals("agentwidget://media/101/$revision/0", request.uri())
        assertEquals(request, ActionRequest.parse(request.uri()))
        assertNotEquals(request.uri(), request.copy(widgetId = 102).uri())
        assertNotEquals(request.uri(), request.copy(regionId = 1).uri())
        assertNotEquals(request.uri(), request.copy(revision = second).uri())
        listOf("agentwidget://media/0/$revision/0", "agentwidget://media/101/../0", "agentwidget://media/101/1-1-1-1-1/0",
            request.uri() + "?extra=1", request.uri() + "#fragment", request.uri().replace("/101/", "/0101/"),
            request.uri().replace("/0", "/8"), request.uri().replace("agentwidget:", "https:")).forEach { assertNull(it, ActionRequest.parse(it)) }
    }
    @Test fun validTransportIsAuthorizedOnlyForPublishedCurrentIdentityAndCapabilities() {
        val request = ActionRequest(101, revision, 0)
        assertEquals(MediaAction.PAUSE, MediaActionPolicy.authorize(request, authority(), setOf(101), true, snapshot()))
        assertNull(MediaActionPolicy.authorize(request, null, setOf(101), true, snapshot()))
        assertNull(MediaActionPolicy.authorize(request, authority(), emptySet(), true, snapshot()))
        assertNull(MediaActionPolicy.authorize(request, authority(), setOf(101), false, snapshot()))
        listOf(request.copy(widgetId = 102), request.copy(regionId = 1), request.copy(revision = second)).forEach {
            assertNull(MediaActionPolicy.authorize(it, authority(), setOf(101,102), true, snapshot()))
        }
        listOf(snapshot().copy(epoch = "restarted-process"), snapshot().copy(sessionId = "same-package-new-token"),
            snapshot().copy(sessionId = null), snapshot().copy(actions = emptySet()),
            snapshot().copy(status = MediaStatus.PERMISSION_REQUIRED), snapshot().copy(status = MediaStatus.CONNECTING),
            snapshot().copy(status = MediaStatus.UNAVAILABLE), snapshot().copy(status = MediaStatus.EMPTY)).forEach {
            assertNull(MediaActionPolicy.authorize(request, authority(), setOf(101), true, it))
        }
    }
    @Test fun activityActionsCannotBeReplayedThroughTransportReceiver() {
        for (action in listOf(MediaAction.OPEN, MediaAction.SETUP)) {
            assertNull(MediaActionPolicy.authorize(ActionRequest(101, revision, 0), authority().copy(regions = mapOf(0 to action)),
                setOf(101), true, snapshot().copy(actions = setOf(action), canOpen = true)))
        }
    }
    @Test fun invalidRecordsCannotEscapePrivateAuthorityRoot() {
        val store = MediaActionStore(temp.root)
        listOf(authority().copy(widgetId = -1), authority().copy(revision = "../escape"),
            authority().copy(regions = mapOf(8 to MediaAction.PAUSE))).forEach {
            assertThrows(IllegalArgumentException::class.java) { store.stage(it) }
        }
        assertTrue(temp.root.list()!!.isEmpty())
    }
}
