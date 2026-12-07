package pe.todoenuno.catalog

import java.text.Normalizer
import java.util.Locale

/** Cálculo puro, reproducible con pruebas JVM y sin Android. */
enum class CatalogMode { HOME, ALL, FAVORITES }

object ToolFilters {
    fun visible(
        catalog: List<ToolDefinition>,
        mode: CatalogMode,
        query: String,
        category: String,
        favorites: Set<String>,
    ): List<ToolDefinition> {
        val search = normalize(query).split(Regex("\\s+")).filter(String::isNotBlank)
        val filtered = catalog.filter { tool ->
            val searchable = normalize(listOf(tool.title, tool.description, tool.category.title,
                tool.id, *tool.keywords.toTypedArray()).joinToString(" "))
            (mode != CatalogMode.FAVORITES || tool.id in favorites) &&
                (mode != CatalogMode.ALL || category == "Todas" || tool.category.name == category) &&
                (search.isEmpty() || search.all { searchable.contains(it) })
        }
        return if (mode == CatalogMode.HOME && search.isEmpty())
            filtered.sortedWith(compareByDescending<ToolDefinition> { it.id in favorites }
                .thenBy { it.title }).take(9)
        else filtered
    }

    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)
}
