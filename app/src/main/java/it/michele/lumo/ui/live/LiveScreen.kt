package it.michele.lumo.ui.live

import androidx.compose.foundation.layout.fillMaxWidth
import it.michele.lumo.R
import it.michele.lumo.ui.components.ContentHeader
import it.michele.lumo.ui.components.SidePanel
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.widthIn
import it.michele.lumo.ui.guide.CategoryChip
import it.michele.lumo.ui.guide.GuideCategory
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
import it.michele.lumo.data.xtream.Category
import it.michele.lumo.ui.components.CategoryRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import it.michele.lumo.data.catalog.LiveCatalog
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.ui.components.Option
import it.michele.lumo.ui.components.OptionsMenu
import it.michele.lumo.ui.library.SavedActions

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
    onPreviewCategory: (String) -> Unit,
    onPlay: (Int) -> Unit,
    onGuide: (Int) -> Unit,
    onHideChannel: (Int) -> Unit,
    onHideCategory: (String) -> Unit,
    loadEpg: suspend (Int) -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    actions: SavedActions,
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
    val playingIndex = state.playing?.takeIf { it != NOT_LISTED }
    val categoryFocus = remember { FocusRequester() }
    val channelFocus = remember { FocusRequester() }
    var inChannels by remember { mutableStateOf(true) }
    var channelTarget by remember(state.categoryId) { mutableStateOf(lastIndex) }
    val scope = rememberCoroutineScope()
    var focusedChannel by remember(state.categoryId) { mutableStateOf(lastIndex) }
    // Il canale scelto o di cui si è aperta la guida: è lì che torna il focus.
    LaunchedEffect(state.lastChannelId) { channelTarget = lastIndex }
    var focusedCategory by remember { mutableStateOf(categoryIndex) }
    var menu by remember { mutableStateOf<Pair<Int, List<Option>>?>(null) }
    // Spostamento di un preferito: il canale e l'ordine di prima, per annullare.
    var moving by remember { mutableStateOf<Pair<Int, List<Saved>>?>(null) }
    // OK conferma al rilascio, ma solo di una pressione cominciata qui (non di quella sul menu).
    var confirming by remember { mutableStateOf(false) }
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
        // Con i Preferiti vuoti non c'è un canale su cui andare.
        if (channels.isEmpty()) focusCategory() else focusChannel()
    }
    val inFavorites = state.categoryId == LiveCatalog.FAVORITES_ID
    fun categoryCount(id: String) =
        if (id == LiveCatalog.FAVORITES_ID) state.favorites.count { catalog.channel(it) != null } else catalog.channels(id).size
    // Menu di una categoria del fornitore (non Preferiti né Tutti i canali).
    var categoryMenu by remember { mutableStateOf<Category?>(null) }
    // In anteprima: il nome della categoria sopra i canali, con il suo menu per cambiarla senza fermare il video.
    var previewMenu by remember { mutableStateOf(false) }
    var chipFocused by remember { mutableStateOf(false) }
    fun hideCategory(category: Category) = scope.launch {
        // La riga sta per sparire: prima si sceglie e si mette a fuoco la vicina.
        val index = catalog.categories.indexOfFirst { it.id == category.id }
        val neighbor = catalog.categories.getOrNull(index + 1) ?: catalog.categories.getOrNull(index - 1)
        if (neighbor != null) {
            onCategory(neighbor.id)
            withFrameNanos { }
            withFrameNanos { }
            focusCategory().join()
        }
        onHideCategory(category.id)
    }
    fun openMenu(index: Int) {
        val channel = channels.getOrNull(index) ?: return
        val saved = Saved(SavedKind.CHANNEL, channel.id)
        menu = index to actions.options(saved, SavedList.FAVORITES.takeIf { inFavorites }) + listOfNotNull(
            Option("Sposta") {
                confirming = false
                channelTarget = index
                moving = channel.id to actions.library.favorites
            }.takeIf { inFavorites && channels.size > 1 },
            Option("Guida TV") { onGuide(index) },
            // Dai Preferiti non si nasconde: il canale vi resta comunque.
            Option("Nascondi canale", removes = true) { onHideChannel(channel.id) }.takeIf { !inFavorites },
        )
    }
    // Come nelle griglie: se il canale sta per sparire, il focus si sposta prima sul vicino.
    fun choose(index: Int, option: Option) = scope.launch {
        val neighbor = if (index + 1 <= channels.lastIndex) index + 1 else index - 1
        when {
            !option.removes -> option.action()
            neighbor < 0 -> {
                option.action()
                withFrameNanos { }
                focusCategory()
            }
            else -> {
                channelTarget = neighbor
                withFrameNanos { }
                focusChannel().join()
                option.action()
                channelTarget = minOf(index, channels.size - 2)
                focusedChannel = channelTarget
            }
        }
    }
    fun moveBy(step: Int) {
        val id = moving?.first ?: return
        val index = channels.indexOfFirst { it.id == id }
        val other = channels.getOrNull(index + step) ?: return
        // La lista resta dov'è: senza questo seguirebbe la riga spostata quando è la prima a schermo.
        channelState.requestScrollToItem(channelState.firstVisibleItemIndex, channelState.firstVisibleItemScrollOffset)
        actions.moveFavorite(Saved(SavedKind.CHANNEL, id), Saved(SavedKind.CHANNEL, other.id))
    }
    // La riga spostata si porta dietro il focus, anche quando esce dallo schermo.
    val movingIndex = moving?.let { (id, _) -> channels.indexOfFirst { it.id == id } } ?: -1
    LaunchedEffect(movingIndex) {
        if (movingIndex < 0) return@LaunchedEffect
        channelTarget = movingIndex
        focusedChannel = movingIndex
        withFrameNanos { }
        val shown = channelState.layoutInfo.visibleItemsInfo
        val first = channelState.firstVisibleItemIndex
        // Le righe tagliate ai bordi non contano come visibili.
        if (movingIndex <= first) {
            channelState.scrollToItem((movingIndex - 1).coerceAtLeast(0))
        } else if (movingIndex >= first + shown.size - 2) {
            channelState.scrollToItem((movingIndex - shown.size + 3).coerceAtLeast(0))
        }
        withFrameNanos { }
        channelFocus.requestFocus()
    }
    if (previewMenu) {
        OptionsMenu(
            "Categoria",
            catalog.categories.map { item ->
                Option("${item.name}  ·  ${categoryCount(item.id)}") {
                    if (categoryCount(item.id) > 0 && item.id != state.categoryId) {
                        onPreviewCategory(item.id)
                        scope.launch {
                            channelState.scrollToItem(0)
                            delay(150)
                            focusChannel()
                        }
                    }
                }
            },
            onChoose = { it.action() },
            onClose = { previewMenu = false },
            initial = categoryIndex,
        )
    }
    categoryMenu?.let { category ->
        OptionsMenu(
            category.name,
            listOf(Option("Nascondi categoria", removes = true) { }),
            onChoose = { hideCategory(category) },
            onClose = { categoryMenu = null },
        )
    }
    menu?.let { (index, options) ->
        OptionsMenu(
            channels.getOrNull(index)?.name.orEmpty(),
            options,
            onChoose = { choose(index, it) },
            onClose = { menu = null },
        )
    }
    LaunchedEffect(state.playing, keyPresses, moving == null, previewMenu, chipFocused) {
        val playing = playingIndex ?: return@LaunchedEffect
        if (moving != null || previewMenu || chipFocused) return@LaunchedEffect
        delay(PREVIEW_IDLE_MILLIS)
        channelTarget = playing
        withFrameNanos { }
        focusChannel()
    }
    // Indietro: dai canali alle categorie, dalle categorie alla Home.
    BackHandler {
        val undo = moving
        when {
            undo != null -> {
                actions.restoreFavorites(undo.second)
                moving = null
                channelTarget = channels.indexOfFirst { it.id == undo.first }.coerceAtLeast(0)
            }
            previewing && chipFocused -> focusChannel()
            previewing -> onClosePreview()
            inChannels -> focusCategory()
            else -> onHome()
        }
    }

    // L'anteprima ha misure sue, legate alla posizione del video: i pannelli sono solo nella lista.
    val margins = if (previewing) Modifier.padding(horizontal = 40.dp, vertical = 24.dp) else Modifier
    Row(Modifier.fillMaxSize().then(margins)) {
        if (!previewing) {
            SidePanel("TV in diretta", compact = true) {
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
                        val count = if (category.id == LiveCatalog.FAVORITES_ID) {
                            state.favorites.count { catalog.channel(it) != null }
                        } else {
                            catalog.channels(category.id).size
                        }
                        val icon = when (category.id) {
                            LiveCatalog.FAVORITES_ID -> R.drawable.ic_heart
                            LiveCatalog.ALL_ID -> R.drawable.ic_grid
                            else -> null
                        }
                        CategoryRow(
                            category.name,
                            count,
                            selected,
                            onClick = { focusChannel() },
                            onLongClick = if (icon == null) ({ categoryMenu = category }) else null,
                            icon = icon,
                            // Le prime due voci sono dell'app, le altre del fornitore.
                            divider = category.id == LiveCatalog.ALL_ID,
                            modifier = (if (selected) Modifier.focusRequester(categoryFocus) else Modifier)
                                .then(if (index == 0) Modifier.focusRequester(topFocus) else Modifier)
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
                        )
                    }
                }
                if (topArmed) {
                    Text(
                        "Premi ancora ◀ per andare in cima",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp),
                    )
                }
            }
        }
        val column = if (previewing) {
            Modifier.width(PreviewLayout.listWidth)
        } else {
            Modifier.weight(1f).padding(start = 16.dp, top = 24.dp, end = 32.dp)
        }
        Column(column.fillMaxHeight()) {
            if (previewing) {
                val name = catalog.categories.firstOrNull { it.id == state.categoryId }?.name.orEmpty()
                CategoryChip(
                    GuideCategory(state.categoryId, name, channels.size),
                    chipFocused,
                    Modifier
                        .padding(start = 8.dp, bottom = 8.dp)
                        .widthIn(max = 420.dp)
                        .onFocusChanged { chipFocused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            val down = event.type == KeyEventType.KeyDown
                            when (event.key) {
                                Key.DirectionDown -> if (down && event.nativeKeyEvent.repeatCount == 0) focusChannel()
                                Key.DirectionUp, Key.DirectionLeft, Key.DirectionRight -> Unit
                                else -> return@onPreviewKeyEvent false
                            }
                            true
                        }
                        .clickable { previewMenu = true },
                )
            } else {
                ContentHeader(
                    state.catalog.categories.firstOrNull { it.id == state.categoryId }?.name.orEmpty(),
                    if (channels.size == 1) "1 canale" else "${channels.size} canali",
                    Modifier.padding(horizontal = 8.dp),
                )
            }
        if (channels.isEmpty()) {
            Text(
                if (inFavorites) {
                    "Ancora nessun canale preferito. Tieni premuto OK su un canale per aggiungerlo."
                } else {
                    "Nessun canale in questa categoria."
                },
                modifier = Modifier.padding(start = 8.dp, top = 24.dp),
            )
        } else ChannelList(
            channels = channels,
            favorites = state.favorites,
            movingId = moving?.first,
            onLongSelect = ::openMenu,
            listState = channelState,
            targetIndex = channelTarget,
            targetFocus = channelFocus,
            onSelect = onPlay,
            selectedId = state.playing?.let { channels.getOrNull(it)?.id },
            showReplayMark = !previewing,
            wide = !previewing,
            epg = state.epg,
            loadEpg = loadEpg,
            onFocus = { focusedChannel = it },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .focusGroup()
                .onFocusChanged {
                    if (it.hasFocus) {
                        inChannels = true
                        topArmed = false
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (moving != null) {
                        val down = event.type == KeyEventType.KeyDown
                        val first = down && event.nativeKeyEvent.repeatCount == 0
                        when (event.key) {
                            Key.DirectionUp -> if (down) moveBy(-1)
                            Key.DirectionDown -> if (down) moveBy(1)
                            Key.DirectionCenter, Key.Enter -> when {
                                first -> confirming = true
                                !down && confirming -> moving = null
                            }
                            Key.DirectionLeft, Key.DirectionRight, Key.Menu -> Unit
                            else -> return@onPreviewKeyEvent false
                        }
                        return@onPreviewKeyEvent true
                    }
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
        }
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
