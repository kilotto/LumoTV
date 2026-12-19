package it.michele.lumo.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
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
import it.michele.lumo.ui.components.rememberNow
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.data.xtream.Programme
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.data.xtream.XtreamError
import it.michele.lumo.ui.components.LoadingCapsule
import it.michele.lumo.ui.components.LoadingPanel
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.Option
import it.michele.lumo.ui.components.OptionsMenu
import kotlinx.coroutines.launch

/** Sezioni dell'app, nell'ordine in cui compaiono nella barra a sinistra. */
enum class Section(val title: String) {
    LIVE("TV in diretta"),
    MOVIES("Film"),
    SERIES("Serie TV"),
    SEARCH("Cerca"),
    GUIDE("Guida TV"),
    SETTINGS("Impostazioni"),
}

/** Il riquadro scelto per ultimo: tornando alla Home il focus va lì. */
data class HomeSpot(val row: String, val key: String)

/**
 * Barra delle sezioni a sinistra e righe a fianco (vedi [homeRows] e [scheduleRows]). Indietro dalle
 * righe torna alla barra.
 * [column] resta a chi chiama, per ritrovare la Home dov'era.
 */
@Composable
fun HomeScreen(
    allRows: List<HomeRow>,
    loading: Boolean,
    error: XtreamError?,
    focused: Section,
    spot: MutableState<HomeSpot?>,
    column: LazyListState,
    onOpen: (Section) -> Unit,
    onRetry: () -> Unit,
    /** Riscarica canali, film e serie. */
    onRefresh: () -> Unit,
    epg: Map<Int, List<Programme>>,
    loadEpg: suspend (Int) -> Unit,
    /** Chiude l'app, dopo la conferma. */
    onQuit: () -> Unit,
) {
    val rows = remember(allRows) { scheduleRows(allRows) }
    // Le azioni arrivano dopo un'attesa: serve l'elenco di quel momento.
    val current by rememberUpdatedState(rows)
    val tileFocus = remember { FocusRequester() }
    val tvFocus = remember { FocusRequester() }
    val cardFocus = remember { FocusRequester() }
    val rowStates = remember { mutableMapOf<String, LazyListState>() }
    val start = remember { spot.value }
    var target by remember { mutableStateOf(start) }
    var inRows by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Pair<HomeSpot, HomeCard>?>(null) }
    var confirmQuit by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val now = rememberNow()
    fun focusTiles() = scope.launch {
        column.scrollToItem(0)
        withFrameNanos { }
        tvFocus.requestFocus()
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
    // Indietro dalla Home chiuderebbe l'app: prima si chiede conferma (il focus parte su «No»).
    BackHandler(enabled = !inRows && menu == null && !confirmQuit) { confirmQuit = true }
    if (confirmQuit) {
        OptionsMenu(
            "Vuoi davvero uscire dall'app?",
            listOf(Option("No") { }, Option("Sì, esci") { onQuit() }),
            onChoose = { it.action() },
            onClose = { confirmQuit = false },
        )
    }

    menu?.let { (from, card) ->
        OptionsMenu(card.title, card.options, onChoose = { choose(from, it) }, onClose = { menu = null })
    }

    Box(Modifier.fillMaxSize()) {
        // Riceve il focus finché quello giusto non è pronto a mostrarlo.
        Box(Modifier.size(1.dp).focusProperties { canFocus = !settled }.focusable())
        val onSection: (Section) -> Unit = { section ->
            spot.value = null
            onOpen(section)
        }
        val side = 24.dp
        Row(Modifier.fillMaxSize()) {
            SectionRail(
                focused, clockTime(now), tileFocus, tvFocus, onSection,
                onRefresh = {
                    // Mentre si sta già caricando non si ricomincia.
                    if (!loading) onRefresh()
                },
                Modifier.onFocusChanged { if (it.hasFocus) inRows = false },
            )
            LazyColumn(state = column, modifier = Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(vertical = 24.dp)) {
                item(key = "top") {
                    Column(
                        Modifier.padding(horizontal = side).onFocusChanged { if (it.hasFocus) inRows = false },
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (error != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${error.title}. ${error.hint}", Modifier.weight(1f))
                                LumoButton("Riprova", {
                                    // Il pulsante sparisce: il focus passa prima alla barra.
                                    tvFocus.requestFocus()
                                    onRetry()
                                })
                            }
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
                    Modifier.padding(top = 12.dp).onFocusChanged { if (it.hasFocus) inRows = true },
                ) {
                    val active = inRows && spot.value?.row == row.id
                    Text(
                        row.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = side),
                    )
                    val choose: (HomeCard) -> Unit = { card ->
                        spot.value = HomeSpot(row.id, card.key)
                        card.onClick()
                    }
                    val openMenu: (HomeCard) -> Unit = { card -> menu = HomeSpot(row.id, card.key) to card }
                    val cardModifier: (HomeCard) -> Modifier = { card ->
                        val place = HomeSpot(row.id, card.key)
                        (if (place == target) Modifier.focusRequester(cardFocus) else Modifier)
                            .onFocusChanged {
                                if (it.isFocused) {
                                    target = place
                                    spot.value = place
                                }
                            }
                    }
                    when {
                        // La guida si chiede subito, senza aspettare i cataloghi di film e serie.
                        row.hint != null -> NowHint(row.hint)
                        row.wide -> NowRow(row, state, now, epg, loadEpg, choose, openMenu, cardModifier)
                        row.id == "continue" -> ResumeRow(row, state, choose, openMenu, cardModifier)
                        else -> CardRow(
                            row, state, choose, openMenu,
                            cardModifier = { _, card -> cardModifier(card) },
                            horizontalPadding = side,
                            posterWidth = 112.dp,
                        )
                    }
                }
            }
        }
        }
        // In sovrimpressione, così l'arrivo dei cataloghi non sposta nulla.
        if (loading && error == null) {
            if (rows.isEmpty()) {
                LoadingPanel("Carico i contenuti…", Modifier.align(Alignment.Center))
            } else {
                LoadingCapsule("Carico i contenuti…", Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
            }
        }
    }
}
