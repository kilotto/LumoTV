package it.michele.lumo.ui.series

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.michele.lumo.data.DeviceSettings
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.isOnline
import it.michele.lumo.data.library.EpisodeStore
import it.michele.lumo.data.library.Library
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.data.recommend.Recommendations
import it.michele.lumo.data.library.SubtitleChoice
import it.michele.lumo.data.library.SubtitleStore
import it.michele.lumo.data.library.Resume
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Episode
import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.data.xtream.Trailer
import it.michele.lumo.data.xtream.SeriesInfo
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

/** Scheda di una serie. [versions] e [similar] arrivano dopo, calcolati sul catalogo. */
data class SeriesDetail(
    val series: Series,
    val info: SeriesInfo? = null,
    val error: XtreamError? = null,
    val versions: List<Series> = emptyList(),
    val similar: List<Series> = emptyList(),
    /** Serie scelta tra versioni o simili: tornando indietro il focus va lì. */
    val focusedRelated: Int? = null,
    /** Stagione a schermo; si fissa quando arrivano gli episodi. */
    val season: Int? = null,
    /** Episodio avviato dalla lista: chiudendo il player il focus torna lì. */
    val focusedEpisode: String? = null,
    /** Episodio su cui portare il focus appena la scheda lo mostra (aperta da "Continua a guardare"). */
    val arrivingEpisode: String? = null,
)

data class PlayingEpisode(val episode: Episode, val startMillis: Long)

data class SeriesState(
    val catalog: TitleCatalog<Series>? = null,
    val error: XtreamError? = null,
    val categoryId: String = TitleCatalog.RECENT_ID,
    /** Serie aperta dalla griglia: chiudendo la scheda il focus torna lì. */
    val lastSeriesId: Int? = null,
    /** Schede aperte una sull'altra (versioni e simili); l'ultima è quella a schermo. */
    val details: List<SeriesDetail> = emptyList(),
    val playing: PlayingEpisode? = null,
    /** Per numero di episodio. */
    val progress: Map<String, WatchProgress> = emptyMap(),
    /** Per numero di serie, l'ultimo episodio guardato o segnato. */
    val lastEpisodes: Map<Int, String> = emptyMap(),
    /** "Suggeriti per te". */
    val suggested: List<Int> = emptyList(),
    /** Il calcolo è in corso: con cataloghi grandi dura parecchi secondi. */
    val suggesting: Boolean = false,
) {
    /** L'episodio che segue quello in riproduzione. */
    val next: Episode?
        get() {
            val episodes = details.lastOrNull()?.info?.episodes ?: return null
            val index = episodes.indexOfFirst { it.id == playing?.episode?.id }
            return if (index < 0) null else episodes.getOrNull(index + 1)
        }
}

class SeriesViewModel(application: Application) : AndroidViewModel(application) {
    private val client = XtreamClient(cache = CatalogCache(application))
    private val store = EpisodeStore(application)
    private val subtitles = SubtitleStore(application, isEpisode = true)
    private val preferences = application.getSharedPreferences("series", Context.MODE_PRIVATE)
    private var credentials: XtreamCredentials? = null
    private var job: Job? = null
    private var detailJob: Job? = null
    private val settings = DeviceSettings(application)
    /** Ciò che ha mandato il server: serve a rifare il catalogo quando cambia un'impostazione. */
    private var source: Pair<List<Category>, List<Series>>? = null
    private var rebuildJob: Job? = null
    private var suggestionJob: Job? = null
    private var suggestedFrom: Triple<TitleCatalog<Series>, List<Int>, Set<Int>>? = null
    /** Cosa fare di un episodio appena arrivano i dettagli (da "Continua a guardare"). */
    private var pending: Pending? = null

    private data class Pending(val seriesId: Int, val episodeId: String, val play: Boolean, val fromStart: Boolean = false)

    private val _state = MutableStateFlow(SeriesState())
    val state: StateFlow<SeriesState> = _state.asStateFlow()

    /** Scarica il catalogo una volta per account. Restituisce lo scaricamento, per chi vuole aspettarlo. */
    fun load(account: XtreamCredentials): Job? {
        if (account == credentials) return job
        credentials = account
        detailJob?.cancel()
        _state.value = SeriesState(
            categoryId = preferences.getString(KEY_CATEGORY, null) ?: TitleCatalog.RECENT_ID,
            progress = store.progress(account),
            lastEpisodes = store.lastEpisodes(account),
        )
        reload()
        return job
    }

    /** Chiude schede e player rimasti aperti da una visita precedente. */
    fun closeAll() {
        detailJob?.cancel()
        pending = null
        _state.update { it.copy(details = emptyList(), playing = null) }
    }

    /** Apre la scheda e, quando ci sono gli episodi, parte da [episodeId]. */
    fun openAndPlay(series: Series, episodeId: String, fromStart: Boolean) {
        open(series)
        pending = Pending(series.id, episodeId, play = true, fromStart)
    }

    /** Apre la scheda e, quando ci sono gli episodi, porta il focus su [episodeId]. */
    fun openAtEpisode(series: Series, episodeId: String) {
        open(series)
        pending = Pending(series.id, episodeId, play = false)
    }

    fun episodeShown() {
        val series = _state.value.details.lastOrNull()?.series ?: return
        updateDetail(series.id) { it.copy(arrivingEpisode = null) }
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
                if (!getApplication<Application>().isOnline() && !client.hasCached(account, "series")) throw XtreamError.NoNetwork
                // Una richiesta alla volta: alcuni server non ne gradiscono due insieme.
                val categories = client.seriesCategories(account, force)
                source = categories to client.series(account, force)
                buildCatalog()
            } catch (e: XtreamError) {
                _state.update { it.copy(error = e) }
            }
        }
    }

    private suspend fun buildCatalog() {
        val (categories, titles) = source ?: return
        val hide = settings.hideSuperHigh
        val adult = settings.hideAdult
        val catalog = withContext(Dispatchers.Default) {
            TitleCatalog.build(
                categories, titles, "Aggiunte di recente", "Tutte le serie", "Completate", hideSuperHigh = hide, hideAdult = adult,
                topRatedName = "Le più votate",
            )
        }
        // Impostazione cambiata nel frattempo: ci pensa la ricostruzione partita con quella nuova.
        if (hide != settings.hideSuperHigh || adult != settings.hideAdult) return
        _state.update { state ->
            val known = catalog.categories.any { it.id == state.categoryId }
            state.copy(catalog = catalog, suggested = emptyList(), categoryId = if (known) state.categoryId else TitleCatalog.RECENT_ID)
        }
        // Il Home è già a schermo: ciò che resta da preparare si fa dopo, in background.
        viewModelScope.launch(Dispatchers.Default) { catalog.warmUp() }
    }

    /** Ricalcola i suggerimenti, se catalogo o gusti sono cambiati dall'ultima volta. */
    fun refreshSuggestions(library: Library) {
        val catalog = _state.value.catalog ?: return
        // Le serie già cominciate non si propongono.
        val excluded = library.notSuggested(SavedKind.SERIES) + _state.value.lastEpisodes.keys
        val from = Triple(catalog, library.ids(SavedList.FAVORITES, SavedKind.SERIES), excluded)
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

    /** Dopo un cambio nelle impostazioni, senza riscaricare. */
    /** Cancella il punto raggiunto in tutti gli episodi. */
    fun clearProgress() {
        val account = credentials ?: return
        store.clear(account)
        subtitles.clear(account)
        _state.update { it.copy(progress = emptyMap(), lastEpisodes = emptyMap()) }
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
    fun open(series: Series) {
        pending = null
        _state.update { it.copy(lastSeriesId = series.id, details = listOf(SeriesDetail(series)), playing = null) }
        loadDetail()
    }

    /** Tornati alle categorie: non c'è più una serie da cui ripartire. */
    fun forgetSeries() = _state.update { it.copy(lastSeriesId = null) }

    /** Da una versione o da una serie simile: la scheda nuova si apre sopra quella attuale. */
    fun openRelated(series: Series) {
        _state.update { state ->
            val current = state.details.lastOrNull() ?: return@update state
            val kept = current.copy(focusedRelated = series.id, focusedEpisode = null)
            state.copy(details = state.details.dropLast(1) + kept + SeriesDetail(series))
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
        val series = _state.value.details.lastOrNull()?.series ?: return
        detailJob?.cancel()
        updateDetail(series.id) { it.copy(error = null) }
        detailJob = viewModelScope.launch {
            val related = launch {
                val started = _state.value.lastEpisodes.keys
                val (versions, similar) = withContext(Dispatchers.Default) {
                    catalog.versions(series) to catalog.similar(series, isWatched = { it in started })
                }
                updateDetail(series.id) { it.copy(versions = versions, similar = similar) }
            }
            try {
                if (!getApplication<Application>().isOnline()) throw XtreamError.NoNetwork
                val info = client.seriesInfo(account, series.id)
                val state = _state.value
                val resume = Resume.of(info.episodes, state.progress, state.lastEpisodes[series.id])
                val wanted = pending?.takeIf { it.seriesId == series.id }
                pending = null
                val episode = info.episodes.firstOrNull { it.id == wanted?.episodeId }
                val shown = episode?.takeIf { wanted?.play == false }
                updateDetail(series.id) {
                    it.copy(
                        info = info,
                        season = shown?.season ?: resume?.episode?.season,
                        focusedEpisode = shown?.id ?: it.focusedEpisode,
                        arrivingEpisode = shown?.id,
                    )
                }
                if (episode != null && wanted?.play == true) {
                    play(episode, wanted.fromStart, fromList = false)
                } else if (info.trailer == null) {
                    related.join()
                    findTrailer(account, series.id)
                }
            } catch (e: XtreamError) {
                updateDetail(series.id) { it.copy(error = e) }
            }
        }
    }

    /** Il trailer può averlo un'altra versione della serie: si chiede una alla volta. */
    private suspend fun findTrailer(account: XtreamCredentials, seriesId: Int) {
        val versions = _state.value.details.lastOrNull { it.series.id == seriesId }?.versions.orEmpty()
        for (version in versions.take(Trailer.MAX_VERSIONS)) {
            val trailer = try {
                client.seriesInfo(account, version.id).trailer
            } catch (e: XtreamError) {
                null
            } ?: continue
            updateDetail(seriesId) { it.copy(info = it.info?.copy(trailer = trailer)) }
            return
        }
    }

    private fun updateDetail(seriesId: Int, change: (SeriesDetail) -> SeriesDetail) = _state.update { state ->
        state.copy(details = state.details.map { if (it.series.id == seriesId) change(it) else it })
    }

    fun selectSeason(season: Int) {
        val series = _state.value.details.lastOrNull()?.series ?: return
        updateDetail(series.id) { it.copy(season = season) }
    }

    /** [fromList] = scelto dalla lista degli episodi, non dal pulsante in alto. */
    fun play(episode: Episode, fromStart: Boolean, fromList: Boolean) {
        val series = _state.value.details.lastOrNull()?.series ?: return
        updateDetail(series.id) { it.copy(focusedEpisode = if (fromList) episode.id else null) }
        _state.update { it.copy(playing = PlayingEpisode(episode, if (fromStart) 0 else it.resumePoint(episode))) }
    }

    fun playNext() {
        val next = _state.value.next ?: return
        val series = _state.value.details.lastOrNull()?.series ?: return
        updateDetail(series.id) {
            it.copy(season = next.season, focusedEpisode = if (it.focusedEpisode != null) next.id else null)
        }
        _state.update { it.copy(playing = PlayingEpisode(next, it.resumePoint(next))) }
    }

    private fun SeriesState.resumePoint(episode: Episode): Long =
        progress[episode.id]?.takeIf { it.resumable }?.positionMillis ?: 0

    fun stopPlaying() = _state.update { it.copy(playing = null) }

    fun subtitleChoice(id: String): SubtitleChoice? = credentials?.let { subtitles.load(it, id) }

    fun saveSubtitleChoice(id: String, choice: SubtitleChoice) {
        credentials?.let { subtitles.save(it, id, choice) }
    }

    /** false se non c'era niente da salvare. */
    fun saveProgress(episodeId: String, positionMillis: Long, durationMillis: Long): Boolean {
        // Uscire subito (per errore o per curiosità) non cancella il punto di prima.
        if (positionMillis < WatchProgress.MIN_MILLIS || durationMillis <= 0) return false
        val value = WatchProgress(positionMillis.coerceAtMost(durationMillis), durationMillis)
        record(listOf(episodeId), value)
        return true
    }

    /** Segna a mano. Con [upToHere] anche tutti quelli che lo precedono. */
    fun markWatched(episode: Episode, upToHere: Boolean) {
        val episodes = _state.value.details.lastOrNull()?.info?.episodes.orEmpty()
        val index = episodes.indexOfFirst { it.id == episode.id }
        if (index < 0) return
        val marked = if (upToHere) episodes.subList(0, index + 1).map { it.id } else listOf(episode.id)
        record(marked, WatchProgress.WATCHED)
    }

    fun markUnwatched(episode: Episode) = forget(episode.id)

    /** Dimentica il punto raggiunto in un episodio. */
    fun forget(episodeId: String) {
        val account = credentials ?: return
        store.save(account, listOf(episodeId), null)
        _state.update { it.copy(progress = it.progress - episodeId) }
    }

    /** Salva il punto di uno o più episodi; l'ultimo diventa quello da cui si riparte. */
    private fun record(episodeIds: List<String>, value: WatchProgress) {
        val account = credentials ?: return
        val series = _state.value.details.lastOrNull()?.series ?: return
        store.save(account, episodeIds, value)
        store.saveLast(account, series.id, episodeIds.last())
        _state.update { state ->
            state.copy(
                progress = state.progress + episodeIds.associateWith { value },
                lastEpisodes = state.lastEpisodes + (series.id to episodeIds.last()),
            )
        }
    }

    private companion object {
        const val KEY_CATEGORY = "category"
    }
}
