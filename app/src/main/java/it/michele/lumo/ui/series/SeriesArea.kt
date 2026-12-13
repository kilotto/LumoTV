package it.michele.lumo.ui.series

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import it.michele.lumo.data.catalog.EpisodeTitles
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.xtream.Episode
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.player.episodeUrl
import it.michele.lumo.ui.posters.BrowserTexts
import it.michele.lumo.ui.posters.PosterBrowser
import it.michele.lumo.ui.video.PlayingVideo
import it.michele.lumo.ui.video.VideoPlayerScreen

/** La sezione Serie: griglia, scheda e player. Lo scorrimento della griglia resta qui tra l'una e l'altra. */
@Composable
fun SeriesArea(
    credentials: XtreamCredentials,
    state: SeriesState,
    viewModel: SeriesViewModel,
    onHome: () -> Unit,
) {
    val categories = state.catalog?.categories.orEmpty()
    val categoryIndex = categories.indexOfFirst { it.id == state.categoryId }.coerceAtLeast(0)
    val categoryState = rememberLazyListState((categoryIndex - 3).coerceAtLeast(0))
    val gridState = rememberLazyGridState()

    val playing = state.playing
    val detail = state.details.lastOrNull()
    when {
        playing != null && detail != null -> {
            val episode = playing.episode
            VideoPlayerScreen(
                video = PlayingVideo(
                    id = episode.id,
                    isEpisode = true,
                    title = MovieTitles.split(detail.series.name).first,
                    subtitle = episodeLabel(detail.series, episode),
                    address = episodeUrl(credentials, episode.id, episode.ext),
                    startMillis = playing.startMillis,
                    durationMillis = (episode.durationSeconds ?: 0) * 1000,
                ),
                onProgress = viewModel::saveProgress,
                onExit = viewModel::stopPlaying,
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
                onSeason = viewModel::selectSeason,
                onPlay = viewModel::play,
                onMarkWatched = viewModel::markWatched,
                onMarkUnwatched = viewModel::markUnwatched,
                onOpen = viewModel::openRelated,
                onRetry = viewModel::loadDetail,
                onBack = viewModel::closeDetail,
            )
        }
        else -> PosterBrowser(
            catalog = state.catalog,
            error = state.error,
            texts = BrowserTexts("Carico le serie…", "Nessuna serie disponibile"),
            categoryId = state.categoryId,
            lastId = state.lastSeriesId,
            progressOf = { null },
            qualityOf = { state.catalog?.quality(it) },
            categoryState = categoryState,
            gridState = gridState,
            onCategory = viewModel::selectCategory,
            onOpen = viewModel::open,
            onLeaveGrid = viewModel::forgetSeries,
            onReload = viewModel::reload,
            onHome = onHome,
        )
    }
}

/** "S1 E3 · Titolo". */
private fun episodeLabel(series: Series, episode: Episode): String =
    "S${episode.season} E${episode.number} · ${EpisodeTitles.clean(episode.name, series.name, episode.number)}"
