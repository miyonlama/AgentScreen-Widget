package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogTest {
    @Test fun orderAndTagsMatchSpec() {
        val list = Catalog.entries()
        assertEquals(listOf("clock", "calendar", "media", "prayer", "spotify"), list.map { it.directory })
        assertEquals(
            listOf("Manual values", "Editable sample", "Optional media access", "Manual schedule", "Static demo"),
            list.map { it.tag },
        )
        assertEquals(
            listOf("clock", "calendar", "prayer", "spotify"),
            Catalog.filter(list, CatalogFilter.Everyday).map { it.directory },
        )
        assertEquals(listOf("media", "spotify"), Catalog.filter(list, CatalogFilter.Media).map { it.directory })
    }

    @Test fun friendlyEditsPreserveUnknownKeysAndReadOnlyMedia() {
        val start = """{"time":"09:41","city":"old","custom":"keep","media.title":"live"}"""
        val next = FriendlyFields.apply(
            start,
            mapOf("time" to "10:00", "city" to "new", "media.title" to "fake"),
        )
        val json = JSONObject(next)
        assertEquals("10:00", json.getString("time"))
        assertEquals("new", json.getString("city"))
        assertEquals("keep", json.getString("custom"))
        assertEquals("live", json.getString("media.title"))
    }

    @Test fun friendlyFieldsExposeOnlySupportedTemplateControls() {
        assertEquals(listOf("time", "date", "city"), FriendlyFields.fields("clock").map { it.key })
        assertEquals(listOf("month", "pct", "days"), FriendlyFields.fields("calendar").map { it.key })
        assertEquals(emptyList<String>(), FriendlyFields.fields("media").map { it.key })
        assertEquals(listOf("Fajr", "Dhuhr"), FriendlyFields.fields("prayer").map { it.key })
        assertEquals(listOf("title", "artist", "progress"), FriendlyFields.fields("spotify").map { it.key })
        assertEquals(emptyList<String>(), FriendlyFields.fields("custom").map { it.key })
    }

    @Test fun friendlyEditsReachCalendarAndPrayerTemplateData() {
        val calendar = JSONObject(FriendlyFields.apply("{}", FriendlyFields.fields("calendar")
            .associate { it.key to when (it.label) { "Progress" -> "62"; "Dots" -> "31"; else -> "December" } }))
        assertEquals("62", calendar.optString("pct"))
        assertEquals("31", calendar.optString("days"))
        val prayer = JSONObject(FriendlyFields.apply("{}", FriendlyFields.fields("prayer")
            .associate { it.key to if (it.label == "Fajr") "05:15" else "12:20" }))
        assertEquals("05:15", prayer.optString("Fajr"))
        assertEquals("12:20", prayer.optString("Dhuhr"))
    }

    @Test fun identifiesBundledLayoutByHtmlNotDisplayName() {
        val clockHtml = "<html>clock</html>"
        val lookup: (String) -> String = { if (it == "clock") clockHtml else "<html>other</html>" }
        assertEquals("clock", Catalog.identify(clockHtml, lookup))
        assertNull(Catalog.identify("<html>agent authored</html>", lookup))
    }
}
