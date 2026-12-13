package it.michele.lumo.ui.movies

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.isOnline
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.library.WatchStore
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.MovieInfo
import it.michele.lumo.data.xtream.XtreamClient
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.data.xtream.XtreamError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Scheda di un film. [versions] e [similar] arrivano dopo, calcolati sul catalogo. */
data class MovieDetail(
    val movie: Movie,
    val info: MovieInfo? = null,
    val error: XtreamError? = null,
    val versions: List<Movie> = emptyList(),
    val similar: List<Movie> = emptyList(),
    /** Film scelto tra versioni o simili: tornando indietro il focus va lì. */
    val focusedRelated: Int? = null,
)

data class PlayingMovie(val movie: Movie, val extension: String, val startMillis: Long, val durationMillis: Long)

data class MoviesState(
    val catalog: TitleCatalog<Movie>? = null,
    val error: XtreamError? = null,
    val categoryId: String = TitleCatalog.RECENT_ID,
    /** Film aperto dalla griglia: chiudendo la scheda il focus torna lì. */
    val lastMovieId: Int? = null,
    /** Schede aperte una sull'altra (versioni e simili); l'ultima è quella a schermo. */
    val details: List<MovieDetail> = emptyList(),
    val playing: PlayingMovie? = null,
    val progress: Map<Int, WatchProgress> = emptyMap(),
    /** Qualità vera dei film di cui si è letta la scheda, dalla risoluzione del file. */
    val qualities: Map<Int, String> = emptyMap(),
)

class MoviesViewModel(application: Application) : AndroidViewModel(application) {
    private val client = XtreamClient()
    private val store = WatchStore(application)
    private val preferences = application.getSharedPreferences("movies", Context.MODE_PRIVATE)
    private var credentials: XtreamCredentials? = null
    private var job: Job? = null
    private var detailJob: Job? = null

    private val _state = MutableStateFlow(MoviesState())
    val state: StateFlow<MoviesState> = _state.asStateFlow()

    /** Scarica il catalogo una volta per account. Restituisce lo scaricamento, per chi vuole aspettarlo. */
    fun load(account: XtreamCredentials): Job? {
        if (account == credentials) return job
        credentials = account
        detailJob?.cancel()
        _state.value = MoviesState(
            categoryId = preferences.getString(KEY_CATEGORY, null) ?: TitleCatalog.RECENT_ID,
            progress = store.load(account),
        )
        reload()
        return job
    }

    /** Chiude schede e player rimasti aperti da una visita precedente. */
    fun closeAll() {
        detailJob?.cancel()
        _state.update { it.copy(details = emptyList(), playing = null) }
    }

    fun reload() {
        val account = credentials ?: return
        job?.cancel()
        _state.update { it.copy(catalog = null, error = null, details = emptyList(), playing = null) }
        job = viewModelScope.launch {
            try {
                if (!getApplication<Application>().isOnline()) throw XtreamError.NoNetwork
                // Una richiesta alla volta: alcuni server non ne gradiscono due insieme.
                val categories = client.movieCategories(account)
                val movies = client.movies(account)
                val catalog = withContext(Dispatchers.Default) { TitleCatalog.build(categories, movies, "Aggiunti di recente", "Tutti i film") }
                _state.update { state ->
                    val known = catalog.categories.any { it.id == state.categoryId }
                    state.copy(catalog = catalog, categoryId = if (known) state.categoryId else TitleCatalog.RECENT_ID)
                }
            } catch (e: XtreamError) {
                _state.update { it.copy(error = e) }
            }
        }
    }

    fun selectCategory(id: String) {
        preferences.edit().putString(KEY_CATEGORY, id).apply()
        _state.update { it.copy(categoryId = id) }
    }

    /** Apre la scheda dalla griglia. */
    fun open(movie: Movie) {
        _state.update { it.copy(lastMovieId = movie.id, details = listOf(MovieDetail(movie)), playing = null) }
        loadDetail()
    }

    /** Tornati alle categorie: non c'è più un film da cui ripartire. */
    fun forgetMovie() = _state.update { it.copy(lastMovieId = null) }

    /** Da una versione o da un film simile: la scheda nuova si apre sopra quella attuale. */
    fun openRelated(movie: Movie) {
        _state.update { state ->
            val current = state.details.lastOrNull() ?: return@update state
            state.copy(details = state.details.dropLast(1) + current.copy(focusedRelated = movie.id) + MovieDetail(movie))
        }
        loadDetail()
    }

    fun closeDetail() {
        detailJob?.cancel()
        _state.update { it.copy(details = it.details.dropLast(1)) }
        // Se la scheda sotto era rimasta a metà, si completa.
        val below = _state.value.details.lastOrNull() ?: return
        if (below.info == null) loadDetail()
    }

    fun loadDetail() {
        val account = credentials ?: return
        val catalog = _state.value.catalog ?: return
        val movie = _state.value.details.lastOrNull()?.movie ?: return
        detailJob?.cancel()
        updateDetail(movie.id) { it.copy(error = null) }
        detailJob = viewModelScope.launch {
            val related = launch {
                val watched = _state.value.progress.filterValues { it.finished }.keys
                val (versions, similar) = withContext(Dispatchers.Default) {
                    catalog.versions(movie) to catalog.similar(movie, isWatched = { it in watched })
                }
                updateDetail(movie.id) { it.copy(versions = versions, similar = similar) }
            }
            try {
                if (!getApplication<Application>().isOnline()) throw XtreamError.NoNetwork
                val info = client.movieInfo(account, movie.id)
                updateDetail(movie.id) { it.copy(info = info) }
                learnQuality(movie.id, info)
                related.join()
                loadVersionQualities(account, catalog, movie.id)
            } catch (e: XtreamError) {
                updateDetail(movie.id) { it.copy(error = e) }
            }
        }
    }

    /**
     * Per le versioni che non dichiarano la qualità la si legge dalla loro scheda, una alla volta.
     * Se una non risponde resta senza etichetta.
     */
    private suspend fun loadVersionQualities(account: XtreamCredentials, catalog: TitleCatalog<Movie>, movieId: Int) {
        val versions = _state.value.details.lastOrNull { it.movie.id == movieId }?.versions.orEmpty()
        versions.filter { it.id !in _state.value.qualities && catalog.quality(it) == null }.forEach { version ->
            try {
                learnQuality(version.id, client.movieInfo(account, version.id))
            } catch (e: XtreamError) {
                // Non è un errore da mostrare.
            }
        }
    }

    private fun learnQuality(movieId: Int, info: MovieInfo) {
        val quality = MovieTitles.quality(info.width, info.height) ?: return
        _state.update { it.copy(qualities = it.qualities + (movieId to quality)) }
    }

    private fun updateDetail(movieId: Int, change: (MovieDetail) -> MovieDetail) = _state.update { state ->
        state.copy(details = state.details.map { if (it.movie.id == movieId) change(it) else it })
    }

    fun play(fromStart: Boolean) {
        val detail = _state.value.details.lastOrNull() ?: return
        val saved = _state.value.progress[detail.movie.id]
        val start = if (!fromStart && saved?.resumable == true) saved.positionMillis else 0
        _state.update {
            it.copy(
                playing = PlayingMovie(
                    movie = detail.movie,
                    extension = detail.info?.ext ?: detail.movie.ext,
                    startMillis = start,
                    durationMillis = (detail.info?.durationSeconds ?: 0) * 1000,
                ),
            )
        }
    }

    fun stopPlaying() = _state.update { it.copy(playing = null) }

    fun saveProgress(movieId: Int, positionMillis: Long, durationMillis: Long) {
        val account = credentials ?: return
        // Uscire subito (per errore o per curiosità) non cancella il punto di prima.
        if (positionMillis < WatchProgress.MIN_MILLIS || durationMillis <= 0) return
        val progress = WatchProgress(positionMillis.coerceAtMost(durationMillis), durationMillis)
        store.save(account, movieId, progress)
        _state.update { it.copy(progress = it.progress + (movieId to progress)) }
    }

    /** Segna a mano. "Non visto" dimentica anche il punto raggiunto. */
    fun setWatched(movieId: Int, watched: Boolean) {
        val account = credentials ?: return
        val value = WatchProgress.WATCHED.takeIf { watched }
        store.save(account, movieId, value)
        _state.update {
            it.copy(progress = if (value == null) it.progress - movieId else it.progress + (movieId to value))
        }
    }

    private companion object {
        const val KEY_CATEGORY = "category"
    }
}
