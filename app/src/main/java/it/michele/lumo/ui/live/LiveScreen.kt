package it.michele.lumo.ui.live

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.TvRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Categorie e canali. ▶ va un passo avanti (canali, anteprima, guida) e ◀ torna indietro.
 * Con un canale in anteprima le categorie spariscono e a destra c'è [preview]
 * (il video lo disegna [LiveArea] nello spazio lasciato libero).
 */
@Composable
fun LiveScreen(
    state: LiveState,
    channelState: LazyListState,
    preview: @Composable () -> Unit,
    onClosePreview: () -> Unit,
    onCategory: (String) -> Unit,
    onPlay: (Int) -> Unit,
    onGuide: (Int) -> Unit,
    loadEpg: suspend (Int) -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
) {
    val catalog = state.catalog
    if (catalog == null || catalog.isEmpty) {
        LiveMessage(state, onReload, onHome)
        return
    }

    val channels = state.channels
    val lastIndex = channels.indexOfFirst { it.id == state.lastChannelId }.coerceAtLeast(0)
    val categoryIndex = catalog.categories.indexOfFirst { it.id == state.categoryId }.coerceAtLeast(0)

    val categoryState = rememberLazyListState((categoryIndex - 3).coerceAtLeast(0))
    val previewing = state.playing != null
    val categoryFocus = remember { FocusRequester() }
    val channelFocus = remember { FocusRequester() }
    var inChannels by remember { mutableStateOf(true) }
    var channelTarget by remember(state.categoryId) { mutableStateOf(lastIndex) }
    val scope = rememberCoroutineScope()
    var focusedChannel by remember(state.categoryId) { mutableStateOf(lastIndex) }
    // Il canale scelto o di cui si è aperta la guida: è lì che torna il focus.
    LaunchedEffect(state.lastChannelId) { channelTarget = lastIndex }
    var focusedCategory by remember { mutableStateOf(categoryIndex) }
    val topFocus = remember { FocusRequester() }
    // Primo ◀ sulle categorie: compare l'avviso; il secondo, finché c'è, porta in cima.
    var topArmed by remember { mutableStateOf(false) }
    LaunchedEffect(topArmed) {
        if (topArmed) {
            delay(TOP_HINT_MILLIS)
            topArmed = false
        }
    }

    // In anteprima, dopo qualche secondo senza tasti il focus torna sul canale che si vede.
    var keyPresses by remember { mutableStateOf(0) }

    // La riga da mettere a fuoco può essere fuori schermo: prima si scorre fin lì.
    fun focusChannel() = scope.launch {
        if (channels.isEmpty()) return@launch
        if (channelState.layoutInfo.visibleItemsInfo.none { it.index == channelTarget }) {
            channelState.scrollToItem(channelTarget)
            withFrameNanos { }
        }
        channelFocus.requestFocus()
    }

    fun focusTopCategory() = scope.launch {
        categoryState.scrollToItem(0)
        withFrameNanos { }
        topFocus.requestFocus()
    }

    fun focusCategory() = scope.launch {
        if (categoryState.layoutInfo.visibleItemsInfo.none { it.index == categoryIndex }) {
            categoryState.scrollToItem(categoryIndex)
            withFrameNanos { }
        }
        categoryFocus.requestFocus()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        focusChannel()
    }
    LaunchedEffect(state.playing, keyPresses) {
        val playing = state.playing ?: return@LaunchedEffect
        delay(PREVIEW_IDLE_MILLIS)
        channelTarget = playing
        withFrameNanos { }
        focusChannel()
    }
    // Indietro: dai canali alle categorie, dalle categorie alla Home.
    BackHandler {
        when {
            previewing -> onClosePreview()
            inChannels -> focusCategory()
            else -> onHome()
        }
    }

    Row(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp)) {
        if (!previewing) {
            Column(Modifier.width(240.dp).fillMaxHeight()) {
                Text(
                    when {
                        topArmed -> "Premi ancora ◀ per andare in cima"
                        inChannels -> "▶ anteprima  ·  ☰ guida TV"
                        else -> "◀ ◀ torna in cima alle categorie"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (topArmed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
                )
                LazyColumn(
                    state = categoryState,
                    modifier = Modifier
                        .weight(1f)
                        .focusGroup()
                        .onPreviewKeyEvent { event ->
                            val down = event.type == KeyEventType.KeyDown
                            when (event.key) {
                                Key.DirectionRight -> if (down) focusChannel()
                                Key.DirectionLeft -> if (down && event.nativeKeyEvent.repeatCount == 0) {
                                    when {
                                        focusedCategory == 0 -> Unit
                                        topArmed -> {
                                            topArmed = false
                                            focusTopCategory()
                                        }
                                        else -> topArmed = true
                                    }
                                }
                                else -> return@onPreviewKeyEvent false
                            }
                            true
                        },
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(catalog.categories, key = { _, it -> it.id }) { index, category ->
                        val selected = category.id == state.categoryId
                        TvRow(
                            onClick = { focusChannel() },
                            selected = selected,
                            modifier = (if (selected) Modifier.focusRequester(categoryFocus) else Modifier)
                                .then(if (index == 0) Modifier.focusRequester(topFocus) else Modifier)
                                .padding(horizontal = 4.dp)
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        inChannels = false
                                        if (focusedCategory != index) topArmed = false
                                        focusedCategory = index
                                        if (!selected) {
                                            onCategory(category.id)
                                            scope.launch { channelState.scrollToItem(0) }
                                        }
                                    }
                                },
                        ) {
                            Text(category.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        ChannelList(
            channels = channels,
            listState = channelState,
            targetIndex = channelTarget,
            targetFocus = channelFocus,
            onSelect = onPlay,
            selectedId = state.playing?.let { channels.getOrNull(it)?.id },
            showReplayMark = !previewing,
            epg = state.epg,
            loadEpg = loadEpg,
            onFocus = { focusedChannel = it },
            modifier = Modifier
                .then(if (previewing) Modifier.width(PreviewLayout.listWidth) else Modifier.weight(1f))
                .padding(start = if (previewing) 0.dp else 16.dp)
                .focusGroup()
                .onFocusChanged {
                    if (it.hasFocus) {
                        inChannels = true
                        topArmed = false
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) keyPresses++
                    val action: () -> Unit = when (event.key) {
                        Key.DirectionLeft -> ({ if (previewing) onClosePreview() else focusCategory() })
                        // ▶ apre l'anteprima; sul canale che si vede già, la guida.
                        Key.DirectionRight -> ({
                            if (focusedChannel == state.playing) onGuide(focusedChannel) else onPlay(focusedChannel)
                        })
                        Key.Menu -> ({ onGuide(focusedChannel) })
                        else -> return@onPreviewKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) action()
                    true
                },
        )
        if (previewing) preview()
    }
}

private const val TOP_HINT_MILLIS = 3_000L
private const val PREVIEW_IDLE_MILLIS = 5_000L

@Composable
private fun LiveMessage(state: LiveState, onReload: () -> Unit, onHome: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler { onHome() }
    val error = state.error
    val loading = state.catalog == null && error == null

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 58.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            when {
                loading -> "Carico i canali…"
                error != null -> error.title
                else -> "Nessun canale disponibile"
            },
            style = MaterialTheme.typography.headlineMedium,
        )
        if (error != null) Text(error.hint)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LumoButton("Riprova", onReload, Modifier.focusRequester(focus))
            LumoButton("Home", onHome)
        }
    }
}
