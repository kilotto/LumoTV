package it.michele.lumo.ui.live

import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.R
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.player.LivePlayer
import it.michele.lumo.player.PlaybackState
import it.michele.lumo.player.ReplayRequest
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.clockTime
import java.util.TimeZone
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberUpdatedState

/**
 * Replay a tutto schermo. OK o play/pausa mette in pausa, sinistra/destra e i tasti di
 * riavvolgimento saltano, Indietro (o la fine del programma) torna alla guida.
 */
@Composable
fun ReplayScreen(
    credentials: XtreamCredentials,
    replay: ReplayState,
    serverTimeZone: String?,
    onExit: () -> Unit,
    onStop: () -> Unit,
    /** Il punto raggiunto, per "Continua a guardare". */
    onProgress: (positionMillis: Long, finished: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var live by remember { mutableStateOf<LivePlayer?>(null) }
    val save by rememberUpdatedState(onProgress)
    // Arrivati in fondo il player si ferma e la sua posizione non dice più nulla.
    var finished by remember { mutableStateOf(false) }
    LifecycleStartEffect(credentials) {
        val player = LivePlayer(context.applicationContext, credentials, scope)
        live = player
        onStopOrDispose {
            if (!finished) save(player.positionMillis(), false)
            player.release()
            live = null
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onStop() }

    val programme = replay.programme
    val request = remember(replay) {
        ReplayRequest(
            replay.channel.id,
            programme.start,
            programme.stop,
            serverTimeZone?.let { TimeZone.getTimeZone(it) } ?: TimeZone.getDefault(),
            replay.startMillis,
        )
    }
    // Un attimo di attesa: se si arriva dalla diretta il server deve liberare la connessione.
    LaunchedEffect(live, request) { live?.playReplay(request, settleMillis = SETTLE_MILLIS) }

    val stateFlow = live?.state
    val playback = if (stateFlow != null) stateFlow.collectAsStateWithLifecycle().value else PlaybackState.Loading
    val failed = playback as? PlaybackState.Failed
    val pausedFlow = live?.paused
    val paused = if (pausedFlow != null) pausedFlow.collectAsStateWithLifecycle().value else false
    val seekFlow = live?.seekTarget
    val seekTarget = if (seekFlow != null) seekFlow.collectAsStateWithLifecycle().value else null

    fun finish() {
        finished = true
        save(request.durationMillis, true)
        onExit()
    }
    var position by remember { mutableLongStateOf(replay.startMillis) }
    LaunchedEffect(live) {
        var ticks = 0
        while (true) {
            delay(500)
            position = live?.positionMillis() ?: position
            // Ogni tanto si salva anche durante la visione, nel caso l'app venga chiusa.
            if (live != null && ++ticks % SAVE_TICKS == 0) save(position, false)
            // Se il server continua oltre il programma, ci si ferma qui.
            if (position > request.durationMillis + OVERRUN_MILLIS) finish()
        }
    }
    LaunchedEffect(playback) { if (playback == PlaybackState.Finished) finish() }

    var infoRequest by remember { mutableIntStateOf(0) }
    var infoVisible by remember { mutableStateOf(true) }
    LaunchedEffect(infoRequest) {
        infoVisible = true
        delay(INFO_MILLIS)
        infoVisible = false
    }

    val videoFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(failed != null) {
        withFrameNanos { }
        (if (failed != null) retryFocus else videoFocus).requestFocus()
    }
    BackHandler { onExit() }
    val infoShown = infoVisible || paused || seekTarget != null || playback == PlaybackState.Loading

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                val player = live
                // Con un errore a schermo i tasti servono ai pulsanti.
                if (player == null || failed != null) return@onPreviewKeyEvent false
                val action: () -> Unit = when (event.key) {
                    // Il primo OK mostra solo le informazioni, il secondo mette in pausa.
                    Key.DirectionCenter, Key.Enter -> ({ if (infoShown) player.setPaused(!paused) })
                    Key.MediaPlayPause -> ({ player.setPaused(!paused) })
                    Key.MediaPlay -> ({ player.setPaused(false) })
                    Key.MediaPause -> ({ player.setPaused(true) })
                    Key.DirectionLeft, Key.MediaRewind -> ({ player.seek(-1) })
                    Key.DirectionRight, Key.MediaFastForward -> ({ player.seek(1) })
                    Key.DirectionUp, Key.DirectionDown -> ({})
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) {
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
                it.player = live?.player
                // In pausa si lascia partire lo screensaver.
                it.keepScreenOn = !paused
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().focusRequester(videoFocus).focusable())

        if (playback == PlaybackState.Loading) {
            Text("Carico il Replay…", Modifier.align(Alignment.Center), color = Color.White)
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
                    LumoButton("Riprova", { live?.retry() }, Modifier.focusRequester(retryFocus))
                    LumoButton("Torna alla guida", onExit)
                }
            }
        }
        if (infoShown) {
            val shown = seekTarget ?: position
            InfoPanel(Modifier.align(Alignment.BottomStart)) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    ChannelLogo(replay.channel, width = 128.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${replay.channel.name}  ·  ${clockTime(programme.start)}–${clockTime(programme.stop)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Label("Replay")
                        }
                        BandTitle(programme.title)
                        val status = when {
                            seekTarget != null -> "Vado a "
                            paused -> "In pausa  "
                            else -> ""
                        }
                        val left = ((request.durationMillis - shown) / 60_000).coerceAtLeast(0)
                        BandProgress(
                            shown.toFloat() / request.durationMillis,
                            status + duration(shown),
                            duration(request.durationMillis),
                            "restano $left min",
                        )
                        if (programme.description.isNotEmpty()) {
                            Text(
                                programme.description,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun duration(millis: Long): String {
    val seconds = millis / 1000
    val minutes = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$minutes" else minutes
}

private val SEEK_KEYS = setOf(Key.DirectionLeft, Key.DirectionRight, Key.MediaRewind, Key.MediaFastForward)
private const val SETTLE_MILLIS = 600L
private const val INFO_MILLIS = 4_000L
private const val OVERRUN_MILLIS = 60_000L
private const val SAVE_TICKS = 20
