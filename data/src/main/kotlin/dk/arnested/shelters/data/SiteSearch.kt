package dk.arnested.shelters.data

import java.text.Normalizer

/** Finds sites by name, municipality, road, postal code and town. */
class SiteSearch(
    sites: List<Site>,
) {
    private class Entry(
        val site: Site,
        val names: List<String>,
        val all: String,
    )

    private val entries =
        sites.map { site ->
            val names = (listOfNotNull(site.name) + site.shelters.mapNotNull { it.name }).map(::normalize).distinct()
            val places =
                site.shelters
                    .flatMap { listOfNotNull(it.municipality, it.address) }
                    .map(::normalize)
                    .distinct()
            Entry(site, names, (names + places).joinToString(" "))
        }

    /**
     * Every word in the query must be found. A word can be in the middle of a longer
     * word, but one or two letters must be at the start of it.
     *
     * Names that start with the query come first, then names with a word that starts
     * with it, then all others. Within each group the nearest site comes first.
     */
    fun search(
        query: String,
        from: Position?,
        limit: Int,
    ): List<NearbySite> = search(query, limit, from?.let { it::distanceTo })

    /** The [distance] is null if the position is unknown. */
    fun search(
        query: String,
        limit: Int,
        distance: ((Position) -> Double)?,
    ): List<NearbySite> {
        val normalized = normalize(query)
        if (normalized.isEmpty()) return emptyList()
        val words = normalized.split(' ')
        return entries
            .filter { entry -> words.all { isFound(it, entry) } }
            .map { entry -> entry to NearbySite(entry.site, distance?.invoke(entry.site.position)) }
            .sortedWith(
                compareBy<Pair<Entry, NearbySite>> { (entry, _) -> rank(entry, normalized) }
                    .thenBy { (_, nearby) -> nearby.distance ?: 0.0 }
                    .thenBy { (entry, _) -> entry.names.firstOrNull().orEmpty() },
            ).take(limit)
            .map { (_, nearby) -> nearby }
    }

    private fun isFound(
        word: String,
        entry: Entry,
    ): Boolean = if (word.length < SHORTEST_PARTIAL_WORD) " $word" in " ${entry.all}" else word in entry.all

    private fun rank(
        entry: Entry,
        query: String,
    ): Int =
        when {
            entry.names.any { it.startsWith(query) } -> 0
            entry.names.any { " $query" in it } -> 1
            else -> 2
        }

    private companion object {
        const val SHORTEST_PARTIAL_WORD = 3
    }
}

private val accents = Regex("\\p{Mn}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

/**
 * Makes different spellings of the same name equal. "Århus", "Aarhus" and
 * "arhus" all become "arhus", and "Køge" and "Koege" both become "koge".
 */
internal fun normalize(text: String): String =
    Normalizer
        .normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(accents, "")
        .replace("aa", "a")
        .replace("æ", "ae")
        .replace("ø", "o")
        .replace("oe", "o")
        .replace(separators, " ")
        .trim()
