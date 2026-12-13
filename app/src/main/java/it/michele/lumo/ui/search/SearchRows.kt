package it.michele.lumo.ui.search

import it.michele.lumo.data.catalog.SearchResults
import it.michele.lumo.ui.home.HomeCards
import it.michele.lumo.ui.home.HomeRow

/** Una riga per tipo; quelle senza risultati non compaiono. */
fun searchRows(results: SearchResults, cards: HomeCards): List<HomeRow> = listOf(
    HomeRow("channels", "Canali", results.channels.map { cards.channel(it, false) }, wide = true),
    HomeRow("movies", "Film", results.movies.map { cards.movie(it) }),
    HomeRow("series", "Serie TV", results.series.map { cards.series(it) }),
).filter { it.cards.isNotEmpty() }
