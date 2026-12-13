package it.michele.lumo.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import it.michele.lumo.data.catalog.CatalogSearch
import it.michele.lumo.data.catalog.LiveCatalog
import it.michele.lumo.data.catalog.SearchResults
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.data.xtream.XtreamCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [results] può essere indietro rispetto a [query] di qualche istante. */
data class SearchState(val query: String = "", val results: SearchResults = SearchResults())

/** Il testo cercato e i risultati restano mentre si guarda ciò che si è scelto. */
class SearchViewModel : ViewModel() {
    private var account: XtreamCredentials? = null
    private var catalogs: List<Any?> = emptyList()
    private var index = viewModelScope.async(Dispatchers.Default) { CatalogSearch(emptyList(), emptyList(), emptyList()) }
    private var job: Job? = null

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()

    /** Da richiamare quando arriva o cambia un catalogo. */
    fun setCatalogs(
        credentials: XtreamCredentials,
        live: LiveCatalog?,
        movies: TitleCatalog<Movie>?,
        series: TitleCatalog<Series>?,
    ) {
        if (credentials != account) {
            account = credentials
            _state.value = SearchState()
        }
        val next = listOf(live, movies, series)
        if (next == catalogs) return
        catalogs = next
        index.cancel()
        index = viewModelScope.async(Dispatchers.Default) {
            CatalogSearch(
                live?.channels(LiveCatalog.ALL_ID).orEmpty(),
                movies?.titlesIn(TitleCatalog.ALL_ID).orEmpty(),
                series?.titlesIn(TitleCatalog.ALL_ID).orEmpty(),
            )
        }
        search(wait = 0)
    }

    fun setQuery(query: String) {
        if (query.length > MAX_LENGTH) return
        _state.update { it.copy(query = query) }
        search(wait = TYPING_MILLIS)
    }

    private fun search(wait: Long) {
        job?.cancel()
        val query = _state.value.query
        val current = index
        job = viewModelScope.launch(Dispatchers.Default) {
            delay(wait)
            val results = current.await().search(query)
            _state.update { if (it.query == query) it.copy(results = results) else it }
        }
    }

    private companion object {
        const val MAX_LENGTH = 40
        const val TYPING_MILLIS = 250L
    }
}
