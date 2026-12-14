package it.michele.lumo.ui.live

import it.michele.lumo.ui.theme.LogoBackdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import it.michele.lumo.data.catalog.Guide
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.ui.components.TvRow
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.ui.components.rememberNow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Elenco dei canali con il logo. [targetIndex] è la riga a cui va [targetFocus].
 * Sotto ogni canale compare il programma in onda; per quello a fuoco anche il successivo.
 */
@Composable
fun ChannelList(
    channels: List<Channel>,
    listState: LazyListState,
    targetIndex: Int,
    targetFocus: FocusRequester,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selectedId: Int? = null,
    epg: Map<Int, List<Programme>> = emptyMap(),
    loadEpg: suspend (Int) -> Unit = {},
    onFocus: (Int) -> Unit = {},
    showReplayMark: Boolean = true,
    favorites: List<Int> = emptyList(),
    onLongSelect: ((Int) -> Unit)? = null,
    /** Canale che si sta spostando con su e giù. */
    movingId: Int? = null,
) {
    var focusedId by remember { mutableStateOf<Int?>(null) }
    val now = rememberNow()
    // La guida si chiede solo per le righe a schermo, una alla volta, quando lo scorrimento si
    // ferma; quella a fuoco per prima. Ogni minuto si ricontrolla se è cambiato il programma.
    LaunchedEffect(channels, listState, now / 60) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.index } to focusedId }
            .collectLatest { (visible, focused) ->
                delay(EPG_SETTLE_MILLIS)
                visible.mapNotNull { channels.getOrNull(it)?.id }
                    .sortedByDescending { it == focused }
                    .forEach { loadEpg(it) }
            }
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(channels, key = { _, it -> it.id }) { index, channel ->
            TvRow(
                onClick = { onSelect(index) },
                onLongClick = onLongSelect?.let { { it(index) } },
                selected = channel.id == selectedId,
                modifier = (if (index == targetIndex) Modifier.focusRequester(targetFocus) else Modifier)
                    .onFocusChanged {
                        if (it.isFocused) {
                            focusedId = channel.id
                            onFocus(index)
                        }
                    },
            ) {
                ChannelLogo(channel)
                // Altezza fissa: la guida che arriva non deve spostare le righe.
                Column(Modifier.weight(1f).height(40.dp), verticalArrangement = Arrangement.Center) {
                    Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = nowNextLine(epg[channel.id], now, withNext = channel.id == focusedId)
                    if (line != null) {
                        Text(
                            line,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (channel.id == movingId) Text("▲▼  OK conferma", style = MaterialTheme.typography.labelMedium)
                if (channel.id in favorites) Text("♥", style = MaterialTheme.typography.labelSmall)
                if (showReplayMark && channel.hasArchive) Text("Replay", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun nowNextLine(programmes: List<Programme>?, now: Long, withNext: Boolean): String? {
    if (programmes == null) return null
    return listOfNotNull(
        Guide.now(programmes, now)?.let { "Ora: ${it.title}" },
        Guide.next(programmes, now)?.takeIf { withNext }?.let { "${clockTime(it.start)} ${it.title}" },
    ).joinToString("  ·  ").ifEmpty { null }
}

private const val EPG_SETTLE_MILLIS = 400L

@Composable
fun ChannelLogo(channel: Channel, width: Dp = 56.dp) {
    val height = width * 4 / 7
    // Fondo chiaro: molti loghi sono scuri su trasparente.
    Box(
        Modifier.size(width, height)
            .background(LogoBackdrop, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // La lettera resta finché il logo non c'è: sotto un logo trasparente si vedrebbe.
        var loaded by remember(channel.icon) { mutableStateOf(false) }
        if (!loaded) {
            Text(
                channel.name.take(1).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (channel.icon != null) {
            AsyncImage(
                model = channel.icon,
                contentDescription = null,
                modifier = Modifier.size(width - 4.dp, height - 4.dp),
                onSuccess = { loaded = true },
            )
        }
    }
}
