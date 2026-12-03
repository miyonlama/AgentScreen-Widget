package dev.miyonlama.agentwidget

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetRefreshTest {
    @Test fun cancellationDoesNotBecomeFreshFailurePublication() {
        var failures = 0
        org.junit.Assert.assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            runBlocking {
                WidgetRefresh.each(intArrayOf(1), 1_000,
                    render = { throw kotlinx.coroutines.CancellationException("superseded") },
                    failure = { _, _ -> failures++; "incorrect failure" })
            }
        }
        assertEquals(0, failures)
    }

    @Test fun oneSlowIdDoesNotReplaceOtherResults() = runBlocking {
        val results = WidgetRefresh.each(
            ids = intArrayOf(1, 2, 3),
            timeoutMillis = 50L,
            render = { id ->
                if (id == 2) delay(500)
                "ok $id"
            },
            failure = { id, message -> "fail $id: $message" }
        )
        assertEquals(listOf("ok 1", "fail 2: Render timed out", "ok 3"), results)
    }

    @Test fun renderExceptionBecomesPerIdFailure() = runBlocking {
        val results = WidgetRefresh.each(
            ids = intArrayOf(1, 2),
            timeoutMillis = 1_000L,
            render = { id ->
                if (id == 1) error("bad file")
                "ok $id"
            },
            failure = { id, message -> "fail $id: $message" }
        )
        assertEquals(listOf("fail 1: bad file", "ok 2"), results)
    }
}
