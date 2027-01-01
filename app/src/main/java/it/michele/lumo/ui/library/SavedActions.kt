package it.michele.lumo.ui.library

import it.michele.lumo.data.library.Library
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.ui.components.Option

/** Preferiti e Da vedere come li usano le schermate. */
class SavedActions(
    val library: Library,
    val toggleFavorite: (Saved) -> Unit,
    val toggleWatchlist: (Saved) -> Unit,
    /** Segna un film come visto o no. */
    val setWatched: (Saved, Boolean) -> Unit,
    val moveFavorite: (item: Saved, target: Saved) -> Unit,
    val restoreFavorites: (List<Saved>) -> Unit,
    /** «Non mi interessa»: via dai suggeriti, per sempre. */
    val dismiss: (Saved) -> Unit,
) {
    fun isFavorite(item: Saved): Boolean = item in library.favorites

    fun inWatchlist(item: Saved): Boolean = item in library.watchlist

    /** Il segno da mettere sulla locandina: il cuore vince sul segnalibro. */
    fun mark(item: Saved): SavedList? = when {
        isFavorite(item) -> SavedList.FAVORITES
        inWatchlist(item) -> SavedList.WATCHLIST
        else -> null
    }

    /** Voci del menu di un titolo in «Suggeriti per te»: sceglierne una qualsiasi lo toglie da lì. */
    fun suggestionOptions(item: Saved): List<Option> =
        options(item, leaves = { item.id in it.notSuggested(item.kind) }) +
            Option("Non mi interessa", removes = true) { dismiss(item) }

    /**
     * Voci del menu di un canale, film o serie. [from] è l'elenco a schermo e [leaves] dice quando
     * la scelta toglie l'elemento da una riga che non è uno degli elenchi: servono a sapere se la
     * voce scelta lo farà sparire. I canali vanno solo nei Preferiti; "visto" si segna solo sui film
     * (le serie si segnano episodio per episodio).
     */
    fun options(item: Saved, from: SavedList? = null, leaves: (after: Library) -> Boolean = { false }): List<Option> {
        fun removes(after: Library) = from != null && item !in after.list(from) || leaves(after)
        val favorite = Option(
            if (isFavorite(item)) "Rimuovi dai preferiti" else "Aggiungi ai preferiti",
            removes = removes(library.toggleFavorite(item)),
        ) { toggleFavorite(item) }
        if (item.kind == SavedKind.CHANNEL) return listOf(favorite)
        val watchlist = Option(
            if (inWatchlist(item)) "Rimuovi da Da vedere" else "Aggiungi a Da vedere",
            removes = removes(library.toggleWatchlist(item)),
        ) { toggleWatchlist(item) }
        if (item.kind == SavedKind.SERIES) return listOf(watchlist, favorite)
        val seen = item in library.watched
        val watched = Option(
            if (seen) "Segna come non visto" else "Segna come visto",
            removes = removes(library.setWatched(item, !seen)),
        ) { setWatched(item, !seen) }
        return listOf(watchlist, favorite, watched)
    }
}
