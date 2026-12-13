package it.michele.lumo

import android.os.Bundle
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
        fun open(target: Section?) {
            if (target != null) lastSection = target
            section = target
        }

        // Finché l'abbonamento non è verificato si vede lo stato della connessione.
        if (home.account == null || section == Section.SETTINGS) {
            BackHandler(enabled = home.account != null) { open(null) }
            AccountScreen(
                state = home,
                onHome = { open(null) },
                onRefresh = viewModel::refresh,
                onEdit = viewModel::editCredentials,
                onLogout = {
                    open(null)
                    viewModel.logout()
                },
            )
            return
        }
        if (section == Section.MOVIES) {
            val movies by moviesViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(home.credentials) { moviesViewModel.load(home.credentials) }
            MoviesArea(home.credentials, movies, moviesViewModel, onHome = { open(null) })
            return
        }
        if (section == Section.SERIES) {
            val series by seriesViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(home.credentials) { seriesViewModel.load(home.credentials) }
            SeriesArea(home.credentials, series, seriesViewModel, onHome = { open(null) })
            return
        }
        if (section != Section.LIVE) {
            HomeScreen(focused = lastSection, onOpen = ::open)
            return
        }

        val live by liveViewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(home.credentials) { liveViewModel.load(home.credentials) }
        val replay = live.replay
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
                onExit = liveViewModel::stopReplay,
                onStop = liveViewModel::backToList,
            )
        } else {
            LiveArea(
                credentials = home.credentials,
                state = live,
                viewModel = liveViewModel,
                guide = guide,
                onHome = { open(null) },
            )
        }
    }
}
