package it.michele.lumo.ui.live

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.theme.Ivory
import it.michele.lumo.ui.theme.Night
import it.michele.lumo.ui.theme.SelectedOnPanel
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
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.ui.components.rememberNow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Elenco dei canali con il logo. [targetIndex] è la riga a cui va [targetFocus].
 * Di ogni canale si vede il programma in onda; per quello a fuoco anche il successivo.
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
    /** Lista a tutta larghezza, con il programma successivo in una colonna. */
    wide: Boolean = false,
    /** Righe semitrasparenti, per la lista sopra il video del player. */
    translucent: Boolean = false,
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
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(channels, key = { _, it -> it.id }) { index, channel ->
            ChannelRow(
                channel = channel,
                programmes = epg[channel.id],
                now = now,
                focused = channel.id == focusedId,
                selected = channel.id == selectedId,
                wide = wide,
                translucent = translucent,
                moving = channel.id == movingId,
                favorite = channel.id in favorites,
                replay = showReplayMark && channel.hasArchive,
                onClick = { onSelect(index) },
                onLongClick = onLongSelect?.let { { it(index) } },
                modifier = (if (index == targetIndex) Modifier.focusRequester(targetFocus) else Modifier)
                    .onFocusChanged {
                        if (it.isFocused) {
                            focusedId = channel.id
                            onFocus(index)
                        }
                    },
            )
        }
    }
}

/**
 * Riquadro di un canale: in primo piano il programma in onda, sotto canale, orario e avanzamento.
 * Con il focus ha il bordo avorio, come nella Home. [wide] aggiunge a destra il programma successivo.
 */
@Composable
private fun ChannelRow(
    channel: Channel,
    programmes: List<Programme>?,
    now: Long,
    focused: Boolean,
    selected: Boolean,
    wide: Boolean,
    translucent: Boolean,
    moving: Boolean,
    favorite: Boolean,
    replay: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    val container = (if (selected) SelectedOnPanel else colors.surface).let { if (translucent) it.copy(alpha = 0.55f) else it }
    val current = programmes?.let { Guide.now(it, now) }
    val next = programmes?.let { Guide.next(it, now) }?.takeIf { focused }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        // Altezza fissa: la guida che arriva non deve spostare le righe.
        modifier = modifier.fillMaxWidth().height(68.dp),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, colors.primary), shape = shape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            contentColor = colors.onSurface,
            focusedContainerColor = container,
            focusedContentColor = colors.onSurface,
        ),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelLogo(channel, width = if (wide) 76.dp else 64.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    current?.title ?: channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (current != null) {
                    // Nella lista stretta non c'è la colonna di destra: il successivo sta qui.
                    val after = next?.takeIf { !wide }?.let { "Dopo ${clockTime(it.start)} ${it.title}" }
                    Text(
                        "${channel.name}  ·  " + (after ?: "${clockTime(current.start)} – ${clockTime(current.stop)}"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ProgressLine(
                        (now - current.start).toFloat() / current.durationSeconds.coerceAtLeast(1),
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                    )
                }
            }
            if (moving) Text("▲▼  OK conferma", style = MaterialTheme.typography.labelMedium)
            // Nella lista larga il cuore sta accanto a «Replay», se lì non c'è il programma successivo.
            if (favorite && (!wide || next != null)) Text("♥", style = MaterialTheme.typography.labelSmall)
            if (wide) {
                Column(Modifier.width(150.dp), horizontalAlignment = Alignment.End) {
                    if (next != null) {
                        Text(
                            "Dopo ${clockTime(next.start)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                        Text(next.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        Text(
                            listOfNotNull("♥".takeIf { favorite }, "Replay".takeIf { replay }).joinToString("   "),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            } else if (replay) {
                Text("Replay", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private const val EPG_SETTLE_MILLIS = 400L

@Composable
fun ChannelLogo(channel: Channel, width: Dp = 56.dp) {
    val height = width * 4 / 7
    // Fondo chiaro: molti loghi sono scuri su trasparente.
    Box(
        Modifier.size(width, height)
            .background(Ivory, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // La lettera resta finché il logo non c'è: sotto un logo trasparente si vedrebbe.
        var loaded by remember(channel.icon) { mutableStateOf(false) }
        if (!loaded) {
            Text(
                channel.name.take(1).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = Night,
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
