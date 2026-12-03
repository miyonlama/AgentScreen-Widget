package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AgentPinsTest {
    @get:Rule val temp = TemporaryFolder()
    private fun bundle() = AgentBundle("<h1>New design</h1>", "{}")

    @Test fun pendingRequestNeverPretendsToBeInstalled() {
        val store = AgentPinStore(temp.root)
        val id = store.create(bundle())
        val state = store.status(id)
        assertEquals("pending", state.getString("status"))
        assertFalse(state.has("widgetId"))
        assertEquals("<h1>New design</h1>", AgentBundle.read(store.directory(id)).html)
    }

    @Test fun launchAndCompletionAreOneShotAndOnlyAcceptFreshInstalledIds() {
        val store = AgentPinStore(temp.root)
        val id = store.create(bundle())
        assertTrue(store.beginRequest(id, intArrayOf(46, 47, 48, 49)))
        assertFalse(store.beginRequest(id, intArrayOf(46, 47, 48, 49)))
        assertThrows(AgentFailure::class.java) { store.claim(id, 49, intArrayOf(46, 47, 48, 49, 51)) }
        assertThrows(AgentFailure::class.java) { store.claim(id, 99, intArrayOf(46, 47, 48, 49, 51)) }
        assertTrue(store.claim(id, 51, intArrayOf(46, 47, 48, 49, 51)))
        assertFalse(store.claim(id, 51, intArrayOf(46, 47, 48, 49, 51)))
        assertEquals("pending", store.status(id).getString("status"))
        store.complete(id, 51, JSONObject().put("revision", "accepted"))
        assertEquals("installed", store.status(id).getString("status"))
        assertEquals(51, store.status(id).getInt("widgetId"))
        assertEquals("accepted", store.status(id).getString("revision"))
    }

    @Test fun callbackCannotClaimARequestBeforeForegroundLaunch() {
        val store = AgentPinStore(temp.root)
        val id = store.create(bundle())
        assertThrows(AgentFailure::class.java) { store.claim(id, 51, intArrayOf(51)) }
    }

    @Test fun unsupportedAndFailedRequestsReportTheirActualState() {
        val store = AgentPinStore(temp.root)
        val unsupported = store.create(bundle())
        store.fail(unsupported, "unsupported", "Launcher does not support pinning")
        assertEquals("unsupported", store.status(unsupported).getString("status"))
        val failed = store.create(bundle())
        store.fail(failed, "render_failed", "Invalid geometry at actual size")
        assertEquals("failed", store.status(failed).getString("status"))
        assertEquals("render_failed", store.status(failed).getJSONObject("error").getString("code"))
    }

    @Test fun expiryBoundsStorageAndNeverReturnsAnOldWidgetId() {
        var now = 1_800_000L
        val store = AgentPinStore(temp.root) { now }
        val id = store.create(bundle())
        now += 1_800_001
        assertEquals("expired", store.status(id).getString("status"))
        assertFalse(store.directory(id).exists())
        repeat(8) { store.create(bundle()) }
        assertThrows(AgentFailure::class.java) { store.create(bundle()) }
    }

    @Test fun tokenCannotSelectAnArbitraryDirectory() {
        val store = AgentPinStore(temp.root)
        assertThrows(AgentFailure::class.java) { store.directory("../outside") }
    }
}
