package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

class AgentRequestsTest {
    @get:Rule val temp = TemporaryFolder()
    private fun id() = UUID.randomUUID().toString()
    private fun request(operation: String = "list", parameters: JSONObject = JSONObject()) =
        JSONObject().put("version", 1).put("operation", operation).put("parameters", parameters)
    private fun upload(store: AgentRequestStore, id: String, value: JSONObject = request()) =
        store.upload(id, ByteArrayInputStream(value.toString().toByteArray(Charsets.UTF_8)))

    @Test fun rejectsInvalidVersionsOperationsAndUnknownParameters() {
        for (value in listOf(request().put("version", 2), request("invented"),
            request().put("extra", true), request("list", JSONObject().put("widgetId", 49)))) {
            assertThrows(AgentFailure::class.java) { AgentProtocol.parse(value) }
        }
        assertEquals("list", AgentProtocol.parse(request()).operation)
    }

    @Test fun applyRequiresAValidRevisionAndIntegerWidgetId() {
        val parameters = JSONObject().put("widgetId", 49).put("bundle", JSONObject())
        assertEquals("invalid_request", assertThrows(AgentFailure::class.java) {
            AgentProtocol.parse(request("apply", parameters))
        }.code)
        parameters.put("expectedRevision", "a".repeat(64))
        assertEquals(49, AgentProtocol.parse(request("apply", parameters)).parameters.getInt("widgetId"))
        for (invalid in listOf(0, -1, 49.5, "49")) {
            assertThrows(AgentFailure::class.java) { AgentProtocol.parse(request("apply", parameters.put("widgetId", invalid))) }
        }
    }

    @Test fun previewAndExportValidateTheirBoundaries() {
        val preview = JSONObject().put("bundle", JSONObject()).put("width", 720).put("height", 360)
        AgentProtocol.parse(request("preview", preview))
        for (invalid in listOf(0, 63, 2049, 720.5)) {
            assertThrows(AgentFailure::class.java) { AgentProtocol.parse(request("preview", preview.put("width", invalid))) }
        }
        assertThrows(AgentFailure::class.java) { AgentProtocol.parse(request("export")) }
        assertThrows(AgentFailure::class.java) { AgentProtocol.parse(request("export", JSONObject().put("widgetId", 49).put("template", "Clock"))) }
        AgentProtocol.parse(request("export", JSONObject().put("template", "Clock")))
    }

    @Test fun repeatedResponseReadDoesNotRepeatTheMutation() {
        val store = AgentRequestStore(temp.root)
        val requestId = id()
        upload(store, requestId)
        val sideEffect = File(temp.root.parentFile, temp.root.name + "-effect")
        try {
            val first = store.response(requestId) {
                sideEffect.writeText("once")
                JSONObject().put("revision", "accepted")
            }.readText()
            val second = store.response(requestId) { sideEffect.writeText("twice"); JSONObject() }.readText()
            assertEquals(first, second)
            assertEquals("once", sideEffect.readText())
            assertTrue(JSONObject(first).getBoolean("ok"))
            assertEquals(requestId, JSONObject(first).getString("requestId"))
        } finally { sideEffect.delete() }
    }

    @Test fun cachedReceiptsBypassRecoveryAndNewRecoveryFailuresAreStructured() {
        val store = AgentRequestStore(temp.root)
        val cached = id()
        upload(store, cached)
        val first = store.response(cached) { JSONObject().put("receipt", "kept") }.readText()
        val second = store.response(cached, { error("Recovery must not block a cached receipt") }) {
            error("Cached operation must not run twice")
        }.readText()
        assertEquals(first, second)
        val fresh = id()
        upload(store, fresh)
        val response = JSONObject(store.response(fresh, { throw AgentFailure("recovery_failed", "Cannot publish old files") }) {
            error("Failed preparation reached operation")
        }.readText())
        assertFalse(response.getBoolean("ok"))
        assertEquals("recovery_failed", response.getJSONObject("error").getString("code"))
    }

    @Test fun onlySelectedInstanceExportRetriesPublicationRecovery() {
        assertEquals(49, AgentProtocol.parse(request("export", JSONObject().put("widgetId", 49))).recoveryWidgetId())
        assertNull(AgentProtocol.parse(request("export", JSONObject().put("template", "Clock"))).recoveryWidgetId())
        for (operation in listOf("capabilities", "list", "preview", "apply", "pin", "pin_status")) {
            assertNull(AgentCommand(operation, JSONObject().put("widgetId", 49)).recoveryWidgetId())
        }
    }

    @Test fun startedRequestWithoutResultIsNeverExecutedAgain() {
        val store = AgentRequestStore(temp.root)
        val requestId = id()
        upload(store, requestId)
        File(temp.root, "$requestId/started").writeText("started before process death")
        val response = JSONObject(store.response(requestId) { fail("Uncertain request executed twice"); JSONObject() }.readText())
        assertFalse(response.getBoolean("ok"))
        assertEquals("outcome_unknown", response.getJSONObject("error").getString("code"))
    }

    @Test fun duplicateOrUnsafeRequestIdsCannotOverwriteARequest() {
        val store = AgentRequestStore(temp.root)
        val requestId = id()
        upload(store, requestId)
        assertThrows(AgentFailure::class.java) { upload(store, requestId, request("capabilities")) }
        assertThrows(AgentFailure::class.java) { upload(store, "../outside") }
        val response = JSONObject(store.response(requestId) { value -> JSONObject().put("operation", value.getString("operation")) }.readText())
        assertEquals("list", response.getJSONObject("result").getString("operation"))
    }

    @Test fun malformedAndOversizedUploadsNeverReachTheHandler() {
        val store = AgentRequestStore(temp.root)
        val requestId = id()
        store.upload(requestId, ByteArrayInputStream("not JSON".toByteArray()))
        val response = JSONObject(store.response(requestId) { fail("Malformed JSON dispatched"); JSONObject() }.readText())
        assertEquals("invalid_request", response.getJSONObject("error").getString("code"))
        assertThrows(AgentFailure::class.java) { store.upload(id(), ByteArrayInputStream(ByteArray(33_554_433))) }
    }

    @Test fun abandonedRequestsExpireAndCapacityIsBounded() {
        var clock = 1_800_000L
        val store = AgentRequestStore(temp.root) { clock }
        val expired = id()
        upload(store, expired)
        clock += 1_800_001
        upload(store, id())
        assertFalse(File(temp.root, expired).exists())
        repeat(31) { upload(store, id()) }
        assertThrows(AgentFailure::class.java) { upload(store, id()) }
    }

    @Test fun explicitCleanupRemovesRequestAndCachedResult() {
        val store = AgentRequestStore(temp.root)
        val requestId = id()
        upload(store, requestId)
        store.response(requestId) { JSONObject() }
        assertTrue(store.delete(requestId))
        assertFalse(File(temp.root, requestId).exists())
    }
}
