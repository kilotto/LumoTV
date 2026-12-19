package it.michele.lumo.ui.posters

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.data.catalog.CatalogSearch
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Title
import it.michele.lumo.ui.search.FIRST_KEY
import it.michele.lumo.ui.search.SearchKeyboard
import it.michele.lumo.ui.search.keyboardWidth
import it.michele.lumo.ui.theme.RowPanel
import kotlinx.coroutines.launch
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import it.michele.lumo.data.catalog.TitleCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** La ricerca dentro Film o Serie: cerca sempre in tutto il catalogo, mai nella categoria scelta. */
data class BrowserSearch<T>(
    val active: Boolean,
    val query: String,
    val results: List<T>,
    val onActive: (Boolean) -> Unit,
    val onQuery: (String) -> Unit,
)

/**
 * Tastiera a sinistra, locandine trovate a destra. Indietro dai risultati torna alla tastiera,
 * dalla tastiera alla lista. [lastId] è il titolo aperto per ultimo: rientrando il focus va lì.
 */
@Composable
fun <T : Title> PosterSearch(
    title: String,
    search: BrowserSearch<T>,
    lastId: Int?,
    progressOf: (T) -> WatchProgress?,
    qualityOf: (T) -> String?,
    favorites: List<Int>,
    watchlist: List<Int>,
    onOpen: (T) -> Unit,
) {
    val keyFocus = remember { FocusRequester() }
    val gridFocus = remember { FocusRequester() }
    var key by remember { mutableStateOf(FIRST_KEY) }
    var inResults by remember { mutableStateOf(false) }
    val gridState: LazyGridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val results = search.results
    val lastIndex = results.indexOfFirst { it.id == lastId }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        if (lastIndex >= 0) {
            gridState.scrollToItem(lastIndex)
            withFrameNanos { }
            gridFocus.requestFocus()
        } else {
            keyFocus.requestFocus()
        }
    }
    BackHandler { if (inResults) scope.launch { keyFocus.requestFocus() } else search.onActive(false) }

    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxHeight().background(RowPanel)
                .padding(start = 32.dp, top = 24.dp, bottom = 24.dp, end = 20.dp)
                .onFocusChanged { if (it.hasFocus) inResults = false },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Box(
                Modifier.width(keyboardWidth)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    search.query.ifEmpty { "Scrivi un nome" }.uppercase(),
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                    color = if (search.query.isEmpty()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            SearchKeyboard(search.query, search.onQuery, key, { key = it }, keyFocus, Modifier.focusGroup())
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, top = 24.dp, end = 32.dp)) {
            val message = when {
                !CatalogSearch.isLongEnough(search.query) -> "Cerca in tutto il catalogo: bastano 2 lettere."
                results.isEmpty() -> "Nessun risultato per «${search.query.trim()}»."
                results.size >= SEARCH_LIMIT -> "Primi $SEARCH_LIMIT risultati: scrivi di più per restringere."
                else -> "${results.size} risultati"
            }
            Text(
                message,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(COLUMNS),
                state = gridState,
                modifier = Modifier.weight(1f).focusGroup().onFocusChanged { if (it.hasFocus) inResults = true },
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(results, key = { _, it -> it.id }) { index, item ->
                    PosterCard(
                        item = item,
                        progress = progressOf(item),
                        quality = qualityOf(item),
                        onClick = { onOpen(item) },
                        mark = when (item.id) {
                            in favorites -> SavedList.FAVORITES
                            in watchlist -> SavedList.WATCHLIST
                            else -> null
                        },
                        modifier = if (index == lastIndex) Modifier.focusRequester(gridFocus) else Modifier,
                    )
                }
            }
        }
    }
}

private const val COLUMNS = 4

/** Ricerca in tutto il catalogo Film o Serie: indice e risultati si calcolano fuori dal thread principale. */
@Composable
fun <T : Title> rememberBrowserSearch(
    catalog: TitleCatalog<T>?,
    pick: (CatalogSearch, String) -> List<T>,
    build: (List<T>) -> CatalogSearch,
): BrowserSearch<T> {
    var active by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val index by produceState<CatalogSearch?>(null, catalog) {
        value = catalog?.let { withContext(Dispatchers.Default) { build(it.titlesIn(TitleCatalog.ALL_ID)) } }
    }
    val results by produceState(emptyList<T>(), index, query) {
        val ready = index
        if (ready == null || !CatalogSearch.isLongEnough(query)) {
            value = emptyList()
            return@produceState
        }
        // Si aspetta che si smetta di scrivere; una nuova lettera annulla questa ricerca.
        delay(TYPING_MILLIS)
        value = withContext(Dispatchers.Default) { pick(ready, query) }
    }
    return BrowserSearch(
        active = active,
        query = query,
        results = results,
        onActive = { active = it },
        onQuery = { if (it.length <= MAX_QUERY) query = it },
    )
}

private const val TYPING_MILLIS = 250L
private const val MAX_QUERY = 40
private const val SEARCH_LIMIT = 300
