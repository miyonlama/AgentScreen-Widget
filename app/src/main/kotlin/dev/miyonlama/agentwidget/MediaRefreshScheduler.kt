package dev.miyonlama.agentwidget

import kotlinx.coroutines.*

class MediaRefreshScheduler(
    private val scope: CoroutineScope,
    private val coalesceMillis: Long = 150,
    private val render: suspend (Int, MediaFrame, Boolean, () -> Boolean) -> Unit,
) {
    private class Lane {
        var generation = 0L
        var latest: MediaSnapshot? = null
        var pending: MediaFrame? = null
        var filesChanged = false
        var job: Job? = null
    }
    private val lock = Any()
    private val lanes = mutableMapOf<Int, Lane>()
    private var closed = false

    fun request(widgetId: Int, frame: MediaFrame, filesChanged: Boolean = false) {
        require(widgetId > 0)
        synchronized(lock) {
            if (closed) return
            val lane = lanes.getOrPut(widgetId) { Lane() }
            if (!filesChanged && lane.latest == frame.snapshot) return
            lane.latest = frame.snapshot
            lane.generation++
            lane.pending = frame
            lane.filesChanged = lane.filesChanged || filesChanged
            if (lane.job == null) {
                val job = scope.launch(start = CoroutineStart.LAZY) { drain(widgetId, lane) }
                lane.job = job
                job.start()
            }
        }
    }

    private suspend fun drain(id: Int, lane: Lane) {
        val worker = currentCoroutineContext()[Job]
        try {
            while (true) {
                delay(coalesceMillis.coerceAtLeast(0))
                val next = synchronized(lock) {
                    if (closed || lanes[id] !== lane) return
                    val frame = lane.pending ?: run { lane.job = null; return }
                    lane.pending = null
                    Triple(frame, lane.generation, lane.filesChanged)
                }
                val current = { synchronized(lock) { !closed && lanes[id] === lane && lane.generation == next.second } }
                try {
                    render(id, next.first, next.third, current)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* A failed widget must not stop other lanes or its latest pending render. */ }
                synchronized(lock) { if (current()) lane.filesChanged = false }
            }
        } finally {
            synchronized(lock) { if (lanes[id] === lane && lane.job === worker) lane.job = null }
        }
    }

    internal suspend fun awaitIdle(widgetId: Int) {
        synchronized(lock) { lanes[widgetId]?.job }?.join()
    }

    fun checkpoint(widgetId: Int): () -> Boolean = synchronized(lock) {
        require(widgetId > 0)
        val lane = lanes.getOrPut(widgetId) { Lane() }
        val generation = lane.generation
        val current = { synchronized(lock) { !closed && lanes[widgetId] === lane && lane.generation == generation } }
        current
    }

    fun remove(widgetId: Int) {
        synchronized(lock) { lanes.remove(widgetId)?.job?.cancel() }
    }

    fun close() {
        synchronized(lock) {
            closed = true
            lanes.values.forEach { it.job?.cancel() }
            lanes.clear()
        }
    }
}
