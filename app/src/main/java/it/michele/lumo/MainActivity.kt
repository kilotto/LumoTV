package it.michele.lumo

import android.os.Bundle
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import it.michele.lumo.data.library.Continuing
import it.michele.lumo.data.library.Resume
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.ui.components.rememberNow
import it.michele.lumo.ui.home.HomeCards
import it.michele.lumo.ui.home.HomeOpen
import it.michele.lumo.ui.search.SearchScreen
import it.michele.lumo.ui.search.SearchViewModel
import it.michele.lumo.ui.search.searchRows
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.ui.home.HomeSpot
import it.michele.lumo.ui.home.homeRows
import it.michele.lumo.ui.library.LibraryViewModel
import it.michele.lumo.ui.library.SavedActions
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.key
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
import it.michele.lumo.data.catalog.LiveCatalog
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.ui.guide.GuideCategory
import it.michele.lumo.ui.guide.GuideScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import it.michele.lumo.ui.components.LoadingPanel
import it.michele.lumo.ui.components.LumoButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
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
import it.michele.lumo.ui.settings.CatalogSettings
import it.michele.lumo.ui.settings.LibrarySettings
import it.michele.lumo.ui.settings.SettingsScreen
import it.michele.lumo.ui.login.LoginScreen
import it.michele.lumo.ui.theme.LumoTheme
import it.michele.lumo.ui.update.UpdateScreen
import it.michele.lumo.ui.update.UpdateState
import it.michele.lumo.ui.update.UpdateViewModel
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()
    private val liveViewModel: LiveViewModel by viewModels()
    private val moviesViewModel: MoviesViewModel by viewModels()
    private val seriesViewModel: SeriesViewModel by viewModels()
    private val libraryViewModel: LibraryViewModel by viewModels()
    private val searchViewModel: SearchViewModel by viewModels()
    private val updateViewModel: UpdateViewModel by viewModels()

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
                    val update by updateViewModel.ui.collectAsStateWithLifecycle()
                    // La schermata dell'aggiornamento prende il posto del resto (così il focus non finisce sotto);
                    // lo stato di ciò che c'era sotto si conserva.
                    val showUpdate = update.visible && (screen as? Screen.Home)?.account != null
                    val holder = rememberSaveableStateHolder()
                    LaunchedEffect(showUpdate) {
                        // Nessuno stream aperto mentre si scarica (una sola connessione).
                        if (showUpdate) {
                            liveViewModel.backToList()
                            moviesViewModel.closeAll()
                            seriesViewModel.closeAll()
                        }
                    }
                    LaunchedEffect(update.state is UpdateState.Downloaded) {
                        if (update.state is UpdateState.Downloaded) updateViewModel.install(this@MainActivity)
                    }
                    if (showUpdate) {
                        UpdateScreen(
                            state = update.state,
                            currentVersion = remember { currentVersionName() },
                            onDownload = updateViewModel::download,
                            onDismiss = updateViewModel::dismiss,
                            onInstall = { updateViewModel.install(this@MainActivity) },
                            onOpenPermission = { updateViewModel.openPermissionSettings(this@MainActivity) },
                            mandatory = update.mandatory,
                            onQuit = { finish() },
                        )
                    } else holder.SaveableStateProvider("main") {
                        when (val current = screen) {
                            Screen.Starting -> Unit
                            is Screen.Login -> LoginScreen(
                                state = current,
                                onLogin = viewModel::login,
                                onCancel = viewModel::cancelLogin,
                                onClose = viewModel::closeEditing,
                            )
                            is Screen.Home -> Signed(current, update.state)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateViewModel.onResume(this)
    }

    private fun currentVersionName() = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

    /** Dopo l'accesso: la Home e da lì le sezioni. */
    @Composable
    private fun Signed(home: Screen.Home, update: UpdateState) {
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
        // La sezione è stata aperta da un risultato della Ricerca: si torna lì invece che alla Home.
        var fromSearch by rememberSaveable { mutableStateOf(false) }
        val searchSpot = remember { mutableStateOf<HomeSpot?>(null) }
        val searchColumn = rememberLazyListState()
        // Scelta la guida dalla barra: si apre quando ci sono i canali.
        var guidePending by rememberSaveable { mutableStateOf(false) }

        fun goHome() {
            guidePending = false
            fromHome = false
            direct = false
            fromSearch = false
            section = null
        }
        /** Si chiude ciò che era stato aperto dalla Home o dalla Ricerca. */
        fun leave() {
            if (fromSearch) {
                fromHome = false
                direct = false
                fromSearch = false
                section = Section.SEARCH
            } else {
                goHome()
            }
        }
        fun open(target: Section) {
            lastSection = target
            fromHome = false
            direct = false
            fromSearch = false
            if (target == Section.SEARCH) searchSpot.value = null
            liveViewModel.backToList()
            moviesViewModel.closeAll()
            seriesViewModel.closeAll()
            guidePending = target == Section.GUIDE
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
            dismiss = libraryViewModel::dismiss,
        )

        // Finché il catalogo della sezione scelta non c'è, si resta sulla Home con il messaggio sopra.
        val waiting = waitingFor(section.takeIf { home.account != null }, home.credentials)

        // I suggerimenti si ricalcolano fuori dalla Home, così la riga non cambia sotto il focus.
        // In Film ci pensa la sezione, per lo stesso motivo.
        LaunchedEffect(section, library, waiting) {
            if (section != null && section != Section.MOVIES && waiting == null) moviesViewModel.refreshSuggestions(library)
        }

        val opener = object : HomeOpen {
            private fun show(target: Section, playNow: Boolean) {
                fromSearch = section == Section.SEARCH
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

            override fun resumeMovie(movie: Movie, fromStart: Boolean) {
                moviesViewModel.open(movie)
                moviesViewModel.play(fromStart)
                show(Section.MOVIES, playNow = true)
            }

            override fun series(series: Series) {
                seriesViewModel.open(series)
                show(Section.SERIES, playNow = false)
            }

            override fun resumeSeries(series: Series, episodeId: String, fromStart: Boolean) {
                seriesViewModel.openAndPlay(series, episodeId, fromStart)
                show(Section.SERIES, playNow = true)
            }

            override fun seriesEpisode(series: Series, episodeId: String) {
                seriesViewModel.openAtEpisode(series, episodeId)
                show(Section.SERIES, playNow = false)
            }
        }

        // All'avvio, mentre si verifica l'abbonamento: il pulsante tiene il focus se il server non risponde.
        if (home.account == null && home.loading) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            Box(Modifier.fillMaxSize()) {
                LoadingPanel("Connessione in corso…", Modifier.align(Alignment.Center)) {
                    LumoButton("Modifica dati", viewModel::editCredentials, Modifier.focusRequester(focus))
                }
            }
            return
        }

        // Se la verifica non riesce si va all'account, con l'errore.
        if (home.account == null || section == Section.SETTINGS) {
            BackHandler(enabled = home.account != null) { goHome() }
            val live by liveViewModel.state.collectAsStateWithLifecycle()
            val settingsMovies by moviesViewModel.state.collectAsStateWithLifecycle()
            val settingsSeries by seriesViewModel.state.collectAsStateWithLifecycle()
            SettingsScreen(
                state = home,
                onRefresh = viewModel::refresh,
                onEdit = viewModel::editCredentials,
                onLogout = {
                    goHome()
                    viewModel.logout()
                },
                update = update,
                onCheckUpdate = updateViewModel::checkNow,
                onOpenUpdate = updateViewModel::open,
                catalog = CatalogSettings(
                    hideSuperHigh = live.hideSuperHigh,
                    onHideSuperHigh = { hide ->
                        liveViewModel.setHideSuperHigh(hide)
                        moviesViewModel.applySettings()
                        seriesViewModel.applySettings()
                    },
                    hideAdult = live.hideAdult,
                    onHideAdult = { hide ->
                        liveViewModel.setHideAdult(hide)
                        moviesViewModel.applySettings()
                        seriesViewModel.applySettings()
                    },
                    channelCount = live.catalog?.channels(LiveCatalog.ALL_ID)?.size ?: 0,
                    movieCount = settingsMovies.catalog?.titlesIn(TitleCatalog.ALL_ID)?.size ?: 0,
                    seriesCount = settingsSeries.catalog?.titlesIn(TitleCatalog.ALL_ID)?.size ?: 0,
                    hiddenChannels = live.catalog?.hidden.orEmpty(),
                    onShowChannel = liveViewModel::showChannel,
                    onShowAllChannels = liveViewModel::showAllChannels,
                    hiddenCategories = live.catalog?.hiddenCategories.orEmpty(),
                    onShowCategory = liveViewModel::showCategory,
                    onShowAllCategories = liveViewModel::showAllCategories,
                    onReload = { home.credentials?.let { scope.launch { refreshCatalogs(it) } } },
                ),
                library = LibrarySettings(
                    unwatchedFavorites = library.unwatchedFavorites,
                    onMoveUnwatched = libraryViewModel::moveUnwatchedFavoritesToWatchlist,
                    onClearHistory = {
                        libraryViewModel.clearHistory()
                        moviesViewModel.clearProgress()
                        seriesViewModel.clearProgress()
                    },
                ),
            )
            return
        }
        if (section == Section.MOVIES && waiting == null) {
            val movies by moviesViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(home.credentials) { moviesViewModel.load(home.credentials) }
            MoviesArea(
                home.credentials, movies, moviesViewModel, actions,
                onWatched = libraryViewModel::movieWatched,
                fromHome = fromHome,
                direct = direct,
                onHome = ::leave,
            )
            return
        }
        if (section == Section.SERIES && waiting == null) {
            val series by seriesViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(home.credentials) { seriesViewModel.load(home.credentials) }
            SeriesArea(
                home.credentials, series, seriesViewModel, actions,
                onWatched = ::seriesWatched,
                onUnwatched = { libraryViewModel.setWatched(Saved(SavedKind.SERIES, it), false) },
                onCompleted = { libraryViewModel.setWatched(Saved(SavedKind.SERIES, it), true) },
                fromHome = fromHome,
                direct = direct,
                onHome = ::leave,
            )
            return
        }
        if (section == Section.SEARCH) {
            val live by liveViewModel.state.collectAsStateWithLifecycle()
            val movies by moviesViewModel.state.collectAsStateWithLifecycle()
            val series by seriesViewModel.state.collectAsStateWithLifecycle()
            val search by searchViewModel.state.collectAsStateWithLifecycle()
            LoadCatalogs(home.credentials)
            LaunchedEffect(home.credentials, live.catalog, movies.catalog, series.catalog) {
                searchViewModel.setCatalogs(home.credentials, live.catalog, movies.catalog, series.catalog)
            }
            val rows = remember(search.results, movies.progress, library, movies.newSince) {
                val cards = HomeCards(movies.catalog, movies.progress, series.catalog, actions, opener, movies.newSince)
                searchRows(search.results, cards)
            }
            SearchScreen(
                query = search.query,
                answered = search.results.query,
                rows = rows,
                loading = live.catalog == null || movies.catalog == null || series.catalog == null,
                error = live.error ?: movies.error ?: series.error,
                spot = searchSpot,
                column = searchColumn,
                epg = live.epg,
                loadEpg = liveViewModel::loadNowNext,
                onQuery = searchViewModel::setQuery,
                onRetry = { scope.launch { retryCatalogs(home.credentials) } },
                onBack = ::goHome,
            )
            return
        }
        if (section == null || waiting != null) {
            val live by liveViewModel.state.collectAsStateWithLifecycle()
            val movies by moviesViewModel.state.collectAsStateWithLifecycle()
            val series by seriesViewModel.state.collectAsStateWithLifecycle()
            LoadCatalogs(home.credentials)
            // Entrando: il catalogo dei film può essere appena arrivato. Finché la riga non c'è si può
            // calcolare anche qui, per esempio dopo il primo preferito.
            LaunchedEffect(movies.catalog) { moviesViewModel.refreshSuggestions(libraryViewModel.state.value) }
            LaunchedEffect(library) { if (movies.suggested.isEmpty()) moviesViewModel.refreshSuggestions(library) }
            val now = rememberNow()
            val rows = remember(
                live.catalog, movies.catalog, movies.progress, movies.suggested, series.catalog, library, now, movies.newSince,
            ) {
                homeRows(
                    live = live.catalog,
                    movies = movies.catalog,
                    movieProgress = movies.progress,
                    series = series.catalog,
                    actions = actions,
                    open = opener,
                    remove = { entry ->
                        libraryViewModel.remove(entry.key)
                        // Si riparte da zero: via anche il punto. Il Replay lo tiene nella voce stessa.
                        when (entry) {
                            is Continuing.Film -> moviesViewModel.setWatched(entry.movieId, false)
                            is Continuing.Show -> seriesViewModel.forget(entry.episodeId)
                            is Continuing.Replay -> Unit
                        }
                    },
                    suggested = movies.suggested,
                    dismiss = { libraryViewModel.dismiss(Saved(SavedKind.MOVIE, it)) },
                    now = now,
                    newSince = movies.newSince,
                )
            }
            val error = live.error ?: movies.error ?: series.error
            // Con il messaggio sopra, la Home sotto non risponde: vale solo Indietro.
            Box(Modifier.fillMaxSize().onPreviewKeyEvent { waiting != null && it.key != Key.Back }) {
                HomeScreen(
                    allRows = rows,
                    loading = waiting == null &&
                        (live.catalog == null || movies.catalog == null || series.catalog == null),
                    error = error,
                    focused = lastSection,
                    spot = spot,
                    column = homeColumn,
                    onOpen = ::open,
                    onRetry = { scope.launch { retryCatalogs(home.credentials) } },
                    onRefresh = { scope.launch { refreshCatalogs(home.credentials) } },
                    epg = live.epg,
                    loadEpg = liveViewModel::loadNowNext,
                    onQuit = ::finish,
                )
                if (waiting != null) {
                    BackHandler { goHome() }
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))) {
                        LoadingPanel(waiting, Modifier.align(Alignment.Center))
                    }
                }
            }
            return
        }

        val live by liveViewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(home.credentials) { liveViewModel.load(home.credentials) }
        if (guidePending) {
            LaunchedEffect(Unit) {
                liveViewModel.openGuideFromHome()
                guidePending = false
            }
            return
        }
        val replay = live.replay
        // Tornati alla lista, lo schermo intero successivo non riporta più alla Home.
        LaunchedEffect(live.fullscreen, live.replay) {
            if (!live.fullscreen && live.replay == null) {
                direct = false
                fromSearch = false
            }
        }
        val guide: @Composable (Boolean) -> Unit = { hasVideo ->
            live.guide?.let {
                GuideScreen(
                    guide = it,
                    onMove = liveViewModel::moveGuide,
                    loadRow = liveViewModel::loadGuideRow,
                    onReplay = liveViewModel::startReplay,
                    onLive = {
                        // Aperta dalla Home: anche la diretta, chiusa, riporta lì.
                        if (section == Section.GUIDE) direct = true
                        liveViewModel.watchGuideChannel()
                    },
                    onRetry = liveViewModel::retryGuideRow,
                    categories = live.catalog?.let { catalog ->
                        catalog.categories.map { category ->
                            GuideCategory(
                                category.id,
                                category.name,
                                if (category.id == LiveCatalog.FAVORITES_ID) {
                                    live.favorites.count { catalog.channel(it) != null }
                                } else {
                                    catalog.channels(category.id).size
                                },
                            )
                        }
                    }.orEmpty(),
                    categoryId = live.categoryId,
                    onCategory = liveViewModel::selectGuideCategory,
                    onClose = {
                        liveViewModel.closeGuide()
                        // Sopra il video si chiude e basta.
                        if (section == Section.GUIDE && live.playing == null) leave()
                    },
                    hasVideo = hasVideo,
                )
            }
        }
        if (replay != null) {
            // Un programma nuovo = schermata nuova: il player precedente viene rilasciato prima.
            key(replay.channel.id, replay.programme.start) {
            ReplayScreen(
                credentials = home.credentials,
                replay = replay,
                serverTimeZone = home.account.serverTimeZone,
                onExit = {
                    val back = direct
                    liveViewModel.stopReplay()
                    if (back) leave()
                },
                onStop = liveViewModel::backToList,
                findNext = { liveViewModel.nextReplay(replay) },
                onNext = liveViewModel::continueReplay,
                onProgress = { position, finished ->
                    libraryViewModel.replayWatched(replay.channel.id, replay.programme, position, finished)
                },
            )
            }
        } else {
            LiveArea(
                credentials = home.credentials,
                state = live,
                viewModel = liveViewModel,
                guide = guide,
                onHome = ::leave,
                actions = actions,
                onWatched = libraryViewModel::channelWatched,
                direct = direct,
            )
        }
    }

    /**
     * Il messaggio da mostrare finché il catalogo della sezione non è arrivato, altrimenti null.
     * Un errore non è attesa: lo mostra la sezione.
     */
    @Composable
    private fun waitingFor(section: Section?, credentials: XtreamCredentials): String? = when (section) {
        Section.LIVE, Section.GUIDE -> {
            val state = liveViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(credentials) { liveViewModel.load(credentials) }
            val waiting by remember(state) { derivedStateOf { state.value.run { catalog == null && error == null } } }
            "Carico i canali…".takeIf { waiting }
        }
        Section.MOVIES -> {
            val state = moviesViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(credentials) { moviesViewModel.load(credentials) }
            val waiting by remember(state) { derivedStateOf { state.value.run { catalog == null && error == null } } }
            "Carico i film…".takeIf { waiting }
        }
        Section.SERIES -> {
            val state = seriesViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(credentials) { seriesViewModel.load(credentials) }
            val waiting by remember(state) { derivedStateOf { state.value.run { catalog == null && error == null } } }
            "Carico le serie…".takeIf { waiting }
        }
        else -> null
    }

    /** Home e Ricerca usano i tre cataloghi: uno alla volta, alcuni server non ne gradiscono due insieme. */
    @Composable
    private fun LoadCatalogs(credentials: XtreamCredentials) {
        LaunchedEffect(credentials) {
            // Le copie su disco si leggono insieme; le richieste al server restano una alla volta (vedi XtreamClient).
            listOf(
                liveViewModel.load(credentials),
                moviesViewModel.load(credentials),
                seriesViewModel.load(credentials),
            ).forEach { it?.join() }
        }
    }

    /** Riscarica solo i cataloghi che non sono arrivati, sempre uno alla volta. */
    private suspend fun retryCatalogs(credentials: XtreamCredentials) {
        if (liveViewModel.state.value.error != null) {
            liveViewModel.reload()
            liveViewModel.load(credentials)?.join()
        }
        if (moviesViewModel.state.value.error != null) {
            moviesViewModel.reload()
            moviesViewModel.load(credentials)?.join()
        }
        if (seriesViewModel.state.value.error != null) seriesViewModel.reload()
    }

    /** Riscarica tutto, un catalogo alla volta, con la guida dei canali. */
    private suspend fun refreshCatalogs(credentials: XtreamCredentials) {
        liveViewModel.forgetGuide()
        liveViewModel.reload(force = true)
        liveViewModel.load(credentials)?.join()
        moviesViewModel.reload(force = true)
        moviesViewModel.load(credentials)?.join()
        seriesViewModel.reload(force = true)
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
