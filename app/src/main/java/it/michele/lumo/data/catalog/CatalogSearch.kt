package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.data.xtream.Title
import java.text.Normalizer

data class SearchResults(
    val query: String = "",
    val channels: List<Channel> = emptyList(),
    val movies: List<Movie> = emptyList(),
    val series: List<Series> = emptyList(),
) {
    val isEmpty: Boolean get() = channels.isEmpty() && movies.isEmpty() && series.isEmpty()
}

/**
 * Cerca per nome tra canali, film e serie. I cataloghi arrivano già senza contenuti per adulti.
 * Preparare i nomi e cercare richiede tempo con cataloghi grandi: mai sul thread principale.
 */
class CatalogSearch(channels: List<Channel>, movies: List<Movie>, series: List<Series>) {
    private class Entry<T>(val item: T, name: String) {
        /** Parole del nome, ognuna preceduta da uno spazio. */
        val words = " " + normalize(name)

        /** Il nome senza il prefisso del fornitore ("IT | "). */
        val start = if ('|' in name) normalize(name.substringAfter('|')) else words.substring(1)
    }

    private val channels = channels.map { Entry(it, it.name) }
    private val movies = movies.map { Entry(it, it.name) }
    private val series = series.map { Entry(it, it.name) }

    fun search(query: String, limit: Int = LIMIT): SearchResults {
        if (!isLongEnough(query)) return SearchResults(query)
        val wanted = normalize(query)
        return SearchResults(
            query = query,
            channels = matches(channels, wanted).take(limit).toList(),
            movies = onePerTitle(matches(movies, wanted)).take(limit).toList(),
            series = onePerTitle(matches(series, wanted)).take(limit).toList(),
        )
    }

    /**
     * Devono esserci tutte le parole cercate. Prima i nomi che iniziano così, poi quelli con una parola
     * che inizia così, poi gli altri; a parità resta l'ordine del catalogo.
     */
    private fun <T> matches(entries: List<Entry<T>>, query: String): Sequence<T> {
        val words = query.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptySequence()
        return entries.filter { entry -> words.all { it in entry.words } }
            .sortedBy { entry ->
                when {
                    entry.start.startsWith(query) -> 0
                    words.all { " $it" in entry.words } -> 1
                    else -> 2
                }
            }
            .asSequence()
            .map { it.item }
    }

    /** Una sola versione per titolo: le altre si scelgono dalla scheda. Anni diversi sono film diversi. */
    private fun <T : Title> onePerTitle(titles: Sequence<T>): Sequence<T> = titles
        .distinctBy { MovieTitles.clean(it.name).ifEmpty { it.name } to MovieTitles.year(it.name) }
        .distinctBy { it.tmdbId ?: -it.id }

    companion object {
        const val LIMIT = 60
        private const val MIN_LETTERS = 2

        private val marks = Regex("\\p{Mn}+")
        private val separators = Regex("[^\\p{L}\\p{N}]+")

        fun isLongEnough(query: String): Boolean = query.count { it.isLetterOrDigit() } >= MIN_LETTERS

        /** Minuscolo, senza accenti e con un solo spazio tra le parole. */
        fun normalize(text: String): String {
            val plain = if (text.all { it.code < 128 }) {
                text
            } else {
                Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "")
            }
            return plain.lowercase().replace(separators, " ").trim()
        }
    }
}
