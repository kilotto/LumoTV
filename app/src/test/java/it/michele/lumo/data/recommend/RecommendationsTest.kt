package it.michele.lumo.data.recommend

import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.library.Library
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Movie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Solo titoli inventati. */
class RecommendationsTest {
    private fun movie(id: Int, name: String, category: String) =
        Movie(id, name, null, category, rating = 0.0, ext = "mp4", added = id.toLong())

    private val catalog = TitleCatalog.build(
        listOf(Category("1", "Azione"), Category("2", "Commedie")),
        listOf(
            movie(1, "Faro Blu (2001)", "1"),
            movie(2, "Faro Blu (2001) 4K", "1"),
            movie(3, "Ponte Rosso (2002)", "1"),
            movie(4, "Molo Verde (2003)", "1"),
            movie(5, "Risata (2004)", "2"),
            movie(6, "Sorriso (2005)", "2"),
            movie(7, "Battuta (2006)", "2"),
        ),
        "Aggiunti di recente",
        "Tutti i film",
    )

    private fun suggest(liked: List<Int>, excluded: Set<Int> = liked.toSet()) =
        Recommendations.movies(catalog, liked, excluded).map { it.id }

    @Test fun senzaPreferitiNienteSuggerimenti() {
        assertTrue(suggest(emptyList()).isEmpty())
    }

    @Test fun unoPerPreferitoAGiro() {
        assertEquals(listOf(4, 7, 3, 6), suggest(listOf(1, 5)))
    }

    @Test fun esclusiAncheNelleAltreVersioni() {
        // Il 2 è la versione 4K del preferito; il 3, scartato, non torna.
        assertEquals(listOf(4), suggest(listOf(1), setOf(1, 3)))
    }

    @Test fun cosaNonSiSuggerisce() {
        val film = { id: Int -> Saved(SavedKind.MOVIE, id) }
        val library = Library().toggleFavorite(film(1)).toggleWatchlist(film(2)).setWatched(film(3), true)
            .dismiss(film(4)).toggleFavorite(Saved(SavedKind.SERIES, 9))
        assertEquals(setOf(1, 2, 3, 4), library.notSuggested)
        assertEquals(library, library.dismiss(film(4)))
        assertEquals(library, Library.decode(library.encode()))
    }
}
