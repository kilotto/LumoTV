package it.michele.lumo.ui.posters

import it.michele.lumo.R
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.xtream.Series
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import java.util.Locale
import it.michele.lumo.ui.components.SidePanel
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Title
import it.michele.lumo.data.xtream.XtreamError
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.CategoryRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.ui.components.Option
import it.michele.lumo.ui.components.OptionsMenu
import it.michele.lumo.ui.components.onMenuKey

/** Categorie a sinistra, locandine a destra. ▶ entra nella griglia, ◀ dalla prima colonna torna. */
@Composable
fun <T : Title> PosterBrowser(
    catalog: TitleCatalog<T>?,
    error: XtreamError?,
    texts: BrowserTexts,
    categoryId: String,
    /** Il titolo aperto per ultimo: il focus torna lì. */
    lastId: Int?,
    progressOf: (T) -> WatchProgress?,
    qualityOf: (T) -> String?,
    categoryState: LazyListState,
    gridState: LazyGridState,
    onCategory: (String) -> Unit,
    onOpen: (T) -> Unit,
    onLeaveGrid: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    /** Numeri dei titoli tra i Preferiti e in Da vedere, dal più recente. */
    favorites: List<Int>,
    watchlist: List<Int>,
    /** Film visti o serie completate. */
    watched: List<Int>,
    /** Titoli di «Suggeriti per te». */
    suggested: List<Int>,
    /** Voci del tasto Menu; il secondo parametro è l'elenco a schermo, se è uno dei due. */
    optionsOf: (T, SavedList?) -> List<Option>,
    /** «Cerca» in cima alle categorie: cerca sempre in tutto il catalogo. */
    search: BrowserSearch<T>,
) {
    if (catalog == null || catalog.isEmpty) {
        BrowserMessage(texts, catalog == null && error == null, error, onReload, onHome)
        return
    }
    if (search.active) {
        PosterSearch(
            title = "Cerca in ${texts.section}",
            search = search.copy(onActive = { if (!it) onLeaveGrid(); search.onActive(it) }),
            lastId = lastId,
            progressOf = progressOf,
            qualityOf = qualityOf,
            favorites = favorites,
            watchlist = watchlist,
            onOpen = onOpen,
        )
        return
    }

    val saved = when (categoryId) {
        TitleCatalog.FAVORITES_ID -> SavedList.FAVORITES
        TitleCatalog.WATCHLIST_ID -> SavedList.WATCHLIST
        TitleCatalog.WATCHED_ID -> SavedList.WATCHED
        else -> null
    }
    val movies = remember(catalog, categoryId, favorites, watchlist, watched, suggested) {
        when (saved) {
            SavedList.FAVORITES -> favorites.mapNotNull(catalog::title)
            SavedList.WATCHLIST -> watchlist.mapNotNull(catalog::title)
            SavedList.WATCHED -> watched.mapNotNull(catalog::title)
            null -> if (categoryId == TitleCatalog.SUGGESTED_ID) {
                suggested.mapNotNull(catalog::title)
            } else {
                catalog.titlesIn(categoryId)
            }
        }
    }
    val categories = catalog.categories
    val categoryIndex = categories.indexOfFirst { it.id == categoryId }.coerceAtLeast(0)
    val lastIndex = movies.indexOfFirst { it.id == lastId }

    val categoryFocus = remember { FocusRequester() }
    val topFocus = remember { FocusRequester() }
    val gridFocus = remember { FocusRequester() }
    var target by remember(categoryId) { mutableIntStateOf(lastIndex.coerceAtLeast(0)) }
    var inGrid by remember { mutableStateOf(lastId != null && movies.isNotEmpty()) }
    var menu by remember { mutableStateOf<Pair<T, List<Option>>?>(null) }
    var focusedCategory by remember { mutableIntStateOf(categoryIndex) }
    // Primo ◀ sulle categorie: compare l'avviso; il secondo, finché c'è, porta in cima.
    var topArmed by remember { mutableStateOf(false) }
    LaunchedEffect(topArmed) {
        if (topArmed) {
            delay(TOP_HINT_MILLIS)
            topArmed = false
        }
    }
    val scope = rememberCoroutineScope()

    fun focusGrid() = scope.launch {
        if (movies.isEmpty()) return@launch
        if (gridState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
            gridState.scrollToItem(target)
            withFrameNanos { }
        }
        gridFocus.requestFocus()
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
        if (inGrid) focusGrid() else focusCategory()
    }

    // La voce scelta può togliere il titolo dall'elenco: il focus si sposta prima sul vicino, così
    // non finisce perso (o su un'altra categoria) quando la locandina sparisce.
    fun choose(movie: T, option: Option) = scope.launch {
        val index = movies.indexOfFirst { it.id == movie.id }
        val neighbor = movies.getOrNull(index + 1) ?: movies.getOrNull(index - 1)
        when {
            !option.removes || index < 0 -> option.action()
            neighbor == null -> {
                focusCategory().join()
                option.action()
            }
            else -> {
                target = movies.indexOf(neighbor)
                withFrameNanos { }
                focusGrid().join()
                option.action()
                // Il vicino può essere scalato di un posto.
                target = minOf(index, movies.size - 2)
            }
        }
    }
    menu?.let { (movie, options) ->
        OptionsMenu(movie.name, options, onChoose = { choose(movie, it) }, onClose = { menu = null })
    }
    // Indietro: dalle locandine alle categorie, dalle categorie alla Home.
    BackHandler { if (inGrid) focusCategory() else onHome() }

    Row(Modifier.fillMaxSize()) {
        SidePanel(texts.section, compact = true) {
            CategoryRow(
                "Cerca",
                count = null,
                selected = false,
                onClick = {
                    // Tornando dalla ricerca il focus riparte dalle categorie, non da un titolo.
                    onLeaveGrid()
                    search.onActive(true)
                },
                icon = R.drawable.ic_search,
                divider = true,
            )
            LazyColumn(
                state = categoryState,
                modifier = Modifier
                    .weight(1f)
                    .focusGroup()
                    .onPreviewKeyEvent { event ->
                        val down = event.type == KeyEventType.KeyDown
                        when (event.key) {
                            Key.DirectionRight -> if (down) focusGrid()
                            Key.DirectionLeft -> if (down && event.nativeKeyEvent.repeatCount == 0) {
                                when {
                                    focusedCategory == 0 -> Unit
                                    topArmed -> {
                                        topArmed = false
                                        scope.launch {
                                            categoryState.scrollToItem(0)
                                            withFrameNanos { }
                                            topFocus.requestFocus()
                                        }
                                    }
                                    else -> topArmed = true
                                }
                            }
                            // Agli estremi il focus non deve saltare sulle locandine.
                            Key.DirectionUp -> return@onPreviewKeyEvent false
                            Key.DirectionDown -> return@onPreviewKeyEvent focusedCategory == categories.lastIndex
                            else -> return@onPreviewKeyEvent false
                        }
                        true
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(categories, key = { _, it -> it.id }) { index, category ->
                    val selected = category.id == categoryId
                    val icon = when (category.id) {
                        TitleCatalog.FAVORITES_ID -> R.drawable.ic_heart
                        TitleCatalog.WATCHLIST_ID -> R.drawable.ic_bookmark
                        TitleCatalog.RECENT_ID -> R.drawable.ic_clock
                        TitleCatalog.TOP_RATED_ID -> R.drawable.ic_star
                        TitleCatalog.SUGGESTED_ID -> R.drawable.ic_suggested
                        TitleCatalog.WATCHED_ID -> R.drawable.ic_check
                        TitleCatalog.ALL_ID -> R.drawable.ic_grid
                        else -> null
                    }
                    val count = when (category.id) {
                        TitleCatalog.FAVORITES_ID -> favorites.count { catalog.title(it) != null }
                        TitleCatalog.WATCHLIST_ID -> watchlist.count { catalog.title(it) != null }
                        TitleCatalog.WATCHED_ID -> watched.count { catalog.title(it) != null }
                        TitleCatalog.SUGGESTED_ID -> suggested.size
                        // Liste lunghe per natura: il totale non dice nulla.
                        TitleCatalog.RECENT_ID, TitleCatalog.TOP_RATED_ID -> null
                        else -> catalog.titlesIn(category.id).size
                    }
                    CategoryRow(
                        category.name,
                        count,
                        selected,
                        onClick = { focusGrid() },
                        icon = icon,
                        // Fino a qui le voci dell'app, poi quelle del fornitore.
                        divider = category.id == TitleCatalog.ALL_ID,
                        modifier = (if (selected) Modifier.focusRequester(categoryFocus) else Modifier)
                            .then(if (index == 0) Modifier.focusRequester(topFocus) else Modifier)
                            .onFocusChanged {
                                if (it.isFocused) {
                                    // Tornando alle categorie, la griglia ricomincia dal primo film.
                                    if (inGrid) {
                                        target = 0
                                        scope.launch { gridState.scrollToItem(0) }
                                        onLeaveGrid()
                                    }
                                    inGrid = false
                                    if (focusedCategory != index) topArmed = false
                                    focusedCategory = index
                                    if (!selected) {
                                        onCategory(category.id)
                                        scope.launch { gridState.scrollToItem(0) }
                                    }
                                }
                            },
                    )
                }
            }
            // In fondo, per non spostare le categorie quando compare.
            if (topArmed) {
                Text(
                    "Premi ancora ◀ per andare in cima",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, top = 24.dp, end = 32.dp)) {
            // Il titolo c'è solo con il focus sulle locandine: sulle categorie non se ne è scelta nessuna.
            val shown = if (inGrid) movies.getOrNull(target) ?: movies.firstOrNull() else null
            FocusedTitle(
                item = shown,
                quality = shown?.let(qualityOf),
                progress = shown?.let(progressOf),
                category = categories.getOrNull(categoryIndex)?.name.orEmpty().takeIf { texts.showCategory }.orEmpty(),
                count = texts.count(movies.size),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        if (movies.isEmpty()) {
            Text(
                when (saved) {
                    SavedList.FAVORITES -> "Ancora nessun preferito. Premi ☰ su una locandina per aggiungerne uno."
                    SavedList.WATCHLIST -> "Non c'è niente da vedere. Premi ☰ su una locandina per aggiungere un titolo."
                    SavedList.WATCHED -> texts.nothingWatched
                    null -> if (categoryId == TitleCatalog.SUGGESTED_ID) texts.nothingSuggested else texts.empty
                },
                modifier = Modifier.padding(start = 12.dp, top = 24.dp),
            )
        } else LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            state = gridState,
            modifier = Modifier
                .weight(1f)
                .focusGroup()
                .onFocusChanged {
                    if (it.hasFocus) {
                        inGrid = true
                        topArmed = false
                    }
                },
            // Margine per la locandina ingrandita.
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(movies, key = { _, it -> it.id }) { index, movie ->
                PosterCard(
                    item = movie,
                    progress = progressOf(movie),
                    quality = qualityOf(movie),
                    onClick = { onOpen(movie) },
                    mark = when (movie.id) {
                        in favorites -> SavedList.FAVORITES
                        in watchlist -> SavedList.WATCHLIST
                        else -> null
                    },
                    modifier = (if (index == target) Modifier.focusRequester(gridFocus) else Modifier)
                        .onFocusChanged { if (it.isFocused) target = index }
                        .onMenuKey { menu = movie to optionsOf(movie, saved) }
                        .onPreviewKeyEvent { event ->
                            val down = event.type == KeyEventType.KeyDown
                            when (event.key) {
                                Key.DirectionLeft -> {
                                    if (index % COLUMNS != 0) return@onPreviewKeyEvent false
                                    if (down) focusCategory()
                                }
                                // Ai bordi il focus non deve finire sulle categorie.
                                Key.DirectionRight ->
                                    return@onPreviewKeyEvent index % COLUMNS == COLUMNS - 1 || index == movies.lastIndex
                                Key.DirectionUp -> return@onPreviewKeyEvent index < COLUMNS
                                Key.DirectionDown -> {
                                    if (index + COLUMNS <= movies.lastIndex) return@onPreviewKeyEvent false
                                    // L'ultima riga può essere incompleta: si va sull'ultimo film.
                                    if (down && index / COLUMNS < movies.lastIndex / COLUMNS) {
                                        target = movies.lastIndex
                                        scope.launch {
                                            // Il richiedente del focus passa alla nuova riga al fotogramma dopo.
                                            withFrameNanos { }
                                            focusGrid()
                                        }
                                    }
                                }
                                else -> return@onPreviewKeyEvent false
                            }
                            true
                        },
                )
            }
        }
        }
    }
}

/**
 * In testa alla griglia il titolo a fuoco, per intero; a destra cosa si sta sfogliando. L'altezza è
 * fissa, così la griglia non si muove scorrendo. La trama no: andrebbe chiesta al server a ogni passo.
 */
@Composable
private fun FocusedTitle(
    item: Title?,
    quality: String?,
    progress: WatchProgress?,
    category: String,
    count: String,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth().height(HEADER_HEIGHT), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (item != null) {
                val (name, titleYear) = remember(item.name) { MovieTitles.split(item.name) }
                Text(
                    name,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val facts = listOfNotNull(
                    titleYear ?: (item as? Series)?.releaseDate?.let(MovieTitles::year),
                    item.rating.takeIf { it > 0 }?.let { "★ " + String.format(Locale.ITALY, "%.1f", it) },
                    quality,
                )
                Text(facts.joinToString("   ·   "), style = MaterialTheme.typography.bodyMedium, color = muted)
                if (progress?.resumable == true) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProgressLine(progress.fraction, Modifier.width(200.dp))
                        val left = ((progress.durationMillis - progress.positionMillis) / 60_000).coerceAtLeast(1)
                        Text("Restano $left min", style = MaterialTheme.typography.labelSmall, color = muted)
                    }
                }
            }
        }
        Text(if (category.isEmpty()) count else "$category  ·  $count", style = MaterialTheme.typography.labelLarge, color = muted, maxLines = 1)
    }
}

private val HEADER_HEIGHT = 90.dp
private const val COLUMNS = 5
private const val TOP_HINT_MILLIS = 3_000L

/** Le frasi che cambiano tra Film e Serie. */
data class BrowserTexts(
    /** Titolo del pannello delle categorie. */
    val section: String,
    val count: (Int) -> String,
    val loading: String,
    val empty: String,
    val nothingWatched: String,
    val nothingSuggested: String,
    /** In alto a destra, la categoria accanto al conteggio: nelle Serie è già nel pannello a sinistra. */
    val showCategory: Boolean = true,
)

@Composable
private fun BrowserMessage(
    texts: BrowserTexts,
    loading: Boolean,
    error: XtreamError?,
    onReload: () -> Unit,
    onHome: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler { onHome() }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 58.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            when {
                loading -> texts.loading
                error != null -> error.title
                else -> texts.empty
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
