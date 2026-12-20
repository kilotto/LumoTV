package it.michele.lumo.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import it.michele.lumo.data.library.Library
import it.michele.lumo.data.library.LibraryStore
import it.michele.lumo.data.library.Resume
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.data.xtream.XtreamCredentials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Preferiti, Da vedere, canali recenti e Continua a guardare dell'account in uso. */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LibraryStore(application)
    private var account: XtreamCredentials? = null

    private val _state = MutableStateFlow(Library())
    val state: StateFlow<Library> = _state.asStateFlow()

    fun load(credentials: XtreamCredentials) {
        if (credentials == account) return
        account = credentials
        _state.value = store.load(credentials)
    }

    fun toggleFavorite(item: Saved) = change { it.toggleFavorite(item) }

    fun toggleWatchlist(item: Saved) = change { it.toggleWatchlist(item) }

    fun moveFavorite(item: Saved, target: Saved) = change { it.moveFavorite(item, target) }

    /** Annulla uno spostamento. */
    fun restoreFavorites(favorites: List<Saved>) = change { it.copy(favorites = favorites) }

    fun setWatched(item: Saved, watched: Boolean) = change { it.setWatched(item, watched) }

    fun dismiss(item: Saved) = change { it.dismiss(item) }

    fun channelWatched(channelId: Int) = change { it.channelWatched(channelId) }

    fun movieWatched(movieId: Int, positionMillis: Long, durationMillis: Long) =
        change { it.movieWatched(movieId, positionMillis, durationMillis) }

    fun seriesWatched(seriesId: Int, resume: Resume?, progress: Map<String, WatchProgress>) = change {
        it.seriesWatched(seriesId, resume, progress[resume?.episode?.id]?.durationMillis ?: 0)
    }

    fun replayWatched(channelId: Int, programme: Programme, positionMillis: Long, finished: Boolean) =
        change { it.replayWatched(channelId, programme, positionMillis, finished) }

    fun moveUnwatchedFavoritesToWatchlist() = change { it.moveUnwatchedFavoritesToWatchlist() }

    fun clearHistory() = change { it.clearHistory() }

    fun remove(key: String) = change { it.without(key) }

    private fun change(edit: (Library) -> Library) {
        val credentials = account ?: return
        val next = edit(_state.value)
        if (next == _state.value) return
        _state.value = next
        store.save(credentials, next)
    }
}
