package it.michele.lumo.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.R
import it.michele.lumo.data.xtream.XtreamError
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.Option
import it.michele.lumo.ui.components.OptionsMenu
import kotlinx.coroutines.launch

/** Sezioni dell'app. */
enum class Section(val title: String) {
    SEARCH("Cerca"),
    LIVE("TV in diretta"),
    MOVIES("Film"),
    SERIES("Serie TV"),
    SETTINGS("Impostazioni"),
}

/** Il riquadro scelto per ultimo: tornando alla Home il focus va lì. */
data class HomeSpot(val row: String, val key: String)

/**
 * Le sezioni in alto e sotto le righe (vedi [homeRows]). Indietro dalle righe torna alle sezioni.
 * [column] resta a chi chiama, per ritrovare la Home dov'era.
 */
@Composable
fun HomeScreen(
    rows: List<HomeRow>,
    loading: Boolean,
    error: XtreamError?,
    focused: Section,
    spot: MutableState<HomeSpot?>,
    column: LazyListState,
    onOpen: (Section) -> Unit,
    onRetry: () -> Unit,
) {
    // Le azioni arrivano dopo un'attesa: serve l'elenco di quel momento.
    val current by rememberUpdatedState(rows)
    val tileFocus = remember { FocusRequester() }
    val cardFocus = remember { FocusRequester() }
    val rowStates = remember { mutableMapOf<String, LazyListState>() }
    val start = remember { spot.value }
    var target by remember { mutableStateOf(start) }
    var inRows by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Pair<HomeSpot, HomeCard>?>(null) }
    var settled by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun focusTiles() = scope.launch {
        column.scrollToItem(0)
        withFrameNanos { }
        tileFocus.requestFocus()
    }

    /** false se il riquadro non c'è più. */
    suspend fun focusCard(wanted: HomeSpot): Boolean {
        val rowIndex = current.indexOfFirst { it.id == wanted.row }
        val index = current.getOrNull(rowIndex)?.cards?.indexOfFirst { it.key == wanted.key } ?: -1
        if (index < 0) return false
        target = wanted
        // La prima voce della colonna sono le sezioni.
        if (column.layoutInfo.visibleItemsInfo.none { it.index == rowIndex + 1 }) column.scrollToItem(rowIndex + 1)
        withFrameNanos { }
        rowStates[wanted.row]?.let { row ->
            if (row.layoutInfo.visibleItemsInfo.none { it.index == index }) row.scrollToItem(index)
        }
        withFrameNanos { }
        cardFocus.requestFocus()
        return true
    }

    // La voce scelta può togliere il riquadro: il focus si sposta prima, così non finisce perso.
    fun choose(from: HomeSpot, option: Option) = scope.launch {
        if (option.removes) {
            val rowIndex = current.indexOfFirst { it.id == from.row }
            val row = current.getOrNull(rowIndex)
            val index = row?.cards?.indexOfFirst { it.key == from.key } ?: -1
            val neighbor = row?.cards?.getOrNull(index + 1) ?: row?.cards?.getOrNull(index - 1)
            val other = current.getOrNull(rowIndex + 1) ?: current.getOrNull(rowIndex - 1)
            val next = when {
                neighbor != null -> HomeSpot(from.row, neighbor.key)
                other != null -> HomeSpot(other.id, other.cards.first().key)
                else -> null
            }
            if (next == null || !focusCard(next)) focusTiles().join()
        }
        option.action()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        if (start == null || !focusCard(start)) tileFocus.requestFocus()
        settled = true
    }
    BackHandler(enabled = inRows) { focusTiles() }

    menu?.let { (from, card) ->
        OptionsMenu(card.title, card.options, onChoose = { choose(from, it) }, onClose = { menu = null })
    }

    Box(Modifier.fillMaxSize()) {
        // Riceve il focus finché quello giusto non è pronto a mostrarlo.
        Box(Modifier.size(1.dp).focusProperties { canFocus = !settled }.focusable())
        LazyColumn(state = column, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 24.dp)) {
            item(key = "sections") {
                Column(
                    Modifier.padding(horizontal = 48.dp).onFocusChanged { if (it.hasFocus) inRows = false },
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        Modifier.focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painterResource(R.drawable.logo_lumo),
                            contentDescription = "Lumo",
                            modifier = Modifier.width(120.dp).clip(RoundedCornerShape(8.dp)),
                        )
                        Section.entries.forEach { section ->
                            Card(
                                onClick = {
                                    spot.value = null
                                    onOpen(section)
                                },
                                modifier = (if (section == Section.SEARCH) Modifier.width(56.dp) else Modifier.weight(1f))
                                    .height(56.dp)
                                    .then(if (section == focused) Modifier.focusRequester(tileFocus) else Modifier),
                                colors = CardDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    focusedContainerColor = MaterialTheme.colorScheme.primary,
                                    focusedContentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (section == Section.SEARCH) {
                                        SearchIcon(section.title)
                                    } else {
                                        Text(section.title, style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                            }
                        }
                    }
                    if (error != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${error.title}. ${error.hint}", Modifier.weight(1f))
                            LumoButton("Riprova", {
                                // Il pulsante sparisce: il focus passa prima alle sezioni.
                                tileFocus.requestFocus()
                                onRetry()
                            })
                        }
                    } else if (loading) {
                        Text("Carico i contenuti…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(rows, key = { it.id }) { row ->
                val state = rowStates.getOrPut(row.id) {
                    val first = start?.takeIf { it.row == row.id }
                        ?.let { wanted -> row.cards.indexOfFirst { it.key == wanted.key } } ?: 0
                    LazyListState(first.coerceAtLeast(0))
                }
                Column(
                    Modifier.padding(top = 20.dp).onFocusChanged { if (it.hasFocus) inRows = true },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        row.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 48.dp),
                    )
                    CardRow(
                        row = row,
                        state = state,
                        onClick = { card ->
                            spot.value = HomeSpot(row.id, card.key)
                            card.onClick()
                        },
                        onMenu = { card -> menu = HomeSpot(row.id, card.key) to card },
                        cardModifier = { _, card ->
                            val place = HomeSpot(row.id, card.key)
                            (if (place == target) Modifier.focusRequester(cardFocus) else Modifier)
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        target = place
                                        spot.value = place
                                    }
                                }
                        },
                    )
                }
            }
        }
    }
}

/** La lente, nel colore del testo del riquadro. */
@Composable
private fun SearchIcon(description: String) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(22.dp).semantics { contentDescription = description }) {
        val radius = size.width * 0.34f
        val center = Offset(size.width * 0.4f, size.height * 0.4f)
        val width = 2.5.dp.toPx()
        drawCircle(color, radius, center, style = Stroke(width))
        drawLine(
            color,
            start = center + Offset(radius * 0.72f, radius * 0.72f),
            end = Offset(size.width * 0.94f, size.height * 0.94f),
            strokeWidth = width,
            cap = StrokeCap.Round,
        )
    }
}
