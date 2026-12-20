package it.michele.lumo.data.library

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryActionsTest {
    private val m1 = Saved(SavedKind.MOVIE, 1)
    private val m2 = Saved(SavedKind.MOVIE, 2)
    private val s1 = Saved(SavedKind.SERIES, 1)
    private val c1 = Saved(SavedKind.CHANNEL, 1)

    @Test
    fun `i preferiti non finiti passano a da vedere, i canali e i visti restano`() {
        val library = Library(favorites = listOf(m1, c1, s1, m2), watched = listOf(m2))
        assertEquals(2, library.unwatchedFavorites)
        val moved = library.moveUnwatchedFavoritesToWatchlist()
        assertEquals(listOf(c1, m2), moved.favorites)
        assertEquals(listOf(m1, s1), moved.watchlist)
    }

    @Test
    fun `cancellare la cronologia lascia preferiti e da vedere`() {
        val library = Library(favorites = listOf(m1), watchlist = listOf(s1), recentChannels = listOf(5), watched = listOf(m2))
        val cleared = library.clearHistory()
        assertEquals(Library(favorites = listOf(m1), watchlist = listOf(s1)), cleared)
    }
}
