package dev.miyonlama.agentwidget

object FriendlyFields {

    fun fields(directory: String): List<FriendlyField> = when (directory) {
        "clock" -> listOf(
            FriendlyField("time", "Time", "Time text shown by the layout."),
            FriendlyField("date", "Date", "Date text shown by the layout."),
            FriendlyField("city", "Caption", "Caption below the time."),
        )
        "calendar" -> listOf(
            FriendlyField("month", "Month", "Month label shown by the sample."),
            FriendlyField("progress", "Progress", "Month progress value."),
            FriendlyField("dots", "Dots", "Dot count in the month row."),
        )
        "prayer" -> listOf(
            FriendlyField("fajr", "Fajr", "Fajr schedule text."),
            FriendlyField("dhuhr", "Dhuhr", "Dhuhr schedule text."),
        )
        "spotify" -> listOf(
            FriendlyField("title", "Title", "Demo track title."),
            FriendlyField("artist", "Artist", "Demo artist name."),
            FriendlyField("progress", "Progress", "Demo progress value."),
        )
        else -> emptyList()
    }

    fun apply(dataJson: String, edits: Map<String, String>): String {
        var result = dataJson
        edits.forEach { (key, value) ->
            if (!key.startsWith("media.")) result = FieldOps.set(result, key, value)
        }
        return result
    }
}
