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
import kotlinx.coroutines.launch

@Composable
fun LiveScreen(
    state: LiveState,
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
    val channelState = rememberLazyListState((lastIndex - 3).coerceAtLeast(0))
    val categoryFocus = remember { FocusRequester() }
    val channelFocus = remember { FocusRequester() }
    var inChannels by remember { mutableStateOf(true) }
    var channelTarget by remember(state.categoryId) { mutableStateOf(lastIndex) }
    val scope = rememberCoroutineScope()
    var focusedChannel by remember(state.categoryId) { mutableStateOf(lastIndex) }

    // La riga da mettere a fuoco può essere fuori schermo: prima si scorre fin lì.
    fun focusChannel() = scope.launch {
        if (channels.isEmpty()) return@launch
        if (channelState.layoutInfo.visibleItemsInfo.none { it.index == channelTarget }) {
            channelState.scrollToItem(channelTarget)
            withFrameNanos { }
        }
        channelFocus.requestFocus()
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
    // Indietro: dai canali alle categorie, dalle categorie alla Home.
    BackHandler { if (inChannels) focusCategory() else onHome() }

    Row(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp)) {
        Column(Modifier.width(240.dp).fillMaxHeight()) {
            Text(
                "▶ o ☰ su un canale: guida TV",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
            )
            LazyColumn(
                state = categoryState,
                modifier = Modifier
                    .weight(1f)
                    .focusGroup()
                    .onPreviewKeyEvent { event ->
                        if (event.key != Key.DirectionRight) return@onPreviewKeyEvent false
                        if (event.type == KeyEventType.KeyDown) focusChannel()
                        true
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(catalog.categories, key = { _, it -> it.id }) { _, category ->
                    val selected = category.id == state.categoryId
                    TvRow(
                        onClick = { focusChannel() },
                        selected = selected,
                        modifier = (if (selected) Modifier.focusRequester(categoryFocus) else Modifier)
                            .padding(horizontal = 4.dp)
                            .onFocusChanged {
                                if (it.isFocused) {
                                    inChannels = false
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
        ChannelList(
            channels = channels,
            listState = channelState,
            targetIndex = channelTarget,
            targetFocus = channelFocus,
            onSelect = onPlay,
            epg = state.epg,
            loadEpg = loadEpg,
            onFocus = { focusedChannel = it },
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp)
                .focusGroup()
                .onFocusChanged { if (it.hasFocus) inChannels = true }
                .onPreviewKeyEvent { event ->
                    val action: () -> Unit = when (event.key) {
                        Key.DirectionLeft -> ({ focusCategory() })
                        Key.DirectionRight, Key.Menu -> ({ onGuide(focusedChannel) })
                        else -> return@onPreviewKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) action()
                    true
                },
        )
    }
}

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
