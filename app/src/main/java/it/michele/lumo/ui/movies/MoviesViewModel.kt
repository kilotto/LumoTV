package it.michele.lumo.ui.movies

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.michele.lumo.data.DeviceSettings
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.isOnline
import it.michele.lumo.data.library.Library
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.library.WatchStore
import it.michele.lumo.data.library.SubtitleChoice
import it.michele.lumo.data.library.SubtitleStore
import it.michele.lumo.data.catalog.Newness
import it.michele.lumo.data.catalog.NewnessStore
import it.michele.lumo.data.recommend.Recommendations
import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.MovieInfo
import it.michele.lumo.data.xtream.Trailer
import it.michele.lumo.data.xtream.CatalogCache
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
    /** "Suggeriti per te", nella Home e in Film. */
    val suggested: List<Int> = emptyList(),
    /** Il calcolo è in corso: con cataloghi grandi dura parecchi secondi. */
    val suggesting: Boolean = false,
    /** I film aggiunti dopo questo momento (secondi Unix) hanno il segno «nuovo». */
    val newSince: Long = Long.MAX_VALUE,
)

class MoviesViewModel(application: Application) : AndroidViewModel(application) {
    private val client = XtreamClient(cache = CatalogCache(application))
    private val store = WatchStore(application)
    private val subtitles = SubtitleStore(application, isEpisode = false)
    private val newness = NewnessStore(application)
    /** Visto «Aggiunti di recente» in questa visita: l'ultima visita si aggiorna uscendo da Film. */
    private var sawRecent = false
    private val preferences = application.getSharedPreferences("movies", Context.MODE_PRIVATE)
    private var credentials: XtreamCredentials? = null
    private var job: Job? = null
    private var detailJob: Job? = null
    private val settings = DeviceSettings(application)
    /** Ciò che ha mandato il server: serve a rifare il catalogo quando cambia un'impostazione. */
    private var source: Pair<List<Category>, List<Movie>>? = null
    private var rebuildJob: Job? = null
    private var suggestionJob: Job? = null
    private var suggestedFrom: Triple<TitleCatalog<Movie>, List<Int>, Set<Int>>? = null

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

    private fun now() = System.currentTimeMillis() / 1000

    /** La griglia di «Aggiunti di recente» è a schermo. */
    fun sawRecent() { sawRecent = true }

    /** Si esce da Film: se si sono viste le novità, si ricorda quando. */
    fun leaveMovies() {
        val account = credentials ?: return
        if (!sawRecent) return
        sawRecent = false
        // I segni restano: spariranno quando arriva un film aggiunto da ora in poi.
        newness.markSeen(account, now(), _state.value.newSince)
    }

    /** Chiude schede e player rimasti aperti da una visita precedente. */
    fun closeAll() {
        detailJob?.cancel()
        _state.update { it.copy(details = emptyList(), playing = null) }
    }

    /** [force]: si riscarica dal server anche se la copia salvata è recente. */
    fun reload(force: Boolean = false) {
        val account = credentials ?: return
        job?.cancel()
        rebuildJob?.cancel()
        source = null
        _state.update { it.copy(catalog = null, error = null, details = emptyList(), playing = null) }
        job = viewModelScope.launch {
            try {
                if (!getApplication<Application>().isOnline() && !client.hasCached(account, "movies")) throw XtreamError.NoNetwork
                // Una richiesta alla volta: alcuni server non ne gradiscono due insieme.
                val categories = client.movieCategories(account, force)
                source = categories to client.movies(account, force)
                buildCatalog()
            } catch (e: XtreamError) {
                _state.update { it.copy(error = e) }
            }
        }
    }

    /** Ricalcola i suggerimenti, se catalogo o gusti sono cambiati dall'ultima volta. */
    fun refreshSuggestions(library: Library) {
        val catalog = _state.value.catalog ?: return
        val finished = _state.value.progress.filterValues { it.finished }.keys
        val from = Triple(catalog, library.ids(SavedList.FAVORITES, SavedKind.MOVIE), library.notSuggested + finished)
        if (from == suggestedFrom) return
        suggestedFrom = from
        suggestionJob?.cancel()
        _state.update { it.copy(suggesting = true) }
        suggestionJob = viewModelScope.launch {
            val suggested = withContext(Dispatchers.Default) {
                Recommendations.of(catalog, from.second, from.third).map { it.id }
            }
            _state.update { it.copy(suggested = suggested, suggesting = false) }
        }
    }

    private suspend fun buildCatalog() {
        val (categories, titles) = source ?: return
        val hide = settings.hideSuperHigh
        val adult = settings.hideAdult
        val catalog = withContext(Dispatchers.Default) {
            TitleCatalog.build(categories, titles, "Aggiunti di recente", "Tutti i film", hideSuperHigh = hide, hideAdult = adult)
        }
        // Impostazione cambiata nel frattempo: ci pensa la ricostruzione partita con quella nuova.
        if (hide != settings.hideSuperHigh || adult != settings.hideAdult) return
        _state.update { state ->
            val known = catalog.categories.any { it.id == state.categoryId }
            val account = credentials
            val since = if (account == null) state.newSince else Newness.since(
                newness.lastSeen(account), newness.baseline(account),
                catalog.titlesIn(TitleCatalog.RECENT_ID).firstOrNull()?.added ?: 0L, now(),
            )
            state.copy(newSince = since, suggested = emptyList(), catalog = catalog, categoryId = if (known) state.categoryId else TitleCatalog.RECENT_ID)
        }
        // La Home è già a schermo: ciò che resta da preparare si fa dopo, in background.
        viewModelScope.launch(Dispatchers.Default) { catalog.warmUp() }
    }

    /** Dopo un cambio nelle impostazioni, senza riscaricare. */
    /** Cancella il punto raggiunto in tutti i film. */
    fun clearProgress() {
        val account = credentials ?: return
        store.clear(account)
        subtitles.clear(account)
        _state.update { it.copy(progress = emptyMap()) }
    }

    fun applySettings() {
        closeAll()
        rebuildJob?.cancel()
        rebuildJob = viewModelScope.launch { buildCatalog() }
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
                completeFromVersions(account, catalog, movie.id, needsTrailer = info.trailer == null)
            } catch (e: XtreamError) {
                updateDetail(movie.id) { it.copy(error = e) }
            }
        }
    }

    /**
     * Dalle schede delle altre versioni, una alla volta: la qualità di quelle che non la dichiarano
     * e il trailer, se manca. Se una non risponde si passa oltre.
     */
    private suspend fun completeFromVersions(
        account: XtreamCredentials,
        catalog: TitleCatalog<Movie>,
        movieId: Int,
        needsTrailer: Boolean,
    ) {
        val versions = _state.value.details.lastOrNull { it.movie.id == movieId }?.versions.orEmpty()
        var searching = needsTrailer
        versions.forEachIndexed { index, version ->
            val needsQuality = version.id !in _state.value.qualities && catalog.quality(version) == null
            if (!needsQuality && !(searching && index < Trailer.MAX_VERSIONS)) return@forEachIndexed
            try {
                val info = client.movieInfo(account, version.id)
                if (needsQuality) learnQuality(version.id, info)
                val trailer = info.trailer
                if (searching && trailer != null) {
                    searching = false
                    updateDetail(movieId) { it.copy(info = it.info?.copy(trailer = trailer)) }
                }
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

    fun subtitleChoice(id: String): SubtitleChoice? = credentials?.let { subtitles.load(it, id) }

    fun saveSubtitleChoice(id: String, choice: SubtitleChoice) {
        credentials?.let { subtitles.save(it, id, choice) }
    }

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
