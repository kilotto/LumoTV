package it.michele.lumo.ui.live

import android.view.LayoutInflater
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import it.michele.lumo.data.xtream.ProgramSummary
import it.michele.lumo.data.xtream.Programme
import kotlinx.coroutines.launch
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
import androidx.compose.ui.focus.focusProperties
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
import it.michele.lumo.ui.video.PlayerMenu
import it.michele.lumo.ui.video.speedLabel
import java.util.TimeZone
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberUpdatedState

/**
 * Replay a tutto schermo. OK o play/pausa mette in pausa, sinistra/destra e i tasti di
 * riavvolgimento saltano, Menu sceglie la velocità, Indietro (o la fine del programma) torna alla guida.
 */
@Composable
fun ReplayScreen(
    credentials: XtreamCredentials,
    replay: ReplayState,
    serverTimeZone: String?,
    onExit: () -> Unit,
    onStop: () -> Unit,
    /** Il programma successivo della stessa trasmissione, se c'è (puntate di fila). */
    findNext: suspend () -> Programme?,
    onNext: (Programme) -> Unit,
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
    val speedFlow = live?.speed
    val speed = if (speedFlow != null) speedFlow.collectAsStateWithLifecycle().value else 1f
    val seekFlow = live?.seekTarget
    val seekTarget = if (seekFlow != null) seekFlow.collectAsStateWithLifecycle().value else null

    val lookNext by rememberUpdatedState(findNext)
    val goNext by rememberUpdatedState(onNext)
    var upNext by remember { mutableStateOf<Programme?>(null) }
    var ending by remember { mutableStateOf(false) }
    fun finish() {
        if (ending) return
        ending = true
        finished = true
        save(request.durationMillis, true)
        // Se il server continua oltre il programma, il video si ferma qui.
        live?.setPaused(true)
        scope.launch {
            val next = lookNext()
            if (next == null) onExit() else upNext = next
        }
    }
    var countdown by remember { mutableIntStateOf(NEXT_SECONDS) }
    LaunchedEffect(upNext) {
        val next = upNext ?: return@LaunchedEffect
        countdown = NEXT_SECONDS
        while (countdown > 0) {
            delay(1000)
            countdown--
        }
        goNext(next)
    }
    // Icona di salto al centro, per capire cosa sta succedendo.
    var skip by remember { mutableIntStateOf(0) }
    var skipCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(skipCount) {
        delay(SKIP_MILLIS)
        skip = 0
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
    val nextFocus = remember { FocusRequester() }
    var panelOpen by remember { mutableStateOf(false) }
    LaunchedEffect(failed != null, upNext != null) { if (failed != null || upNext != null) panelOpen = false }
    LaunchedEffect(failed != null, upNext != null, panelOpen) {
        withFrameNanos { }
        if (!panelOpen) when {
            upNext != null -> nextFocus.requestFocus()
            failed != null -> retryFocus.requestFocus()
            else -> videoFocus.requestFocus()
        }
    }
    BackHandler { if (panelOpen) panelOpen = false else onExit() }
    val infoShown = !panelOpen && upNext == null && (infoVisible || paused || seekTarget != null || playback == PlaybackState.Loading)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                val player = live
                if (event.key == Key.Menu && failed == null && upNext == null) {
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) panelOpen = !panelOpen
                    return@onPreviewKeyEvent true
                }
                // Con il pannello, un errore o il prossimo programma i tasti servono a righe e pulsanti.
                if (player == null || failed != null || upNext != null || panelOpen) return@onPreviewKeyEvent false
                val action: () -> Unit = when (event.key) {
                    // Il primo OK mostra solo le informazioni, il secondo mette in pausa.
                    Key.DirectionCenter, Key.Enter -> ({ if (infoShown) player.setPaused(!paused) })
                    Key.MediaPlayPause -> ({ player.setPaused(!paused) })
                    Key.MediaPlay -> ({ player.setPaused(false) })
                    Key.MediaPause -> ({ player.setPaused(true) })
                    Key.DirectionLeft, Key.MediaRewind -> ({ player.seek(-1); skip = -1; skipCount++ })
                    Key.DirectionRight, Key.MediaFastForward -> ({ player.seek(1); skip = 1; skipCount++ })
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
        Box(Modifier.fillMaxSize().focusRequester(videoFocus).focusProperties { canFocus = !panelOpen }.focusable())

        if (playback == PlaybackState.Loading) {
            // Il server non dice quanto manca: barra che scorre e secondi trascorsi.
            var seconds by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(1000)
                    seconds++
                }
            }
            Column(
                Modifier.align(Alignment.Center),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Carico il Replay…  $seconds s", color = Color.White)
                LoadingBar(Modifier.width(360.dp))
            }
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
        if (skip != 0 && upNext == null) {
            Column(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(24.dp))
                    .background(Color(0xCC08161F)).padding(horizontal = 40.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    painterResource(if (skip < 0) R.drawable.ic_rewind else R.drawable.ic_forward),
                    contentDescription = if (skip < 0) "Indietro di 1 minuto" else "Avanti di 1 minuto",
                    Modifier.size(80.dp),
                )
                Text("1 min", style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }
        upNext?.let { next ->
            Column(
                Modifier.align(Alignment.Center).background(Color(0xEE08161F)).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Prossimo programma", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(next.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${clockTime(next.start)}–${clockTime(next.stop)}  ·  parte tra $countdown s")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LumoButton("Avvia ora", { goNext(next) }, Modifier.focusRequester(nextFocus))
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
                            if (speed != 1f) Label(speedLabel(speed))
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
                        val line = ProgramSummary.of(programme.description).run { text.replace('\n', ' ').ifEmpty { cast } }
                        if (line.isNotEmpty()) {
                            Text(
                                line,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (panelOpen) {
            PlayerMenu(speed, { live?.setSpeed(it) }, Modifier.align(Alignment.CenterEnd))
        }
    }
}

/** Barra senza fine: un tratto che scorre avanti e indietro. */
@Composable
private fun LoadingBar(modifier: Modifier = Modifier) {
    val phase by rememberInfiniteTransition(label = "caricamento").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "posizione",
    )
    BoxWithConstraints(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
        val segment = maxWidth * 0.3f
        Box(
            Modifier
                .offset(x = (maxWidth - segment) * phase)
                .width(segment)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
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
private const val NEXT_SECONDS = 8
private const val SKIP_MILLIS = 900L
