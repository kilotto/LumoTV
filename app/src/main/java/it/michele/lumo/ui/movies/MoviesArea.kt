package it.michele.lumo.ui.movies

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import it.michele.lumo.data.xtream.XtreamCredentials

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
        playing != null -> MoviePlayerScreen(
            credentials = credentials,
            playing = playing,
            onProgress = { position, duration -> viewModel.saveProgress(playing.movie.id, position, duration) },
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
        else -> MoviesScreen(
            state = state,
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
