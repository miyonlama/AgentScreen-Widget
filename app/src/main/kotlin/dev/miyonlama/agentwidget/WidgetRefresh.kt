package dev.miyonlama.agentwidget

import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

object WidgetRefresh {
    suspend fun <T> each(
        ids: IntArray,
        timeoutMillis: Long,
        render: suspend (Int) -> T,
        failure: (Int, String) -> T
    ): List<T> = coroutineScope {
        ids.map { id ->
            async {
                try {
                    withTimeoutOrNull(timeoutMillis) { render(id) }
                        ?: failure(id, "Render timed out")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure(id, e.message ?: "Render error")
                }
            }
        }.awaitAll()
    }
}
