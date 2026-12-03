package dev.miyonlama.agentwidget

class LruCache<T>(private val maxEntries: Int) {

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    private val values = object : LinkedHashMap<String, T>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>?): Boolean =
            size > maxEntries
    }

    fun get(key: String): T? = values[key]

    fun put(key: String, value: T) {
        values[key] = value
    }

    fun remove(key: String) {
        values.remove(key)
    }

    val size: Int
        get() = values.size
}
