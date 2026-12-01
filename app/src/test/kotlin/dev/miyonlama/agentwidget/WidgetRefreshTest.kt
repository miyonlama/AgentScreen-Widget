package dev.miyonlama.agentwidget

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetRefreshTest {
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
