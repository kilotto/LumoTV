package it.michele.lumo.ui.video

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
import androidx.compose.ui.text.font.FontWeight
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
import it.michele.lumo.data.library.SubtitleChoice
import it.michele.lumo.player.VideoPlayer
import it.michele.lumo.player.PlaybackState
import it.michele.lumo.player.TrackChoices
import it.michele.lumo.player.TrackOption
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.TvRow
import it.michele.lumo.ui.live.BandTitle
import it.michele.lumo.ui.live.InfoPanel
import it.michele.lumo.ui.posters.timecode
import kotlinx.coroutines.delay

/** Film o episodio da riprodurre. [address] contiene le credenziali: mai nei log né a schermo. */
data class PlayingVideo(
    /** Numero del film o dell'episodio. */
    val id: String,
    val isEpisode: Boolean,
    val title: String,
    /** Per gli episodi "S1 E3 · Titolo". */
    val subtitle: String? = null,
    /** "2024  ·  4K": anno e qualità, se si conoscono. */
    val facts: String? = null,
    val address: String,
    val startMillis: Long,
    val durationMillis: Long,
    /** La scelta dei sottotitoli fatta l'ultima volta; null = mai scelto. */
    val subtitles: SubtitleChoice? = null,
)

/**
 * Film o episodio a tutto schermo. OK mostra le informazioni e poi mette in pausa, ◀ ▶ saltano di 10 secondi,
 * riavvolgi e avanti di 1 minuto, Menu sceglie audio e sottotitoli, Indietro torna alla scheda.
 * Se c'è un [next], alla fine parte da solo dopo un conto alla rovescia.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    video: PlayingVideo,
    onProgress: (id: String, positionMillis: Long, durationMillis: Long) -> Unit,
    onExit: () -> Unit,
    /** Da ricordare per la prossima volta. */
    onSubtitleChoice: (id: String, choice: SubtitleChoice) -> Unit,
    /** "S1 E4 · Titolo" dell'episodio che segue; null se non ce n'è. */
    next: String? = null,
    onNext: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var movie by remember { mutableStateOf<VideoPlayer?>(null) }
    val save by rememberUpdatedState(onProgress)
    val current by rememberUpdatedState(video)
    val rememberSubtitles by rememberUpdatedState(onSubtitleChoice)
    // Il video che il player ha aperto davvero: è quello di cui salvare il punto.
    var loaded by remember { mutableStateOf("") }
    fun VideoPlayer.open(target: PlayingVideo) {
        loaded = target.id
        // Un attimo di attesa: il server deve liberare la connessione di prima.
        play(
            target.id, target.isEpisode, target.address, target.startMillis, target.durationMillis, SETTLE_MILLIS,
            target.subtitles,
        )
        // Nell'episodio dopo la scelta continua: va ricordata anche per quello.
        subtitleChoice?.let { rememberSubtitles(target.id, it) }
    }
    LifecycleStartEffect(Unit) {
        val player = VideoPlayer(context.applicationContext, scope)
        player.open(current)
        movie = player
        onStopOrDispose {
            save(loaded, player.positionMillis(), player.durationMillis())
            player.release()
            movie = null
        }
    }
    // L'episodio seguente si apre nello stesso player.
    LaunchedEffect(video.id) { movie?.let { if (loaded != video.id) it.open(video) } }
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

    var position by remember { mutableLongStateOf(video.startMillis) }
    var duration by remember { mutableLongStateOf(video.durationMillis) }
    LaunchedEffect(movie) {
        var ticks = 0
        while (true) {
            delay(500)
            val player = movie ?: continue
            position = player.positionMillis()
            duration = player.durationMillis()
            // Ogni tanto si salva anche durante la visione, nel caso l'app venga chiusa.
            if (++ticks % SAVE_TICKS == 0) save(loaded, position, duration)
        }
    }
    val finished = playback == PlaybackState.Finished
    var countdown by remember(video.id) { mutableIntStateOf(COUNTDOWN_SECONDS) }
    val advance by rememberUpdatedState(onNext)
    LaunchedEffect(finished) {
        val player = movie
        if (!finished || player == null) return@LaunchedEffect
        save(loaded, player.durationMillis(), player.durationMillis())
        if (next == null) {
            onExit()
            return@LaunchedEffect
        }
        while (countdown > 0) {
            delay(1_000)
            countdown--
        }
        advance()
    }
    // Il conto alla rovescia è a schermo.
    val ending = finished && next != null && loaded == video.id

    var panelOpen by remember { mutableStateOf(false) }
    var infoRequest by remember { mutableIntStateOf(0) }
    var infoVisible by remember { mutableStateOf(true) }
    LaunchedEffect(infoRequest, video.id) {
        infoVisible = true
        delay(INFO_MILLIS)
        infoVisible = false
    }

    val videoFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    LaunchedEffect(ending) { if (ending) panelOpen = false }
    LaunchedEffect(failed != null, panelOpen, ending) {
        withFrameNanos { }
        if (!panelOpen) {
            when {
                failed != null -> retryFocus
                ending -> nextFocus
                else -> videoFocus
            }.requestFocus()
        }
    }
    BackHandler { if (panelOpen) panelOpen = false else onExit() }
    val infoShown = !panelOpen && failed == null && !ending &&
        (infoVisible || paused || seekTarget != null || playback == PlaybackState.Loading)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                val player = movie
                val down = event.type == KeyEventType.KeyDown
                if (ending) {
                    // OK e Indietro vanno ai pulsanti; play/pausa fa partire subito.
                    if (event.key != Key.MediaPlayPause && event.key != Key.MediaPlay) return@onPreviewKeyEvent false
                    if (down) advance()
                    return@onPreviewKeyEvent true
                }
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
            Text(
                if (video.isEpisode) "Carico l'episodio…" else "Carico il film…",
                Modifier.align(Alignment.Center),
                color = Color.White,
            )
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
        if (ending) {
            Column(
                Modifier.align(Alignment.Center).background(Color(0xEE08161F)).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Prossimo episodio tra $countdown secondi", style = MaterialTheme.typography.titleLarge)
                Text(next.orEmpty())
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LumoButton("Riproduci ora", { advance() }, Modifier.focusRequester(nextFocus))
                    LumoButton("Torna alla scheda", onExit)
                }
            }
        }
        if (infoShown) {
            val shown = seekTarget ?: position
            InfoPanel(Modifier.align(Alignment.BottomStart)) {
                BandTitle(video.title)
                val audio = tracks.audio.firstOrNull { it.selected }?.label
                val facts = listOfNotNull(video.subtitle, video.facts, audio).joinToString("  ·  ")
                if (facts.isNotEmpty()) {
                    Text(facts, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ProgressLine(
                    if (duration > 0) shown.toFloat() / duration else 0f,
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    thickness = 6.dp,
                )
                val status = when {
                    seekTarget != null -> "Vado a "
                    paused -> "In pausa  "
                    else -> ""
                }
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        status + timecode(shown),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (duration > 0) {
                        Text(
                            "−" + timecode((duration - shown).coerceAtLeast(0)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (panelOpen) {
            TrackPanel(
                tracks = tracks,
                onAudio = { movie?.selectAudio(it) },
                onSubtitles = { option ->
                    movie?.let { player ->
                        player.selectSubtitles(option)
                        player.subtitleChoice?.let { rememberSubtitles(loaded, it) }
                    }
                },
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
private const val COUNTDOWN_SECONDS = 10
