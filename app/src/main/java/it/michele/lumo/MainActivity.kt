package it.michele.lumo

import android.os.Bundle
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import it.michele.lumo.data.library.Resume
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.ui.components.rememberNow
import it.michele.lumo.ui.home.HomeOpen
import it.michele.lumo.ui.home.HomeSpot
import it.michele.lumo.ui.home.homeRows
import it.michele.lumo.ui.library.LibraryViewModel
import it.michele.lumo.ui.library.SavedActions
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import it.michele.lumo.ui.live.LiveArea
import it.michele.lumo.ui.live.LiveViewModel
import it.michele.lumo.ui.live.ReplayScreen
import it.michele.lumo.ui.movies.MoviesArea
import it.michele.lumo.ui.movies.MoviesViewModel
import it.michele.lumo.ui.series.SeriesArea
import it.michele.lumo.ui.series.SeriesViewModel
import it.michele.lumo.ui.guide.GuideScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import it.michele.lumo.ui.AppViewModel
import it.michele.lumo.ui.Screen
import it.michele.lumo.ui.home.HomeScreen
import it.michele.lumo.ui.home.Section
import it.michele.lumo.ui.settings.AccountScreen
import it.michele.lumo.ui.login.LoginScreen
import it.michele.lumo.ui.theme.LumoTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()
    private val liveViewModel: LiveViewModel by viewModels()
    private val moviesViewModel: MoviesViewModel by viewModels()
    private val seriesViewModel: SeriesViewModel by viewModels()
    private val libraryViewModel: LibraryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LumoTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    // Sfondo più scuro di campi e pulsanti, che altrimenti non si distinguono.
                    colors = SurfaceDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                ) {
                    val screen by viewModel.screen.collectAsStateWithLifecycle()
                    when (val current = screen) {
                        Screen.Starting -> Unit
                        is Screen.Login -> LoginScreen(
                            state = current,
                            onLogin = viewModel::login,
                            onCancel = viewModel::cancelLogin,
                            onClose = viewModel::closeEditing,
                        )
                        is Screen.Home -> Signed(current)
                    }
                }
            }
        }
    }

    /** Dopo l'accesso: la Home e da lì le sezioni. */
    @Composable
    private fun Signed(home: Screen.Home) {
        var section by rememberSaveable { mutableStateOf<Section?>(null) }
        var lastSection by rememberSaveable { mutableStateOf(Section.LIVE) }
        // La sezione è stata aperta da un riquadro della Home, non dal suo pulsante.
        var fromHome by rememberSaveable { mutableStateOf(false) }
        // Il video è partito direttamente dalla Home: alla chiusura si torna lì.
        var direct by rememberSaveable { mutableStateOf(false) }
        // Passato senza leggerlo qui: spostare il focus nella Home non deve ricalcolarne le righe.
        val spot = remember { mutableStateOf<HomeSpot?>(null) }
        val homeColumn = rememberLazyListState()
        val scope = rememberCoroutineScope()

        fun goHome() {
            fromHome = false
            direct = false
            section = null
        }
        fun open(target: Section) {
            lastSection = target
            fromHome = false
            direct = false
            liveViewModel.backToList()
            moviesViewModel.closeAll()
            seriesViewModel.closeAll()
            section = target
        }

        val library by libraryViewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(home.credentials) { libraryViewModel.load(home.credentials) }
        LaunchedEffect(home.credentials, library.favorites) {
            liveViewModel.setFavorites(library.ids(SavedList.FAVORITES, SavedKind.CHANNEL))
        }
        val actions = SavedActions(
            library,
            toggleFavorite = libraryViewModel::toggleFavorite,
            toggleWatchlist = libraryViewModel::toggleWatchlist,
            setWatched = { item, watched ->
                moviesViewModel.setWatched(item.id, watched)
                libraryViewModel.setWatched(item, watched)
            },
            moveFavorite = libraryViewModel::moveFavorite,
            restoreFavorites = libraryViewModel::restoreFavorites,
        )

        // Finché l'abbonamento non è verificato si vede lo stato della connessione.
        if (home.account == null || section == Section.SETTINGS) {
            BackHandler(enabled = home.account != null) { goHome() }
            AccountScreen(
                state = home,
                onHome = ::goHome,
                onRefresh = viewModel::refresh,
                onEdit = viewModel::editCredentials,
                onLogout = {
                    goHome()
                    viewModel.logout()
                },
            )
            return
        }
        if (section == Section.MOVIES) {
            val movies by moviesViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(home.credentials) { moviesViewModel.load(home.credentials) }
            MoviesArea(
                home.credentials, movies, moviesViewModel, actions,
                onWatched = libraryViewModel::movieWatched,
                fromHome = fromHome,
                direct = direct,
                onHome = ::goHome,
            )
            return
        }
        if (section == Section.SERIES) {
            val series by seriesViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(home.credentials) { seriesViewModel.load(home.credentials) }
            SeriesArea(
                home.credentials, series, seriesViewModel, actions,
                onWatched = ::seriesWatched,
                onUnwatched = { libraryViewModel.setWatched(Saved(SavedKind.SERIES, it), false) },
                onCompleted = { libraryViewModel.setWatched(Saved(SavedKind.SERIES, it), true) },
                fromHome = fromHome,
                direct = direct,
                onHome = ::goHome,
            )
            return
        }
        if (section == null) {
            val live by liveViewModel.state.collectAsStateWithLifecycle()
            val movies by moviesViewModel.state.collectAsStateWithLifecycle()
            val series by seriesViewModel.state.collectAsStateWithLifecycle()
            // Un catalogo alla volta: alcuni server non gradiscono due richieste insieme.
            LaunchedEffect(home.credentials) {
                liveViewModel.load(home.credentials)?.join()
                moviesViewModel.load(home.credentials)?.join()
                seriesViewModel.load(home.credentials)?.join()
            }
            val opener = object : HomeOpen {
                private fun show(target: Section, playNow: Boolean) {
                    fromHome = true
                    direct = playNow
                    section = target
                }

                override fun channel(channel: Channel, inFavorites: Boolean) {
                    liveViewModel.watchFromHome(channel.id, inFavorites)
                    show(Section.LIVE, playNow = true)
                }

                override fun replay(channel: Channel, programme: Programme, fromMillis: Long) {
                    liveViewModel.resumeReplay(channel, programme, fromMillis)
                    show(Section.LIVE, playNow = true)
                }

                override fun movie(movie: Movie) {
                    moviesViewModel.open(movie)
                    show(Section.MOVIES, playNow = false)
                }

                override fun resumeMovie(movie: Movie) {
                    moviesViewModel.open(movie)
                    moviesViewModel.play(fromStart = false)
                    show(Section.MOVIES, playNow = true)
                }

                override fun series(series: Series) {
                    seriesViewModel.open(series)
                    show(Section.SERIES, playNow = false)
                }

                override fun resumeSeries(series: Series, episodeId: String) {
                    seriesViewModel.openAndPlay(series, episodeId)
                    show(Section.SERIES, playNow = true)
                }
            }
            val now = rememberNow()
            val rows = remember(live.catalog, movies.catalog, movies.progress, series.catalog, library, now) {
                homeRows(
                    live = live.catalog,
                    movies = movies.catalog,
                    movieProgress = movies.progress,
                    series = series.catalog,
                    actions = actions,
                    open = opener,
                    remove = libraryViewModel::remove,
                    now = now,
                )
            }
            val error = live.error ?: movies.error ?: series.error
            HomeScreen(
                rows = rows,
                loading = live.catalog == null || movies.catalog == null || series.catalog == null,
                error = error,
                focused = lastSection,
                spot = spot,
                column = homeColumn,
                onOpen = ::open,
                onRetry = {
                    scope.launch {
                        if (liveViewModel.state.value.error != null) {
                            liveViewModel.reload()
                            liveViewModel.load(home.credentials)?.join()
                        }
                        if (moviesViewModel.state.value.error != null) {
                            moviesViewModel.reload()
                            moviesViewModel.load(home.credentials)?.join()
                        }
                        if (seriesViewModel.state.value.error != null) seriesViewModel.reload()
                    }
                },
            )
            return
        }

        val live by liveViewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(home.credentials) { liveViewModel.load(home.credentials) }
        val replay = live.replay
        // Tornati alla lista, lo schermo intero successivo non riporta più alla Home.
        LaunchedEffect(live.fullscreen, live.replay) {
            if (!live.fullscreen && live.replay == null) direct = false
        }
        val guide: @Composable (Boolean) -> Unit = { fromFullscreen ->
            live.guide?.let {
                GuideScreen(
                    guide = it,
                    onFocus = liveViewModel::focusProgramme,
                    onReplay = liveViewModel::startReplay,
                    onLive = liveViewModel::watchGuideChannel,
                    onRetry = liveViewModel::loadGuide,
                    onClose = liveViewModel::closeGuide,
                    fromFullscreen = fromFullscreen,
                )
            }
        }
        if (replay != null) {
            ReplayScreen(
                credentials = home.credentials,
                replay = replay,
                serverTimeZone = home.account.serverTimeZone,
                onExit = {
                    val leave = direct
                    liveViewModel.stopReplay()
                    if (leave) goHome()
                },
                onStop = liveViewModel::backToList,
                onProgress = { position, finished ->
                    libraryViewModel.replayWatched(replay.channel.id, replay.programme, position, finished)
                },
            )
        } else {
            LiveArea(
                credentials = home.credentials,
                state = live,
                viewModel = liveViewModel,
                guide = guide,
                onHome = ::goHome,
                actions = actions,
                onWatched = libraryViewModel::channelWatched,
                direct = direct,
            )
        }
    }

    /** "Continua a guardare" segue ciò che la scheda della serie proporrebbe adesso. */
    private fun seriesWatched() {
        val state = seriesViewModel.state.value
        val detail = state.details.lastOrNull() ?: return
        val info = detail.info ?: return
        val resume = Resume.of(info.episodes, state.progress, state.lastEpisodes[detail.series.id])
        libraryViewModel.seriesWatched(detail.series.id, resume, state.progress)
    }
}
