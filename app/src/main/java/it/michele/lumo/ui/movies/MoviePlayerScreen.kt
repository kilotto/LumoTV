package it.michele.lumo.ui.movies

import android.view.LayoutInflater
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.R
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.player.MoviePlayer
import it.michele.lumo.player.PlaybackState
import it.michele.lumo.player.TrackChoices
import it.michele.lumo.player.TrackOption
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.TvRow
import it.michele.lumo.ui.live.InfoPanel
import it.michele.lumo.ui.live.KeyHint
import kotlinx.coroutines.delay

/**
 * Film a tutto schermo. OK mostra le informazioni e poi mette in pausa, ◀ ▶ saltano di 10 secondi,
 * riavvolgi e avanti di 1 minuto, Menu sceglie audio e sottotitoli, Indietro torna alla scheda.
 */
@OptIn(UnstableApi::class)
@Composable
fun MoviePlayerScreen(
    credentials: XtreamCredentials,
    playing: PlayingMovie,
    onProgress: (positionMillis: Long, durationMillis: Long) -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var movie by remember { mutableStateOf<MoviePlayer?>(null) }
    val save by rememberUpdatedState(onProgress)
    LifecycleStartEffect(credentials) {
        val player = MoviePlayer(context.applicationContext, credentials, scope)
        // Un attimo di attesa: il server deve liberare la connessione di prima.
        player.play(playing.movie.id, playing.extension, playing.startMillis, playing.durationMillis, SETTLE_MILLIS)
        movie = player
        onStopOrDispose {
            save(player.positionMillis(), player.durationMillis())
            player.release()
            movie = null
        }
    }
    // Con Home o standby si torna alla scheda: il video non riparte da solo.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onExit() }

    val stateFlow = movie?.state
    val playback = if (stateFlow != null) stateFlow.collectAsStateWithLifecycle().value else PlaybackState.Loading
    val failed = playback as? PlaybackState.Failed
    val pausedFlow = movie?.paused
    val paused = if (pausedFlow != null) pausedFlow.collectAsStateWithLifecycle().value else false
    val seekFlow = movie?.seekTarget
    val seekTarget = if (seekFlow != null) seekFlow.collectAsStateWithLifecycle().value else null
    val tracksFlow = movie?.tracks
    val tracks = if (tracksFlow != null) tracksFlow.collectAsStateWithLifecycle().value else TrackChoices()

    val subtitlesFlow = movie?.subtitles
    val subtitles = if (subtitlesFlow != null) subtitlesFlow.collectAsStateWithLifecycle().value else emptyList()

    var position by remember { mutableLongStateOf(playing.startMillis) }
    var duration by remember { mutableLongStateOf(playing.durationMillis) }
    LaunchedEffect(movie) {
        var ticks = 0
        while (true) {
            delay(500)
            val player = movie ?: continue
            position = player.positionMillis()
            duration = player.durationMillis()
            // Ogni tanto si salva anche durante la visione, nel caso l'app venga chiusa.
            if (++ticks % SAVE_TICKS == 0) save(position, duration)
        }
    }
    LaunchedEffect(playback) { if (playback == PlaybackState.Finished) onExit() }

    var panelOpen by remember { mutableStateOf(false) }
    var infoRequest by remember { mutableIntStateOf(0) }
    var infoVisible by remember { mutableStateOf(true) }
    LaunchedEffect(infoRequest) {
        infoVisible = true
        delay(INFO_MILLIS)
        infoVisible = false
    }

    val videoFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(failed != null, panelOpen) {
        withFrameNanos { }
        if (!panelOpen) (if (failed != null) retryFocus else videoFocus).requestFocus()
    }
    BackHandler { if (panelOpen) panelOpen = false else onExit() }
    val infoShown = !panelOpen && failed == null &&
        (infoVisible || paused || seekTarget != null || playback == PlaybackState.Loading)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                val player = movie
                val down = event.type == KeyEventType.KeyDown
                if (event.key == Key.Menu && failed == null) {
                    if (down && event.nativeKeyEvent.repeatCount == 0) panelOpen = !panelOpen
                    return@onPreviewKeyEvent true
                }
                // Con il pannello o un errore a schermo i tasti servono a righe e pulsanti.
                if (player == null || failed != null || panelOpen) return@onPreviewKeyEvent false
                val action: () -> Unit = when (event.key) {
                    Key.DirectionCenter, Key.Enter -> ({ if (infoShown) player.setPaused(!paused) })
                    Key.MediaPlayPause -> ({ player.setPaused(!paused) })
                    Key.MediaPlay -> ({ player.setPaused(false) })
                    Key.MediaPause -> ({ player.setPaused(true) })
                    Key.DirectionLeft -> ({ player.seek(-STEP_MILLIS) })
                    Key.DirectionRight -> ({ player.seek(STEP_MILLIS) })
                    Key.MediaRewind -> ({ player.seek(-LONG_STEP_MILLIS) })
                    Key.MediaFastForward -> ({ player.seek(LONG_STEP_MILLIS) })
                    Key.DirectionUp, Key.DirectionDown -> ({})
                    else -> return@onPreviewKeyEvent false
                }
                if (down) {
                    // Tenendo premuto, solo i salti si ripetono.
                    if (event.nativeKeyEvent.repeatCount == 0 || event.key in SEEK_KEYS) action()
                    infoRequest++
                }
                true
            },
    ) {
        AndroidView(
            factory = { LayoutInflater.from(it).inflate(R.layout.player_view, null) as PlayerView },
            update = {
                it.player = movie?.player
                // Il testo lo disegna [Subtitles]; alla PlayerView restano quelli a immagine.
                it.subtitleView?.visibility = if (subtitles.isEmpty()) View.VISIBLE else View.INVISIBLE
                // In pausa si lascia partire lo screensaver.
                it.keepScreenOn = !paused
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().focusRequester(videoFocus).focusProperties { canFocus = !panelOpen }.focusable())

        // Con le informazioni aperte salgono, per non finirci sotto.
        Subtitles(subtitles, Modifier.align(Alignment.BottomCenter).padding(bottom = if (infoShown) 200.dp else 36.dp))

        if (playback == PlaybackState.Loading) {
            Text("Carico il film…", Modifier.align(Alignment.Center), color = Color.White)
        }
        if (failed != null) {
            Column(
                Modifier.align(Alignment.Center).background(Color(0xEE08161F)).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(failed.title, style = MaterialTheme.typography.titleLarge)
                Text(failed.hint)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LumoButton("Riprova", { movie?.retry() }, Modifier.focusRequester(retryFocus))
                    LumoButton("Torna alla scheda", onExit)
                }
            }
        }
        if (infoShown) {
            val shown = seekTarget ?: position
            InfoPanel(Modifier.align(Alignment.BottomStart)) {
                Text(MovieTitles.split(playing.movie.name).first, style = MaterialTheme.typography.headlineSmall)
                ProgressLine(if (duration > 0) shown.toFloat() / duration else 0f, Modifier.fillMaxWidth())
                val status = when {
                    seekTarget != null -> "Vado a "
                    paused -> "In pausa  "
                    else -> ""
                }
                Text(status + timecode(shown) + if (duration > 0) " / ${timecode(duration)}" else "")
                KeyHint("OK pausa  ·  ◀ ▶ 10 secondi  ·  ⏪ ⏩ 1 minuto  ·  ☰ audio e sottotitoli  ·  Indietro esce")
            }
        }
        if (panelOpen) {
            TrackPanel(
                tracks = tracks,
                onAudio = { movie?.selectAudio(it) },
                onSubtitles = { movie?.selectSubtitles(it) },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/** Scelta di audio e sottotitoli. Il film continua; Indietro o Menu chiudono. */
@Composable
private fun TrackPanel(
    tracks: TrackChoices,
    onAudio: (TrackOption) -> Unit,
    onSubtitles: (TrackOption?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    val start = tracks.audio.indexOfFirst { it.selected }.coerceAtLeast(0)
    LaunchedEffect(tracks.audio.isEmpty()) {
        withFrameNanos { }
        focus.requestFocus()
    }
    Column(
        modifier
            .width(360.dp)
            .fillMaxHeight()
            .background(Color(0xF208161F))
            // Il focus resta nel pannello.
            .onPreviewKeyEvent { it.key == Key.DirectionLeft || it.key == Key.DirectionRight }
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Audio", style = MaterialTheme.typography.titleMedium)
        tracks.audio.forEachIndexed { index, option ->
            TrackRow(option.label, option.selected, if (index == start) Modifier.focusRequester(focus) else Modifier) {
                onAudio(option)
            }
        }
        if (tracks.audio.isEmpty()) Text("Nessuna scelta disponibile")
        Text("Sottotitoli", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp))
        // C'è sempre almeno questa riga, così il focus ha dove stare.
        TrackRow(
            if (tracks.subtitles.isEmpty()) "Nessuno nel file" else "Spenti",
            tracks.subtitles.none { it.selected },
            if (tracks.audio.isEmpty()) Modifier.focusRequester(focus) else Modifier,
        ) { onSubtitles(null) }
        tracks.subtitles.forEach { option ->
            TrackRow(option.label, option.selected) { onSubtitles(option) }
        }
    }
}

@Composable
private fun TrackRow(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvRow(onClick = onClick, selected = selected, modifier = modifier) {
        Text(if (selected) "●" else "○")
        Text(label)
    }
}

private val SEEK_KEYS = setOf(Key.DirectionLeft, Key.DirectionRight, Key.MediaRewind, Key.MediaFastForward)
private const val SETTLE_MILLIS = 600L
private const val INFO_MILLIS = 4_000L
private const val STEP_MILLIS = 10_000L
private const val LONG_STEP_MILLIS = 60_000L
private const val SAVE_TICKS = 20
