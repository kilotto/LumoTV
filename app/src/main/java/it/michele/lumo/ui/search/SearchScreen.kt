package it.michele.lumo.ui.search

import it.michele.lumo.ui.theme.RowPanel
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.data.catalog.CatalogSearch
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.data.xtream.XtreamError
import it.michele.lumo.ui.components.rememberNow
import it.michele.lumo.ui.home.NowCard
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.OptionsMenu
import it.michele.lumo.ui.home.CardRow
import it.michele.lumo.ui.home.HomeCard
import it.michele.lumo.ui.home.HomeRow
import it.michele.lumo.ui.home.HomeSpot
import kotlinx.coroutines.launch

/**
 * Tastiera a sinistra, risultati a destra in righe. Indietro dai risultati torna alla tastiera,
 * dalla tastiera alla Home. [spot] è il risultato aperto per ultimo: rientrando il focus va lì.
 */
@Composable
fun SearchScreen(
    query: String,
    /** Il testo a cui si riferiscono le [rows]. */
    answered: String,
    rows: List<HomeRow>,
    loading: Boolean,
    error: XtreamError?,
    spot: MutableState<HomeSpot?>,
    column: LazyListState,
    epg: Map<Int, List<Programme>>,
    loadEpg: suspend (Int) -> Unit,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val keyFocus = remember { FocusRequester() }
    val cardFocus = remember { FocusRequester() }
    var key by remember { mutableStateOf(FIRST_KEY) }
    var inResults by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<HomeCard?>(null) }
    var settled by remember { mutableStateOf(false) }
    val start = remember { spot.value }
    // Con risultati nuovi le righe ripartono dall'inizio.
    val rowStates = remember(answered) { mutableMapOf<String, LazyListState>() }
    val scope = rememberCoroutineScope()
    val now = rememberNow()
    var activeRow by remember { mutableStateOf<String?>(null) }

    fun type(text: String) {
        spot.value = null
        column.requestScrollToItem(0)
        onQuery(text)
    }

    /** false se il risultato non c'è più. */
    suspend fun focusStart(): Boolean {
        val wanted = start ?: return false
        val rowIndex = rows.indexOfFirst { it.id == wanted.row }
        val index = rows.getOrNull(rowIndex)?.cards?.indexOfFirst { it.key == wanted.key } ?: -1
        if (index < 0) return false
        if (column.layoutInfo.visibleItemsInfo.none { it.index == rowIndex }) column.scrollToItem(rowIndex)
        withFrameNanos { }
        rowStates[wanted.row]?.let { row ->
            if (row.layoutInfo.visibleItemsInfo.none { it.index == index }) row.scrollToItem(index)
        }
        withFrameNanos { }
        cardFocus.requestFocus()
        return true
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        if (!focusStart()) keyFocus.requestFocus()
        settled = true
    }
    BackHandler { if (inResults) scope.launch { keyFocus.requestFocus() } else onBack() }

    menu?.let { card ->
        OptionsMenu(card.title, card.options, onChoose = { it.action() }, onClose = { menu = null })
    }

    Box(Modifier.fillMaxSize()) {
        // Riceve il focus finché quello giusto non è pronto a mostrarlo.
        Box(Modifier.size(1.dp).focusProperties { canFocus = !settled }.focusable())
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxHeight().background(RowPanel)
                    .padding(start = 32.dp, top = 24.dp, bottom = 24.dp, end = 20.dp)
                    .onFocusChanged { if (it.hasFocus) { inResults = false; activeRow = null } },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Cerca", style = MaterialTheme.typography.headlineSmall)
                Box(
                    Modifier.width(keyboardWidth)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        query.ifEmpty { "Scrivi un nome" }.uppercase(),
                        maxLines = 1,
                        // Di un testo lungo conta la fine, dove si sta scrivendo.
                        overflow = TextOverflow.StartEllipsis,
                        color = if (query.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                SearchKeyboard(query, ::type, key, { key = it }, keyFocus, Modifier.focusGroup())
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 24.dp)) {
                if (error != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${error.title}. ${error.hint}", Modifier.weight(1f))
                        LumoButton("Riprova", {
                            // Il pulsante sparisce: il focus passa prima alla tastiera.
                            keyFocus.requestFocus()
                            onRetry()
                        })
                    }
                }
                val message = when {
                    !CatalogSearch.isLongEnough(query) -> "Canali, film e serie insieme: bastano 2 lettere."
                    rows.isNotEmpty() -> if (loading) "Sto ancora caricando i contenuti…" else null
                    loading -> "Carico i contenuti…"
                    answered == query -> "Nessun risultato per «${query.trim()}»."
                    else -> null
                }
                if (message != null) {
                    Text(
                        message,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LazyColumn(
                    state = column,
                    modifier = Modifier.fillMaxSize().onFocusChanged { if (it.hasFocus) inResults = true },
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(rows, key = { _, row -> row.id }) { rowIndex, row ->
                        val state = rowStates.getOrPut(row.id) {
                            val first = start?.takeIf { it.row == row.id }
                                ?.let { wanted -> row.cards.indexOfFirst { it.key == wanted.key } } ?: 0
                            LazyListState(first.coerceAtLeast(0))
                        }
                        val bright = activeRow == row.id || (activeRow == null && rowIndex == 0)
                        val edge: (Int, HomeCard) -> Modifier = { index, card ->
                            val wanted = start == HomeSpot(row.id, card.key)
                            (if (wanted) Modifier.focusRequester(cardFocus) else Modifier)
                                // Dal primo riquadro, a sinistra si torna al tasto di prima.
                                .then(if (index == 0) Modifier.focusProperties { left = keyFocus } else Modifier)
                        }
                        val open: (HomeCard) -> Unit = { card ->
                            spot.value = HomeSpot(row.id, card.key)
                            card.onClick()
                        }
                        Column(
                            Modifier.padding(bottom = 8.dp).fillMaxWidth()
                                .onFocusChanged { if (it.hasFocus) activeRow = row.id },
                        ) {
                            Text(
                                row.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (bright) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                            if (row.wide) {
                                LazyRow(
                                    state = state,
                                    modifier = Modifier.fillMaxWidth().focusGroup(),
                                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(row.cards, key = { _, card -> card.key }) { index, card ->
                                        NowCard(
                                            card, now, epg, loadEpg,
                                            onClick = { open(card) },
                                            onMenu = { menu = card },
                                            modifier = edge(index, card),
                                            width = 200.dp, height = 142.dp, logoHeight = 76.dp, stacked = true,
                                        )
                                    }
                                }
                            } else {
                                CardRow(
                                    row = row,
                                    state = state,
                                    horizontalPadding = 24.dp,
                                    posterWidth = 88.dp,
                                    onClick = open,
                                    onMenu = { menu = it },
                                    cardModifier = edge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
