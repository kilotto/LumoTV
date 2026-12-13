package it.michele.lumo.ui.live

import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import it.michele.lumo.data.catalog.Guide
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.player.LivePlayer
import it.michele.lumo.player.PlaybackState
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.ui.components.rememberNow
import kotlinx.coroutines.delay

/**
 * Video a tutto schermo. Su/giù scorrono i canali come nella lista, sinistra apre la lista, destra o Menu
 * la guida TV ([guide], sopra il video), OK mostra le informazioni, Indietro torna alla lista.
 */
@Composable
fun PlayerScreen(
    credentials: XtreamCredentials,
    channels: List<Channel>,
    index: Int,
    categoryName: String,
    onZap: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onExit: () -> Unit,
    onStop: () -> Unit,
    epg: Map<Int, List<Programme>>,
    loadEpg: suspend (Int) -> Unit,
    onGuide: (Int) -> Unit,
    guideOpen: Boolean,
    guide: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var live by remember { mutableStateOf<LivePlayer?>(null) }

    // Il player esiste solo mentre l'app è in primo piano: con Home o standby
    // l'unica connessione viene liberata.
    LifecycleStartEffect(credentials) {
        val player = LivePlayer(context.applicationContext, credentials, scope)
        live = player
        onStopOrDispose {
            player.release()
            live = null
        }
    }

    // Rientrando (anche dallo standby) si trova la lista: il video non riparte da solo.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onStop() }

    val channel = channels.getOrNull(index) ?: return
    var zapped by remember { mutableStateOf(false) }
    LaunchedEffect(live, channel.id) {
        live?.play(channel.id, settleMillis = if (zapped) ZAP_SETTLE_MILLIS else 0)
        zapped = true
    }

    val stateFlow = live?.state
    val playback = if (stateFlow != null) {
        stateFlow.collectAsStateWithLifecycle().value
    } else {
        PlaybackState.Loading
    }
    val failed = playback as? PlaybackState.Failed
    val infoFlow = live?.info
    val streamInfo = if (infoFlow != null) infoFlow.collectAsStateWithLifecycle().value else ""

    val noticeFlow = live?.notice
    val notice = if (noticeFlow != null) noticeFlow.collectAsStateWithLifecycle().value else null

    var listOpen by remember { mutableStateOf(false) }
    var infoRequest by remember { mutableIntStateOf(0) }
    var infoVisible by remember { mutableStateOf(true) }
    LaunchedEffect(channel.id, infoRequest) {
        infoVisible = true
        delay(INFO_MILLIS)
        infoVisible = false
    }

    LaunchedEffect(channel.id, infoRequest) {
        delay(ZAP_SETTLE_MILLIS)
        loadEpg(channel.id)
    }
    val now = rememberNow()

    val videoFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(listOpen, failed != null, guideOpen) {
        withFrameNanos { }
        if (!listOpen && !guideOpen) (if (failed != null) retryFocus else videoFocus).requestFocus()
    }
    BackHandler { if (listOpen) listOpen = false else onExit() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (listOpen || guideOpen) return@onPreviewKeyEvent false
                val action: (() -> Unit)? = when (event.key) {
                    Key.DirectionDown, Key.ChannelUp -> ({ onZap(1) })
                    Key.DirectionUp, Key.ChannelDown -> ({ onZap(-1) })
                    Key.DirectionLeft -> if (failed == null) ({ listOpen = true }) else null
                    Key.DirectionRight -> if (failed == null) ({ onGuide(index) }) else null
                    Key.Menu -> ({ onGuide(index) })
                    // Con un errore a schermo, OK preme il pulsante a fuoco.
                    Key.DirectionCenter, Key.Enter -> if (failed == null) ({ infoRequest++ }) else null
                    else -> null
                }
                if (action == null) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) action()
                true
            },
    ) {
        AndroidView(
            factory = { LayoutInflater.from(it).inflate(R.layout.player_view, null) as PlayerView },
            update = { it.player = live?.player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        // Riceve i tasti del telecomando quando non ci sono pulsanti a schermo.
        Box(
            Modifier.fillMaxSize().focusRequester(videoFocus)
                .focusProperties { canFocus = !guideOpen }.focusable(),
        )

        if (playback == PlaybackState.Loading) {
            Text("Carico il canale…", Modifier.align(Alignment.Center), color = Color.White)
        }
        if (notice != null && playback == PlaybackState.Playing && !listOpen && !guideOpen) {
            Text(
                notice,
                Modifier.align(Alignment.TopCenter).padding(top = 32.dp)
                    .background(Color(0xEE08161F)).padding(horizontal = 24.dp, vertical = 12.dp),
                color = Color.White,
            )
        }
        if (failed != null && !guideOpen) {
            Column(
                Modifier.align(Alignment.Center).background(Color(0xEE08161F)).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(failed.title, style = MaterialTheme.typography.titleLarge)
                Text(failed.hint)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LumoButton("Riprova", { live?.retry() }, Modifier.focusRequester(retryFocus))
                    LumoButton("Torna alla lista", onExit)
                }
                Text("Su e giù cambiano canale", style = MaterialTheme.typography.labelMedium)
            }
        }
        if ((infoVisible || playback == PlaybackState.Loading) && !listOpen && !guideOpen) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color(0xCC08161F))
                    .padding(horizontal = 48.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (channel.number > 0) Text(channel.number.toString(), style = MaterialTheme.typography.headlineMedium)
                ChannelLogo(channel)
                Column {
                    Text(channel.name, style = MaterialTheme.typography.titleLarge)
                    Text(categoryName, style = MaterialTheme.typography.labelLarge)
                    val programmes = epg[channel.id].orEmpty()
                    Guide.now(programmes, now)?.let {
                        Text("Ora ${clockTime(it.start)}–${clockTime(it.stop)}  ${it.title}")
                        ProgressLine((now - it.start).toFloat() / it.durationSeconds, Modifier.width(320.dp))
                    }
                    Guide.next(programmes, now)?.let {
                        Text("Dopo ${clockTime(it.start)}  ${it.title}", style = MaterialTheme.typography.labelLarge)
                    }
                    if (streamInfo.isNotEmpty()) Text(streamInfo, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (listOpen) {
            val listState = rememberLazyListState((index - 3).coerceAtLeast(0))
            val listFocus = remember { FocusRequester() }
            val opened = remember { index }
            LaunchedEffect(Unit) {
                withFrameNanos { }
                listFocus.requestFocus()
            }
            ChannelList(
                channels = channels,
                listState = listState,
                targetIndex = opened,
                targetFocus = listFocus,
                selectedId = channel.id,
                epg = epg,
                loadEpg = loadEpg,
                onSelect = {
                    listOpen = false
                    onSelect(it)
                },
                modifier = Modifier
                    .width(420.dp)
                    .fillMaxHeight()
                    .background(Color(0xF208161F))
                    .padding(start = 32.dp, end = 8.dp)
                    .onPreviewKeyEvent { event ->
                        // Destra chiude; sinistra non deve portare il focus fuori dalla lista.
                        when (event.key) {
                            Key.DirectionRight -> {
                                if (event.type == KeyEventType.KeyDown) listOpen = false
                                true
                            }
                            Key.DirectionLeft -> true
                            else -> false
                        }
                    },
            )
        }
        if (guideOpen) guide()
    }
}

private const val ZAP_SETTLE_MILLIS = 600L
private const val INFO_MILLIS = 4_000L
