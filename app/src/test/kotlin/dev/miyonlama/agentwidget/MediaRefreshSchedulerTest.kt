package dev.miyonlama.agentwidget

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test

class MediaRefreshSchedulerTest {
    private fun frame(title: String) = MediaFrame(MediaSnapshot("epoch", "session", MediaStatus.PLAYING, title = title))

    @Test fun recoveryCheckpointRejectsNewRequestsAndRemovalWithoutBlockingOtherWidgets() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val queue = MediaRefreshScheduler(scope, 1) { _, _, _, _ -> }
        try {
            val first = queue.checkpoint(101)
            queue.request(102, frame("Other"))
            assertTrue(first())
            queue.request(101, frame("Newer"))
            assertFalse(first())
            val second = queue.checkpoint(101)
            queue.remove(101)
            assertFalse(second())
            queue.request(101, frame("Replacement"))
            assertFalse(second())
        } finally { queue.close(); scope.cancel() }
    }

    @Test fun latestPendingReplacesIntermediateFrames() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val published = Channel<String>(Channel.UNLIMITED)
        val seen = mutableListOf<String>()
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        var active = 0
        val queue = MediaRefreshScheduler(scope, 1) { _, value, _, isCurrent ->
            active++
            assertEquals(1, active)
            seen.add(value.snapshot.title)
            if (value.snapshot.title == "A") { started.complete(Unit); release.await() }
            if (isCurrent()) published.send(value.snapshot.title)
            active--
        }
        try {
            queue.request(101, frame("A"))
            withTimeout(1_000) { started.await() }
            queue.request(101, frame("B"))
            queue.request(101, frame("C"))
            release.complete(Unit)
            assertEquals("C", withTimeout(1_000) { published.receive() })
            queue.awaitIdle(101)
            assertEquals(listOf("A", "C"), seen)
            assertTrue(published.tryReceive().isFailure)
        } finally { queue.close(); scope.cancel() }
    }

    @Test fun identicalMetadataDoesNotRerender() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        var renders = 0
        val queue = MediaRefreshScheduler(scope, 1) { _, _, _, _ -> renders++ }
        try {
            queue.request(101, frame("A")); queue.awaitIdle(101)
            queue.request(101, frame("A")); queue.awaitIdle(101)
            assertEquals(1, renders)
        } finally { queue.close(); scope.cancel() }
    }

    @Test fun manualRefreshForcesRender() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        var renders = 0
        val queue = MediaRefreshScheduler(scope, 1) { _, _, _, _ -> renders++ }
        try {
            queue.request(101, frame("A")); queue.awaitIdle(101)
            queue.request(101, frame("A"), true); queue.awaitIdle(101)
            assertEquals(2, renders)
        } finally { queue.close(); scope.cancel() }
    }

    @Test fun mediaOnlyUpdateDoesNotNotifyFileObservers() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val notifications = mutableListOf<Boolean>()
        val queue = MediaRefreshScheduler(scope, 1) { _, _, files, _ -> notifications.add(files) }
        try {
            queue.request(101, frame("A")); queue.awaitIdle(101)
            queue.request(101, frame("B")); queue.awaitIdle(101)
            assertEquals(listOf(false, false), notifications)
        } finally { queue.close(); scope.cancel() }
    }

    @Test fun mixedPendingRequestKeepsFilesChangedFlag() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val notifications = mutableListOf<Boolean>()
        val queue = MediaRefreshScheduler(scope, 1) { _, _, files, _ -> notifications.add(files) }
        try {
            queue.request(101, frame("A"), true)
            queue.request(101, frame("B"))
            queue.awaitIdle(101)
            queue.request(101, frame("C")); queue.awaitIdle(101)
            assertEquals(listOf(true, false), notifications)
        } finally { queue.close(); scope.cancel() }
    }

    @Test fun supersededManualRenderRetainsFileNotification() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val notifications = mutableListOf<Boolean>()
        val queue = MediaRefreshScheduler(scope, 1) { _, value, files, current ->
            if (value.snapshot.title == "A") { started.complete(Unit); release.await() }
            if (current()) notifications.add(files)
        }
        try {
            queue.request(101, frame("A"), true)
            withTimeout(1_000) { started.await() }
            queue.request(101, frame("B"))
            release.complete(Unit); queue.awaitIdle(101)
            assertEquals(listOf(true), notifications)
        } finally { queue.close(); scope.cancel() }
    }

    @Test fun removeInvalidatesInflightGeneration() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val started = CompletableDeferred<Unit>()
        val invalidated = Channel<Boolean>(Channel.UNLIMITED)
        val queue = MediaRefreshScheduler(scope, 1) { _, _, _, current ->
            started.complete(Unit)
            try { awaitCancellation() } finally { invalidated.trySend(current()) }
        }
        try {
            queue.request(101, frame("A"))
            withTimeout(1_000) { started.await() }
            queue.remove(101)
            assertFalse(withTimeout(1_000) { invalidated.receive() })
        } finally { queue.close(); scope.cancel() }
    }

    @Test fun slowWidgetDoesNotBlockAnotherId() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val started = CompletableDeferred<Unit>()
        val published = Channel<Int>(Channel.UNLIMITED)
        val queue = MediaRefreshScheduler(scope, 1) { id, _, _, current ->
            if (id == 101) { started.complete(Unit); awaitCancellation() }
            if (current()) published.send(id)
        }
        try {
            queue.request(101, frame("A"))
            withTimeout(1_000) { started.await() }
            queue.request(102, frame("B"))
            assertEquals(102, withTimeout(1_000) { published.receive() })
        } finally { queue.close(); scope.cancel() }
    }
}
