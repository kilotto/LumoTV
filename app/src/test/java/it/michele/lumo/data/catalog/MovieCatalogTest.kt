package it.michele.lumo.data.catalog

import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.VodParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Solo titoli inventati. */
class MovieCatalogTest {
    private fun movie(id: Int, name: String, category: String = "1", added: Long = id.toLong()) =
        Movie(id, name, null, category, rating = 0.0, ext = "mp4", added = added)

    private val categories = listOf(Category("1", "Azione"), Category("2", "Film 4K"), Category("9", "Adulti XXX"))
    private fun build(categories: List<Category>, movies: List<Movie>) =
        TitleCatalog.build(categories, movies, "Aggiunti di recente", "Tutti i film")

    private val catalog = build(
        categories,
        listOf(
            movie(1, "IT | Faro Blu (2001) HD"),
            movie(2, "Faro Blu (2001)", category = "2"),
            movie(3, "Faro Blu (1980)"),
            movie(4, "Faro Blu 2 (2005)", category = "2"),
            movie(5, "Altro Titolo"),
            movie(6, "Vietato", category = "9"),
            movie(5, "Altro Titolo", category = "2"),
        ),
    )

    @Test fun altissimaQualitaNascostaMaNonDaglElenchiDellUtente() {
        val hidden = TitleCatalog.build(
            listOf(Category("1", "Azione"), Category("2", "Film 4K")),
            listOf(movie(1, "Faro Blu (2001) HD"), movie(2, "Faro Blu (2001)", category = "2"), movie(3, "Molo 4K")),
            "Aggiunti di recente",
            "Tutti i film",
            hideSuperHigh = true,
        )
        assertEquals(listOf(1), hidden.titlesIn(TitleCatalog.ALL_ID).map { it.id })
        assertEquals(listOf(1), hidden.titlesIn(TitleCatalog.RECENT_ID).map { it.id })
        assertTrue(hidden.titlesIn("2").isEmpty())
        assertFalse(hidden.categories.any { it.id == "2" })
        assertTrue(hidden.versions(hidden.title(1)!!).isEmpty())
        // Un preferito nascosto si apre ancora e propone la versione normale.
        assertEquals(listOf(1), hidden.versions(hidden.title(2)!!).map { it.id })
    }

    @Test fun categorieEOrdine() {
        assertEquals(listOf(TitleCatalog.RECENT_ID, TitleCatalog.SUGGESTED_ID, TitleCatalog.TOP_RATED_ID, TitleCatalog.WATCHLIST_ID, TitleCatalog.FAVORITES_ID, TitleCatalog.WATCHED_ID, TitleCatalog.ALL_ID, "1", "2"), catalog.categories.map { it.id })
        assertEquals(listOf(5, 4, 3, 2, 1), catalog.titlesIn(TitleCatalog.ALL_ID).map { it.id })
        // Nei recenti "Faro Blu" compare una volta sola.
        assertEquals(listOf(5, 4, 3), catalog.titlesIn(TitleCatalog.RECENT_ID).map { it.id })
        assertNull(catalog.title(6))
    }

    @Test fun piuVotatiDaSetteInSuSenzaDoppioni() {
        fun rated(id: Int, name: String, rating: Double, category: String = "1") =
            Movie(id, name, null, category, rating = rating, ext = "mp4", added = id.toLong())
        val top = build(
            categories,
            listOf(
                rated(1, "Alfa (2001)", 7.0),
                rated(2, "Beta (2002)", 6.9),
                rated(3, "Gamma (2003)", 8.5),
                rated(4, "Delta (2004)", 7.0),
                rated(5, "Senza voto (2005)", 0.0),
                // Stessa copia in un'altra categoria: una sola volta.
                rated(6, "Gamma (2003)", 8.5, category = "2"),
                rated(7, "Vietato", 9.5, category = "9"),
            ),
        )
        // Dal voto più alto; a parità il più recente (Delta prima di Alfa); niente adulti né sotto 7.
        assertEquals(listOf(6, 4, 1), top.titlesIn(TitleCatalog.TOP_RATED_ID).map { it.id })
    }

    @Test fun piuVotatiIgnoraIlVotoRiempitivoEPrediligeLaVersioneMigliore() {
        fun m(id: Int, name: String, rating: Double, tmdb: Int?) =
            Movie(id, name, null, "1", rating = rating, ext = "mp4", added = id.toLong(), tmdbId = tmdb)
        val top = build(
            categories,
            listOf(
                // Voto vero 8,1 sulla FHD, 10 di riempimento sull'altra: si mostra la FHD.
                m(1, "Treno (2024) FHD", 8.1, 100), m(2, "Treno (2024)", 10.0, 100),
                // Il voto vero è sotto 7: fuori.
                m(3, "Scoop (2024) FHD", 6.4, 101), m(4, "Scoop (2024)", 10.0, 101),
                // La FHD ha il riempitivo, la normale il voto vero: si mostra la normale.
                m(5, "Axel (2024) FHD", 10.0, 102), m(6, "Axel (2024)", 7.4, 102),
                // Solo 10, o 10 e 0: nessun voto vero, fuori.
                m(7, "Tyrone (2023) FHD", 10.0, 103), m(8, "Tyrone (2023)", 10.0, 103),
                m(9, "Solo dieci (2020)", 10.0, 104),
                // Uno 0 e un voto vero alto: entra.
                m(10, "Sakura (1998)", 0.0, 105), m(11, "Sakura (1998) FHD", 8.0, 105),
            ),
        )
        // 8,1 prima di 8,0 prima di 7,4.
        assertEquals(listOf(1, 11, 6), top.titlesIn(TitleCatalog.TOP_RATED_ID).map { it.id })
    }

    @Test fun altreVersioniSoloDelloStessoAnno() {
        assertEquals(listOf(2), catalog.versions(catalog.title(1)!!).map { it.id })
        assertTrue(catalog.versions(catalog.title(3)!!).isEmpty())
    }

    @Test fun similiConIlSeguitoDavanti() {
        val similar = catalog.similar(catalog.title(1)!!, isWatched = { false }).map { it.id }
        assertEquals(4, similar.first())
        assertFalse(1 in similar || 2 in similar || 3 in similar)
    }

    @Test fun similiSenzaLoStessoFilmConDueTitoli() {
        val catalog = build(
            categories,
            listOf(
                movie(1, "Faro Blu").copy(tmdbId = 10),
                movie(2, "Blue Lighthouse").copy(tmdbId = 10),
                movie(3, "La fuga").copy(tmdbId = 20),
                movie(4, "The Escape").copy(tmdbId = 20),
                movie(5, "Senza codice"),
                movie(6, "Altro senza codice"),
            ),
        )
        val similar = catalog.similar(catalog.title(1)!!, isWatched = { false }).map { it.id }
        assertEquals(listOf(6, 5, 4), similar)
    }

    @Test fun titoli() {
        assertEquals("faro blu", MovieTitles.clean("IT | Faro Blu (2001) 4K"))
        assertEquals("Faro Blu" to "2001", MovieTitles.split("Faro Blu (2001) FHD"))
        assertEquals("Faro Blu" to null, MovieTitles.split("Faro Blu ()"))
        assertEquals("faro blu", MovieTitles.collection("Faro Blu 2: il ritorno"))
        assertEquals("4K", MovieTitles.quality("Faro Blu UHD"))
        assertEquals("FHD", MovieTitles.quality(1920, 800))
    }

    @Test fun letturaDelServer() {
        val movies = VodParser.movies(
            """[{"stream_id":"7","name":"Prova","rating":"6.5","added":"100","container_extension":"mkv",
               "category_id":3},{"name":"senza numero"},{"stream_id":8,"container_extension":"../x"}]""".byteInputStream(),
        )
        assertEquals(listOf(7, 8), movies.map { it.id })
        assertEquals("mkv", movies[0].ext)
        assertEquals("mp4", movies[1].ext)

        val info = VodParser.info(
            """{"info":{"plot":"Trama","duration":"01:30:00","backdrop_path":["http://img.invalid/a.jpg"]},
               "movie_data":{"container_extension":"mp4"}}""",
        )
        assertEquals(5400L, info.durationSeconds)
        assertEquals("http://img.invalid/a.jpg", info.backdrop)
        assertEquals("mp4", info.ext)
        assertNull(VodParser.info("""{"info":[]}""").plot)
        assertEquals(7080L, VodParser.duration("118 min"))
    }

    @Test fun puntoRaggiunto() {
        assertTrue(WatchProgress(60_000, 600_000).resumable)
        assertFalse(WatchProgress(10_000, 600_000).resumable)
        assertTrue(WatchProgress(590_000, 600_000).finished)
        assertEquals(WatchProgress(1, 2), WatchProgress.decode("1,2"))
        assertNull(WatchProgress.decode("x"))
    }
}
