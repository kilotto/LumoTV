package it.michele.lumo.data.recommend

import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.xtream.Title

/** "Suggeriti per te": film o serie simili ai preferiti, calcolati sul catalogo. */
object Recommendations {
    private const val LIKED = 10
    private const val PER_LIKED = 8
    private const val LIMIT = 20

    /**
     * [liked] sono i preferiti, dal più recente: contano i primi [LIKED]. [excluded] sono quelli da
     * non proporre in nessuna versione (preferiti, da vedere, visti, scartati).
     * Scorre tutto il catalogo per ogni preferito: mai sul thread principale.
     */
    fun <T : Title> of(catalog: TitleCatalog<T>, liked: List<Int>, excluded: Set<Int>): List<T> {
        val tastes = liked.mapNotNull(catalog::title).take(LIKED)
        if (tastes.isEmpty()) return emptyList()
        val skipped = HashSet(excluded)
        excluded.mapNotNull(catalog::title).forEach { movie -> catalog.versions(movie).forEach { skipped += it.id } }
        val groups = tastes.map { catalog.similar(it, isWatched = { false }, limit = PER_LIKED) { id -> id in skipped } }
        // Uno per preferito a giro, così l'ultimo non occupa tutta la riga.
        return (0 until PER_LIKED).asSequence()
            .flatMap { round -> groups.asSequence().mapNotNull { it.getOrNull(round) } }
            .distinctBy { MovieTitles.clean(it.name).ifEmpty { it.name } }
            .distinctBy { it.tmdbId ?: -it.id }
            .take(LIMIT)
            .toList()
    }
}
