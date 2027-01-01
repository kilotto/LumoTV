package it.michele.lumo.ui.series

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import it.michele.lumo.data.library.WatchProgress
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.catalog.EpisodeTitles
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.xtream.Episode
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.player.episodeUrl
import it.michele.lumo.ui.posters.BrowserTexts
import it.michele.lumo.ui.posters.PosterBrowser
import it.michele.lumo.ui.posters.rememberBrowserSearch
import it.michele.lumo.data.catalog.CatalogSearch
import it.michele.lumo.ui.video.PlayingVideo
import it.michele.lumo.ui.video.VideoPlayerScreen
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.ui.library.SavedActions

/** La sezione Serie: griglia, scheda e player. Lo scorrimento della griglia resta qui tra l'una e l'altra. */
@Composable
fun SeriesArea(
    credentials: XtreamCredentials,
    state: SeriesState,
    viewModel: SeriesViewModel,
    actions: SavedActions,
    /** Aggiorna "Continua a guardare" con lo stato attuale della serie aperta. */
    onWatched: () -> Unit,
    /** Un episodio segnato come non visto: la serie non è più completata. */
    onUnwatched: (seriesId: Int) -> Unit,
    /** La serie risulta vista per intero. */
    onCompleted: (seriesId: Int) -> Unit,
    /** La scheda è stata aperta dalla Home: chiudendola si torna lì. */
    fromHome: Boolean,
    /** L'episodio è partito direttamente dalla Home: chiudendo il player si torna lì. */
    direct: Boolean,
    onHome: () -> Unit,
) {
    val categories = state.catalog?.categories.orEmpty()
    val categoryIndex = categories.indexOfFirst { it.id == state.categoryId }.coerceAtLeast(0)
    val categoryState = rememberLazyListState((categoryIndex - 3).coerceAtLeast(0))
    val gridState = rememberLazyGridState()

    // Cerca in tutte le serie; il testo resta mentre si guarda una scheda.
    val search = rememberBrowserSearch(
        state.catalog,
        pick = { index, query -> index.search(query, 300).series },
        build = { CatalogSearch(emptyList(), emptyList(), it) },
    )
    // Come in Film: si ricalcolano entrando; mentre sono a schermo i titoli escono soltanto.
    val showingSuggested = state.categoryId == TitleCatalog.SUGGESTED_ID
    LaunchedEffect(state.catalog) { viewModel.refreshSuggestions(actions.library) }
    LaunchedEffect(actions.library, showingSuggested) {
        if (!showingSuggested || state.suggested.isEmpty()) viewModel.refreshSuggestions(actions.library)
    }
    val suggested = remember(state.suggested, actions.library) {
        val hidden = actions.library.notSuggested(SavedKind.SERIES)
        state.suggested.filter { it !in hidden }
    }
    val playing = state.playing
    val detail = state.details.lastOrNull()
    // Vale anche per le serie finite prima che ci fosse l'elenco: bastano gli episodi e i punti salvati.
    val episodes = detail?.info?.episodes.orEmpty()
    val completed = episodes.isNotEmpty() && episodes.all { state.progress[it.id]?.finished == true }
    LaunchedEffect(detail?.series?.id, completed) {
        if (completed) detail?.let { onCompleted(it.series.id) }
    }
    when {
        playing != null && detail != null -> {
            val episode = playing.episode
            VideoPlayerScreen(
                video = PlayingVideo(
                    id = episode.id,
                    isEpisode = true,
                    title = MovieTitles.split(detail.series.name).first,
                    subtitle = episodeLabel(detail.series, episode),
                    plot = episode.plot,
                    address = episodeUrl(credentials, episode.id, episode.ext),
                    startMillis = playing.startMillis,
                    durationMillis = (episode.durationSeconds ?: 0) * 1000,
                    subtitles = viewModel.subtitleChoice(episode.id),
                ),
                onProgress = { id, position, duration ->
                    if (viewModel.saveProgress(id, position, duration)) onWatched()
                },
                onExit = { if (direct) onHome() else viewModel.stopPlaying() },
                onSubtitleChoice = viewModel::saveSubtitleChoice,
                next = state.next?.let { episodeLabel(detail.series, it) },
                onNext = viewModel::playNext,
            )
        }
        detail != null && state.catalog != null -> key(detail.series.id) {
            SeriesDetailScreen(
                detail = detail,
                catalog = state.catalog,
                progress = state.progress,
                lastEpisode = state.lastEpisodes[detail.series.id],
                actions = actions,
                onSeason = viewModel::selectSeason,
                onPlay = viewModel::play,
                onMarkWatched = { episode, upToHere ->
                    viewModel.markWatched(episode, upToHere)
                    onWatched()
                },
                onMarkUnwatched = {
                    viewModel.markUnwatched(it)
                    onUnwatched(detail.series.id)
                    onWatched()
                },
                onOpen = viewModel::openRelated,
                onRetry = viewModel::loadDetail,
                onEpisodeShown = viewModel::episodeShown,
                onDismiss = { actions.dismiss(Saved(SavedKind.SERIES, detail.series.id)) }
                    .takeIf { detail.series.id in suggested },
                onBack = { if (fromHome && state.details.size == 1) onHome() else viewModel.closeDetail() },
            )
        }
        else -> PosterBrowser(
            catalog = state.catalog,
            error = state.error,
            texts = BrowserTexts(
                "Serie TV",
                { "$it serie" },
                "Carico le serie…",
                "Nessuna serie disponibile",
                "Ancora nessuna serie completata. Ci finisce quando ne hai visti tutti gli episodi.",
                if (state.suggesting) {
                    "Preparo i suggerimenti…"
                } else {
                    "Ancora nessun suggerimento. Aggiungi qualche serie ai preferiti: ne proporremo di simili."
                },
                showCategory = false,
            ),
            categoryId = state.categoryId,
            lastId = state.lastSeriesId,
            progressOf = {
                WatchProgress.WATCHED.takeIf { _ -> Saved(SavedKind.SERIES, it.id) in actions.library.watched }
            },
            qualityOf = { state.catalog?.quality(it) },
            categoryState = categoryState,
            gridState = gridState,
            onCategory = viewModel::selectCategory,
            onOpen = viewModel::open,
            onLeaveGrid = viewModel::forgetSeries,
            onReload = viewModel::reload,
            onHome = onHome,
            favorites = actions.library.ids(SavedList.FAVORITES, SavedKind.SERIES),
            watchlist = actions.library.ids(SavedList.WATCHLIST, SavedKind.SERIES),
            watched = actions.library.ids(SavedList.WATCHED, SavedKind.SERIES),
            suggested = suggested,
            optionsOf = { series, from ->
                val item = Saved(SavedKind.SERIES, series.id)
                if (showingSuggested) actions.suggestionOptions(item) else actions.options(item, from)
            },
            search = search,
        )
    }
}

/** "S1 E3 · Titolo". */
private fun episodeLabel(series: Series, episode: Episode): String =
    "S${episode.season} E${episode.number} · ${EpisodeTitles.clean(episode.name, series.name, episode.number)}"
