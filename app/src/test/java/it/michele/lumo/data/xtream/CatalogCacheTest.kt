package it.michele.lumo.data.xtream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CatalogCacheTest {
    @get:Rule val folder = TemporaryFolder()

    private val account = XtreamCredentials("http://esempio.test:8080", "utente", "segreto")
    private var now = 1_000_000_000L

    private fun cache(dir: File = folder.root) = CatalogCache(dir, nowMillis = { now }, maxAgeSeconds = 3600)

    private val movies = listOf(
        Movie(1, "Film (2020) [ITA]", "http://x.test/a.jpg", "5", 7.5, "mkv", 1_700_000_000L, 123),
        Movie(2, "Città è bella — ñandú 日本語", null, "0", 0.0, "mp4", 0L, null),
    )
    private val series = listOf(Series(9, "Serie", null, "3", 8.0, 5L, 77, plot = "Trama\ncon accapo", genre = null, releaseDate = "2021"))
    private val channels = listOf(Channel(4, 12, "Rai 1 HD", "http://x.test/r.png", "2", 7))
    private val categories = listOf(Category("1", "Film"), Category("2", "Serie"))

    @Test fun everyListSurvivesTheRoundTrip() {
        val c = cache()
        c.store(account, "m", movies, CatalogCodecs.movies)
        c.store(account, "s", series, CatalogCodecs.series)
        c.store(account, "c", channels, CatalogCodecs.channels)
        c.store(account, "k", categories, CatalogCodecs.categories)
        assertEquals(movies, c.read(account, "m", CatalogCodecs.movies))
        assertEquals(series, c.read(account, "s", CatalogCodecs.series))
        assertEquals(channels, c.read(account, "c", CatalogCodecs.channels))
        assertEquals(categories, c.read(account, "k", CatalogCodecs.categories))
    }

    @Test fun emptyListIsFine() {
        val c = cache()
        c.store(account, "m", emptyList(), CatalogCodecs.movies)
        assertEquals(emptyList<Movie>(), c.read(account, "m", CatalogCodecs.movies))
    }

    @Test fun freshnessFollowsAge() {
        val c = cache()
        c.store(account, "m", movies, CatalogCodecs.movies)
        folder.root.listFiles()!!.single().setLastModified(now) // l'orologio del test non è quello del disco
        assertTrue(c.isFresh(account, "m"))
        now += 3601_000
        assertFalse(c.isFresh(account, "m"))
        assertEquals(movies, c.read(account, "m", CatalogCodecs.movies)) // vecchia ma usabile se il server non risponde
    }

    @Test fun otherAccountDoesNotSeeIt() {
        val c = cache()
        c.store(account, "m", movies, CatalogCodecs.movies)
        assertNull(c.read(account.copy(username = "altro"), "m", CatalogCodecs.movies))
    }

    @Test fun fileNamesHoldNoCredentials() {
        cache().store(account, "m", movies, CatalogCodecs.movies)
        val name = folder.root.listFiles()!!.single().name
        assertFalse("utente" in name || "segreto" in name || "esempio" in name)
    }

    @Test fun corruptOrWrongVersionCopyIsDroppedAndClearWorks() {
        val c = cache()
        c.store(account, "m", movies, CatalogCodecs.movies)
        folder.root.listFiles()!!.single().writeText("non è un catalogo")
        assertNull(c.read(account, "m", CatalogCodecs.movies))
        assertFalse(c.has(account, "m"))
        c.store(account, "y", movies, CatalogCodecs.movies)
        // Troncato a metà: illeggibile.
        val file = folder.root.listFiles()!!.single()
        file.writeBytes(file.readBytes().copyOf(30))
        assertNull(c.read(account, "y", CatalogCodecs.movies))
        c.store(account, "z", movies, CatalogCodecs.movies)
        c.clear()
        assertFalse(c.has(account, "z"))
    }
}
