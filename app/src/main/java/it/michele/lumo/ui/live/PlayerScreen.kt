package it.michele.lumo.ui.live

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.player.LivePlayer
import it.michele.lumo.player.PlaybackState
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.rememberNow
import kotlinx.coroutines.delay

/**
 * Comandi del video a tutto schermo; il video sta sotto, in [LiveArea]. Su/giù scorrono i canali come
 * nella lista, sinistra apre la lista, destra o Menu la guida TV ([guide], con il video in piccolo), OK mostra
 * le informazioni, Indietro torna all'anteprima.
 */
@Composable
fun PlayerScreen(
    live: LivePlayer?,
    channels: List<Channel>,
    index: Int,
    categoryName: String,
    onZap: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onExit: () -> Unit,
    epg: Map<Int, List<Programme>>,
    loadEpg: suspend (Int) -> Unit,
    onGuide: (Int) -> Unit,
    guideOpen: Boolean,
    guide: @Composable () -> Unit,
) {
    val channel = channels.getOrNull(index) ?: return
    val playback = live.playbackState()
    val failed = playback as? PlaybackState.Failed
    val streamInfo = live.streamInfo()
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
        delay(EPG_SETTLE_MILLIS)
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
        // Riceve i tasti del telecomando quando non ci sono pulsanti a schermo.
        Box(
            Modifier.fillMaxSize().focusRequester(videoFocus)
                .focusProperties { canFocus = !guideOpen }.focusable(),
        )

        if (playback == PlaybackState.Loading && !guideOpen) {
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
            LiveInfo(
                channel = channel,
                categoryName = categoryName,
                programmes = epg[channel.id],
                now = now,
                streamInfo = streamInfo,
                modifier = Modifier.align(Alignment.BottomStart),
            )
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
                translucent = true,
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
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xB808161F), Color(0x9908161F), Color(0x0008161F)),
                        ),
                    )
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

private const val EPG_SETTLE_MILLIS = 600L
private const val INFO_MILLIS = 5_000L
