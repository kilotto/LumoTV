package it.michele.lumo.ui.movies

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.ui.posters.LocalNewSince
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.player.movieUrl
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

/** La sezione Film: griglia, scheda e player. Lo scorrimento della griglia resta qui tra l'una e l'altra. */
@Composable
fun MoviesArea(
    credentials: XtreamCredentials,
    state: MoviesState,
    viewModel: MoviesViewModel,
    actions: SavedActions,
    onWatched: (movieId: Int, positionMillis: Long, durationMillis: Long) -> Unit,
    /** La scheda è stata aperta dalla Home: chiudendola si torna lì. */
    fromHome: Boolean,
    /** Il film è partito direttamente dalla Home: chiudendo il player si torna lì. */
    direct: Boolean,
    onHome: () -> Unit,
) {
    val categories = state.catalog?.categories.orEmpty()
    val categoryIndex = categories.indexOfFirst { it.id == state.categoryId }.coerceAtLeast(0)
    val categoryState = rememberLazyListState((categoryIndex - 3).coerceAtLeast(0))
    val gridState = rememberLazyGridState()

    // Cerca in tutti i film; il testo resta mentre si guarda una scheda.
    val search = rememberBrowserSearch(
        state.catalog,
        pick = { index, query -> index.search(query, 300).movies },
        build = { CatalogSearch(emptyList(), it, emptyList()) },
    )
    val playing = state.playing
    val detail = state.details.lastOrNull()
    val showingRecent = playing == null && detail == null && state.catalog != null &&
        state.categoryId == TitleCatalog.RECENT_ID
    LaunchedEffect(showingRecent) { if (showingRecent) viewModel.sawRecent() }
    DisposableEffect(Unit) { onDispose { viewModel.leaveMovies() } }
    // I suggerimenti si ricalcolano entrando; mentre sono a schermo i titoli escono soltanto, così
    // l'elenco non cambia sotto il focus.
    val showingSuggested = state.categoryId == TitleCatalog.SUGGESTED_ID
    LaunchedEffect(state.catalog) { viewModel.refreshSuggestions(actions.library) }
    LaunchedEffect(actions.library, showingSuggested) {
        if (!showingSuggested || state.suggested.isEmpty()) viewModel.refreshSuggestions(actions.library)
    }
    val suggested = remember(state.suggested, actions.library) {
        state.suggested.filter { it !in actions.library.notSuggested }
    }
    CompositionLocalProvider(LocalNewSince provides state.newSince) { when {
        playing != null -> VideoPlayerScreen(
            video = PlayingVideo(
                id = "${playing.movie.id}",
                isEpisode = false,
                title = MovieTitles.split(playing.movie.name).first,
                facts = listOfNotNull(
                    MovieTitles.split(playing.movie.name).second,
                    state.qualities[playing.movie.id] ?: state.catalog?.quality(playing.movie),
                ).joinToString("  ·  ").ifEmpty { null },
                plot = state.details.lastOrNull { it.movie.id == playing.movie.id }?.info?.plot,
                address = movieUrl(credentials, playing.movie.id, playing.extension),
                startMillis = playing.startMillis,
                durationMillis = playing.durationMillis,
                subtitles = viewModel.subtitleChoice("${playing.movie.id}"),
            ),
            onProgress = { id, position, duration ->
                viewModel.saveProgress(id.toInt(), position, duration)
                onWatched(id.toInt(), position, duration)
            },
            onExit = { if (direct) onHome() else viewModel.stopPlaying() },
            onSubtitleChoice = viewModel::saveSubtitleChoice,
        )
        detail != null && state.catalog != null -> key(detail.movie.id) {
            MovieDetailScreen(
                detail = detail,
                catalog = state.catalog,
                progress = state.progress[detail.movie.id],
                qualities = state.qualities,
                progressOf = { state.progress[it.id] },
                actions = actions,
                onPlay = viewModel::play,
                onOpen = viewModel::openRelated,
                onRetry = viewModel::loadDetail,
                onDismiss = { actions.dismiss(Saved(SavedKind.MOVIE, detail.movie.id)) }
                    .takeIf { detail.movie.id in suggested },
                onBack = { if (fromHome && state.details.size == 1) onHome() else viewModel.closeDetail() },
            )
        }
        else -> PosterBrowser(
            catalog = state.catalog,
            error = state.error,
            texts = BrowserTexts(
                "Film",
                { "$it film" },
                "Carico i film…",
                "Nessun film disponibile",
                "Ancora nessun film visto. Ci finisce quello che guardi fino in fondo, o che segni con ☰.",
                if (state.suggesting) {
                    "Preparo i suggerimenti…"
                } else {
                    "Ancora nessun suggerimento. Aggiungi qualche film ai preferiti: ne proporremo di simili."
                },
            ),
            categoryId = state.categoryId,
            lastId = state.lastMovieId,
            progressOf = { state.progress[it.id] },
            qualityOf = { state.qualities[it.id] ?: state.catalog?.quality(it) },
            categoryState = categoryState,
            gridState = gridState,
            onCategory = viewModel::selectCategory,
            onOpen = viewModel::open,
            onLeaveGrid = viewModel::forgetMovie,
            onReload = viewModel::reload,
            onHome = onHome,
            favorites = actions.library.ids(SavedList.FAVORITES, SavedKind.MOVIE),
            watchlist = actions.library.ids(SavedList.WATCHLIST, SavedKind.MOVIE),
            watched = actions.library.ids(SavedList.WATCHED, SavedKind.MOVIE),
            suggested = suggested,
            optionsOf = { movie, from ->
                val item = Saved(SavedKind.MOVIE, movie.id)
                if (showingSuggested) actions.suggestionOptions(item) else actions.options(item, from)
            },
            search = search,
        )
    } }
}
