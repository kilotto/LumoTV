package it.michele.lumo.ui.live

import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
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
import it.michele.lumo.ui.components.rememberNow
import it.michele.lumo.ui.guide.GuideLayout
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberUpdatedState
import it.michele.lumo.ui.library.SavedActions

/** Misure della lista con anteprima, in dp su uno schermo TV di 960 × 540. */
object PreviewLayout {
    val listWidth = 424.dp
    val videoWidth = 432.dp
    val videoHeight = 243.dp
    val horizontalMargin = 40.dp
    val verticalMargin = 24.dp
}

/**
 * La TV in diretta: lista, anteprima e schermo intero. Il video e il player stanno qui, così passando
 * dall'anteprima allo schermo intero lo stream resta lo stesso: cambia solo la dimensione del video.
 */
@Composable
fun LiveArea(
    credentials: XtreamCredentials,
    state: LiveState,
    viewModel: LiveViewModel,
    guide: @Composable (hasVideo: Boolean) -> Unit,
    onHome: () -> Unit,
    actions: SavedActions,
    onWatched: (channelId: Int) -> Unit,
    /** Lo schermo intero è stato aperto dalla Home: uscendo si torna lì. */
    direct: Boolean,
) {
    val channels = state.channels
    val playing = state.playing
    val channel = playing?.let { channels.getOrNull(it) ?: state.watching }
    val fullscreen = playing != null && state.fullscreen
    val guideOpen = state.guide != null
    val categoryName = state.catalog?.categories?.firstOrNull { it.id == state.categoryId }?.name.orEmpty()
    val listState = rememberLazyListState(
        (channels.indexOfFirst { it.id == state.lastChannelId } - 3).coerceAtLeast(0),
    )

    // Il player esiste solo mentre si guarda: chiusa l'anteprima la connessione è libera.
    val live = if (playing != null) rememberLivePlayer(credentials, viewModel::backToList) else null
    var opened by remember(live) { mutableStateOf(false) }
    LaunchedEffect(live, channel?.id) {
        val id = channel?.id ?: return@LaunchedEffect
        val player = live ?: return@LaunchedEffect
        player.play(id, settleMillis = if (opened) ZAP_SETTLE_MILLIS else 0)
        opened = true
    }
    val playback = live.playbackState()
    // Entra nei canali recenti solo ciò che si guarda per un po', non quelli passati facendo zapping.
    val watched by rememberUpdatedState(onWatched)
    LaunchedEffect(channel?.id) {
        val id = channel?.id ?: return@LaunchedEffect
        delay(RECENT_MILLIS)
        watched(id)
    }

        // Sotto la guida lo schermo intero è lo sfondo dell'app, non il nero del video.
    val backdrop = when {
        guideOpen -> MaterialTheme.colorScheme.background
        fullscreen -> Color.Black
        else -> Color.Transparent
    }
    Box(Modifier.fillMaxSize().background(backdrop)) {
        if (playing != null) {
            val videoModifier = if (guideOpen) {
                // Nella guida il video continua in piccolo, in alto a destra.
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = GuideLayout.verticalMargin, end = GuideLayout.horizontalMargin)
                    .size(GuideLayout.videoWidth, GuideLayout.videoHeight)
            } else if (fullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = PreviewLayout.verticalMargin, end = PreviewLayout.horizontalMargin)
                    .size(PreviewLayout.videoWidth, PreviewLayout.videoHeight)
            }
            AndroidView(
                factory = { LayoutInflater.from(it).inflate(R.layout.player_view, null) as PlayerView },
                update = { it.player = live?.player },
                onRelease = { it.player = null },
                modifier = videoModifier.background(Color.Black),
            )
        }
        if (fullscreen) {
            PlayerScreen(
                live = live,
                channels = channels,
                index = playing!!,
                categoryName = categoryName,
                onZap = viewModel::zap,
                onSelect = viewModel::play,
                onExit = {
                    if (direct) {
                        viewModel.stopPlaying()
                        onHome()
                    } else {
                        viewModel.setFullscreen(false)
                    }
                },
                epg = state.epg,
                loadEpg = viewModel::loadNowNext,
                onGuide = viewModel::openGuide,
                loadVariants = viewModel::variantsOf,
                onSwitch = viewModel::switchTo,
                onRestart = viewModel::startReplay,
                guideOpen = guideOpen,
                guide = { guide(true) },
            )
        } else if (guideOpen) {
            guide(playing != null)
        } else {
            LiveScreen(
                state = state,
                channelState = listState,
                preview = {
                    if (channel != null) Preview(channel, state, playback, live.streamInfo(), viewModel::loadNowNext)
                },
                onClosePreview = viewModel::stopPlaying,
                onCategory = viewModel::selectCategory,
                onPreviewCategory = viewModel::selectCategoryWhilePlaying,
                // Primo OK: anteprima. Secondo OK sullo stesso canale: schermo intero.
                onPlay = { index ->
                    when {
                        index != playing -> viewModel.play(index)
                        playback is PlaybackState.Failed -> live?.retry()
                        else -> viewModel.setFullscreen(true)
                    }
                },
                onGuide = viewModel::openGuide,
                onHideChannel = viewModel::hideChannel,
                onHideCategory = viewModel::hideCategory,
                loadEpg = viewModel::loadNowNext,
                onReload = viewModel::reload,
                onHome = onHome,
                actions = actions,
            )
        }
    }
}

/** Colonna di destra: lo spazio del video, con sopra il suo stato, e sotto le informazioni. */
@Composable
private fun Preview(
    channel: it.michele.lumo.data.xtream.Channel,
    state: LiveState,
    playback: PlaybackState,
    streamInfo: String,
    loadEpg: suspend (Int) -> Unit,
) {
    val now = rememberNow()
    LaunchedEffect(channel.id, now / 60) {
        delay(ZAP_SETTLE_MILLIS)
        loadEpg(channel.id)
    }
    Column(
        Modifier.padding(start = 24.dp).width(PreviewLayout.videoWidth).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(PreviewLayout.videoWidth, PreviewLayout.videoHeight), contentAlignment = Alignment.Center) {
            when (playback) {
                PlaybackState.Loading -> Text("Carico il canale…", color = Color.White)
                is PlaybackState.Failed -> Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(playback.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(playback.hint, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    Text("Premi OK per riprovare", style = MaterialTheme.typography.labelLarge)
                }
                else -> Spacer(Modifier.height(0.dp))
            }
        }
        PreviewInfo(channel, state.epg[channel.id], now, streamInfo, Modifier.weight(1f))
    }
}

/**
 * Il player della diretta. Esiste solo con l'app in primo piano: con Home o standby l'unica
 * connessione viene liberata e [onStop] riporta alla lista, così il video non riparte da solo.
 */
@Composable
private fun rememberLivePlayer(credentials: XtreamCredentials, onStop: () -> Unit): LivePlayer? {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var live by remember { mutableStateOf<LivePlayer?>(null) }
    LifecycleStartEffect(credentials) {
        val player = LivePlayer(context.applicationContext, credentials, scope)
        live = player
        onStopOrDispose {
            player.release()
            live = null
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onStop() }
    return live
}

@Composable
internal fun LivePlayer?.playbackState(): PlaybackState {
    val flow = this?.state
    return if (flow != null) flow.collectAsStateWithLifecycle().value else PlaybackState.Loading
}

@Composable
internal fun LivePlayer?.streamInfo(): String {
    val flow = this?.info
    return if (flow != null) flow.collectAsStateWithLifecycle().value else ""
}

private const val ZAP_SETTLE_MILLIS = 600L
private const val RECENT_MILLIS = 10_000L
