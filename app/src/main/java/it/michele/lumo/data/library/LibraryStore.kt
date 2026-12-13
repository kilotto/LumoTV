package it.michele.lumo.data.library

import android.content.Context
import it.michele.lumo.data.xtream.XtreamCredentials

/** [Library] sul dispositivo, separata per account. */
class LibraryStore(context: Context) {
    private val preferences = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val movies = WatchStore(context)

    fun load(account: XtreamCredentials): Library {
        val saved = preferences.getString(accountPrefix(account), null)
        val progress = movies.load(account)
        // La prima volta si riprendono i film lasciati a metà prima che ci fosse l'elenco.
        val library = saved?.let(Library::decode)
            ?: progress.entries.fold(Library()) { library, (id, point) ->
                library.movieWatched(id, point.positionMillis, point.durationMillis)
            }
        // E, finché l'elenco dei visti non è mai stato scritto, i film già finiti.
        if (saved != null && "\"watched\"" in saved) return library
        return progress.filterValues { it.finished }.keys.fold(library) { result, id ->
            result.setWatched(Saved(SavedKind.MOVIE, id), true)
        }
    }

    fun save(account: XtreamCredentials, library: Library) {
        preferences.edit().putString(accountPrefix(account), library.encode()).apply()
    }
}
