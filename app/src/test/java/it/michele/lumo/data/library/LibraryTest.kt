package it.michele.lumo.data.library

import it.michele.lumo.data.xtream.Episode
import it.michele.lumo.data.xtream.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    private val film = Saved(SavedKind.MOVIE, 1)
    private val show = Saved(SavedKind.SERIES, 1)
    private val channel = Saved(SavedKind.CHANNEL, 7)
    private val programme = Programme(start = 1_000, stop = 4_600, title = "Notiziario", description = "Le notizie")
    private val episode = Episode("e2", 1, 2, "Secondo", "mp4")

    private fun keys(library: Library) = library.continuing.map { it.key }

    @Test fun preferitiDalPiuRecenteEToltiDaDaVedere() {
        val library = Library().toggleWatchlist(film).toggleFavorite(channel).toggleFavorite(film)
        assertEquals(listOf(film, channel), library.favorites)
        assertTrue(library.watchlist.isEmpty())
        assertEquals(listOf(1), library.ids(SavedList.FAVORITES, SavedKind.MOVIE))
        assertEquals(listOf(channel), library.toggleFavorite(film).favorites)
    }

    @Test fun canaliRecentiSenzaDoppioni() {
        val library = (1..25).fold(Library()) { it, id -> it.channelWatched(id) }.channelWatched(10)
        assertEquals(20, library.recentChannels.size)
        assertEquals(listOf(10, 25, 24), library.recentChannels.take(3))
    }

    @Test fun filmLasciatoAMetaEPoiFinito() {
        val started = Library().toggleWatchlist(film).movieWatched(2, 60_000, 600_000).movieWatched(1, 90_000, 600_000)
        assertEquals(listOf("m1", "m2"), keys(started))
        // Sotto i 30 secondi non cambia nulla.
        assertEquals(started, started.movieWatched(3, 10_000, 600_000))
        val done = started.movieWatched(1, 599_000, 600_000)
        assertEquals(listOf("m2"), keys(done))
        assertTrue(done.watchlist.isEmpty())
    }

    @Test fun serieSegueLaPropostaDellaScheda() {
        val next = Library().toggleWatchlist(show).seriesWatched(1, Resume(episode, Resume.Kind.NEXT))
        assertEquals("e2", (next.continuing.single() as Continuing.Show).episodeId)
        assertEquals(listOf(show), next.watchlist)
        val all = next.seriesWatched(1, Resume(episode, Resume.Kind.AGAIN))
        assertTrue(all.continuing.isEmpty())
        assertTrue(all.watchlist.isEmpty())
        assertTrue(next.seriesWatched(1, Resume(episode, Resume.Kind.START)).continuing.isEmpty())
    }

    @Test fun replayAMetaEFinito() {
        val half = Library().replayWatched(7, programme, 600_000, finished = false)
        assertEquals(listOf("r7:1000"), keys(half))
        assertTrue(half.replayWatched(7, programme, 3_600_000, finished = true).continuing.isEmpty())
        assertTrue(half.replayWatched(7, programme, 3_500_000, finished = false).continuing.isEmpty())
        assertEquals(half, half.replayWatched(7, programme, 0, finished = false))
    }

    @Test fun vistiDaSoliOAMano() {
        val done = Library().movieWatched(1, 599_000, 600_000)
        assertEquals(listOf(film), done.watched)
        val marked = done.toggleWatchlist(show).movieWatched(2, 60_000, 600_000)
            .setWatched(Saved(SavedKind.MOVIE, 2), true)
        assertEquals(listOf(Saved(SavedKind.MOVIE, 2), film), marked.watched)
        assertTrue(marked.continuing.isEmpty())
        // Segnare di nuovo non cambia l'ordine.
        assertEquals(marked, marked.setWatched(film, true))
        assertEquals(listOf(Saved(SavedKind.MOVIE, 2)), marked.setWatched(film, false).watched)
    }

    @Test fun preferitiRiordinati() {
        val (a, b, c) = listOf(1, 2, 3).map { Saved(SavedKind.CHANNEL, it) }
        val library = Library(favorites = listOf(a, film, b, c))
        assertEquals(listOf(film, b, a, c), library.moveFavorite(a, b).favorites)
        assertEquals(listOf(c, a, film, b), library.moveFavorite(c, a).favorites)
        assertEquals(library, library.moveFavorite(a, Saved(SavedKind.CHANNEL, 9)))
    }

    @Test fun siRilegge() {
        val library = Library()
            .toggleFavorite(channel)
            .toggleWatchlist(show)
            .channelWatched(7)
            .movieWatched(1, 90_000, 600_000)
            .setWatched(Saved(SavedKind.MOVIE, 3), true)
            .seriesWatched(1, Resume(episode, Resume.Kind.CONTINUE, 120_000), 600_000)
            .replayWatched(7, programme, 600_000, finished = false)
        assertEquals(library, Library.decode(library.encode()))
        assertEquals(Library(), Library.decode("rotto"))
    }
}
