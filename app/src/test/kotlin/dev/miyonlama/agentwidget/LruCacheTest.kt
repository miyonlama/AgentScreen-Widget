package dev.miyonlama.agentwidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LruCacheTest {
    @Test fun evictsLeastRecentlyUsedAndKeepsBound() {
        val cache = LruCache<String>(2)
        cache.put("a", "A")
        cache.put("b", "B")
        assertEquals("A", cache.get("a"))
        cache.put("c", "C")
        assertNull(cache.get("b"))
        assertEquals("A", cache.get("a"))
        assertEquals(2, cache.size)
    }

    @Test fun removeDropsOnlyRequestedEntry() {
        val cache = LruCache<String>(2)
        cache.put("a", "A")
        cache.put("b", "B")
        cache.remove("a")
        assertNull(cache.get("a"))
        assertEquals("B", cache.get("b"))
        assertEquals(1, cache.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun requiresPositiveCapacity() {
        LruCache<String>(0)
    }
}
