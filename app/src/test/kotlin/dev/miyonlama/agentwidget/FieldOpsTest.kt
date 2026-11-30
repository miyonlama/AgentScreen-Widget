package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FieldOpsTest {

    @Test
    fun set_newKey_isAdded() {
        val result = JSONObject(FieldOps.set("{}", "city", "Dhaka"))
        assertEquals("Dhaka", result.getString("city"))
    }

    @Test
    fun set_existingKey_isOverwritten() {
        val result = JSONObject(FieldOps.set("{\"city\":\"Old\"}", "city", "Dhaka"))
        assertEquals("Dhaka", result.getString("city"))
    }

    @Test
    fun remove_key_isGone() {
        val result = JSONObject(FieldOps.remove("{\"a\":\"1\",\"b\":\"2\"}", "a"))
        assertFalse(result.has("a"))
        assertEquals("2", result.getString("b"))
    }

    @Test
    fun keys_returnsSortedNames() {
        assertEquals(listOf("a", "b"), FieldOps.keys("{\"b\":\"2\",\"a\":\"1\"}"))
    }
}
