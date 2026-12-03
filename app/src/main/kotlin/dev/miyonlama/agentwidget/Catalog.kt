package dev.miyonlama.agentwidget

enum class CatalogFilter { All, Everyday, Media }

data class FriendlyField(
    val key: String,
    val label: String,
    val explanation: String,
)

data class CatalogEntry(
    val directory: String,
    val label: String,
    val tag: String,
    val filters: Set<CatalogFilter>,
    val fields: List<FriendlyField>,
)

object Catalog {

    private val entries = listOf(
        CatalogEntry("clock", TemplateNames.label("clock"), "Manual values", setOf(CatalogFilter.Everyday), FriendlyFields.fields("clock")),
        CatalogEntry("calendar", TemplateNames.label("calendar"), "Editable sample", setOf(CatalogFilter.Everyday), FriendlyFields.fields("calendar")),
        CatalogEntry("media", TemplateNames.label("media"), "Optional media access", setOf(CatalogFilter.Media), FriendlyFields.fields("media")),
        CatalogEntry("prayer", TemplateNames.label("prayer"), "Manual schedule", setOf(CatalogFilter.Everyday), FriendlyFields.fields("prayer")),
        CatalogEntry("spotify", TemplateNames.label("spotify"), "Static demo", setOf(CatalogFilter.Everyday, CatalogFilter.Media), FriendlyFields.fields("spotify")),
    )

    fun entries(): List<CatalogEntry> = entries

    fun filter(list: List<CatalogEntry>, filter: CatalogFilter): List<CatalogEntry> =
        if (filter == CatalogFilter.All) list else list.filter { filter in it.filters }

    fun identify(html: String, templateHtml: (String) -> String): String? =
        entries().firstOrNull { html == templateHtml(it.directory) }?.directory
}
