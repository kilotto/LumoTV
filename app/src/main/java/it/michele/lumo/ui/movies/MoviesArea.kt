package it.michele.lumo.ui.movies

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.player.movieUrl
import it.michele.lumo.ui.posters.BrowserTexts
import it.michele.lumo.ui.posters.PosterBrowser
import it.michele.lumo.ui.video.PlayingVideo
import it.michele.lumo.ui.video.VideoPlayerScreen

/** La sezione Film: griglia, scheda e player. Lo scorrimento della griglia resta qui tra l'una e l'altra. */
@Composable
fun MoviesArea(
    credentials: XtreamCredentials,
    state: MoviesState,
    viewModel: MoviesViewModel,
    onHome: () -> Unit,
) {
    val categories = state.catalog?.categories.orEmpty()
    val categoryIndex = categories.indexOfFirst { it.id == state.categoryId }.coerceAtLeast(0)
    val categoryState = rememberLazyListState((categoryIndex - 3).coerceAtLeast(0))
    val gridState = rememberLazyGridState()

    val playing = state.playing
    val detail = state.details.lastOrNull()
    when {
        playing != null -> VideoPlayerScreen(
            video = PlayingVideo(
                id = "${playing.movie.id}",
                isEpisode = false,
                title = MovieTitles.split(playing.movie.name).first,
                address = movieUrl(credentials, playing.movie.id, playing.extension),
                startMillis = playing.startMillis,
                durationMillis = playing.durationMillis,
            ),
            onProgress = { id, position, duration -> viewModel.saveProgress(id.toInt(), position, duration) },
            onExit = viewModel::stopPlaying,
        )
        detail != null && state.catalog != null -> key(detail.movie.id) {
            MovieDetailScreen(
                detail = detail,
                catalog = state.catalog,
                progress = state.progress[detail.movie.id],
                qualities = state.qualities,
                onPlay = viewModel::play,
                onOpen = viewModel::openRelated,
                onRetry = viewModel::loadDetail,
                onBack = viewModel::closeDetail,
            )
        }
        else -> PosterBrowser(
            catalog = state.catalog,
            error = state.error,
            texts = BrowserTexts("Carico i film…", "Nessun film disponibile"),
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
        )
    }
}
