package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.Series
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Solo titoli inventati. */
class CatalogSearchTest {
    private fun movie(id: Int, name: String, tmdbId: Int? = null) =
        Movie(id, name, null, "1", rating = 0.0, ext = "mp4", added = 0, tmdbId = tmdbId)

    private fun channel(id: Int, name: String) = Channel(id, id, name, null, "1")

    private val search = CatalogSearch(
        channels = listOf(channel(1, "IT | Tele Faro HD"), channel(2, "Faro News"), channel(3, "Altro")),
        movies = listOf(
            movie(1, "IT | Faro Blu (2001) 4K"),
            movie(2, "Faro Blu (2001)"),
            movie(3, "Faro Blu (1980)"),
            movie(4, "Il Guardiano del Faro"),
            movie(5, "Trifaro"),
            movie(6, "La città dell'Orso-Grigio"),
            movie(7, "Blue Lighthouse", tmdbId = 50),
            movie(8, "Lighthouse", tmdbId = 50),
        ),
        series = listOf(Series(1, "Faro e nebbia", null, "1", rating = 0.0, added = 0)),
    )

    private fun movies(query: String) = search.search(query).movies.map { it.id }

    @Test fun servonoDueLettere() {
        assertTrue(search.search("f").isEmpty)
        assertTrue(search.search("f ").isEmpty)
        assertTrue(search.search("  ").isEmpty)
    }

    @Test fun trovaNeiTreElenchi() {
        val results = search.search("faro")
        assertEquals(listOf(2, 1), results.channels.map { it.id })
        assertEquals(listOf(1), results.series.map { it.id })
    }

    @Test fun primaChiIniziaCosiPoiLeParole() {
        assertEquals(listOf(1, 3, 4, 5), movies("faro"))
    }

    @Test fun unaVersionePerTitoloEAnno() {
        assertEquals(listOf(1, 3), movies("faro blu"))
        assertEquals(listOf(8), movies("lighthouse"))
    }

    @Test fun ignoraAccentiMaiuscoleEPunteggiatura() {
        assertEquals(listOf(6), movies("CITTA orso grigio"))
    }

    @Test fun tutteLeParoleInQualsiasiOrdine() {
        assertEquals(listOf(4), movies("faro guardiano"))
        assertTrue(movies("faro zebra").isEmpty())
    }

    @Test fun rispettaIlLimite() {
        assertEquals(2, search.search("faro", limit = 2).movies.size)
    }
}
