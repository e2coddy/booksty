package com.example.data.remote

import java.util.Locale

internal enum class CatalogLanguage(val label: String, val google: String, val open: String) {
    RUSSIAN("Русский", "ru", "rus"), ENGLISH("Английский", "en", "eng"), ALL("Все языки", "", "")
}
internal data class CatalogMatch(
    val title: String, val author: String, val isbn: String = "", val pages: Int = 0,
    val coverUrl: String = "", val language: String = "", val year: String = "",
    val sources: Set<String>, val editionId: String = "", val sourceLinks: Map<String, String> = emptyMap()
)
internal data class CatalogResult(val matches: List<CatalogMatch>, val notices: List<String> = emptyList())

/** ISBN-10 and its ISBN-13 equivalent identify the same edition. Never merge different known ISBNs. */
internal fun canonicalIsbn(raw: String): String {
    val s = raw.filterNot { it.isWhitespace() || it == '-' }.uppercase(Locale.ROOT)
    if (s.matches(Regex("[0-9]{13}"))) {
        val sum = s.take(12).mapIndexed { i, c -> c.digitToInt() * if (i % 2 == 0) 1 else 3 }.sum()
        return s.takeIf { (10 - sum % 10) % 10 == s.last().digitToInt() }.orEmpty()
    }
    if (!s.matches(Regex("[0-9]{9}[0-9X]"))) return ""
    if (s.mapIndexed { i, c -> (if (c == 'X') 10 else c.digitToInt()) * (10 - i) }.sum() % 11 != 0) return ""
    val base = "978" + s.take(9)
    val sum = base.mapIndexed { i, c -> c.digitToInt() * if (i % 2 == 0) 1 else 3 }.sum()
    return base + ((10 - sum % 10) % 10)
}
internal fun mergeCatalogMatches(matches: List<CatalogMatch>): List<CatalogMatch> {
    val result = mutableListOf<CatalogMatch>()
    for (m in matches.filter { it.title.isNotBlank() }) {
        val id = canonicalIsbn(m.isbn)
        val index = result.indexOfFirst { old ->
            val oldId = canonicalIsbn(old.isbn)
            (id.isNotEmpty() && id == oldId) ||
                (id.isEmpty() && oldId.isEmpty() && m.editionId.isNotEmpty() && m.editionId == old.editionId)
        }
        if (index < 0) result += m.copy(isbn = id)
        else {
            val old = result[index]
            result[index] = old.copy(author = old.author.ifBlank { m.author }, pages = old.pages.takeIf { it > 0 } ?: m.pages,
                coverUrl = old.coverUrl.ifBlank { m.coverUrl }, language = old.language.ifBlank { m.language },
                year = old.year.ifBlank { m.year }, sources = old.sources + m.sources, sourceLinks = old.sourceLinks + m.sourceLinks)
        }
    }
    return result
}
