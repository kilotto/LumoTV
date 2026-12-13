package it.michele.lumo.ui.guide

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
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
import it.michele.lumo.data.catalog.Guide
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.TvRow
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.ui.components.rememberNow
import it.michele.lumo.ui.live.ChannelLogo
import it.michele.lumo.ui.live.GuideState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Guida di un canale, un giorno alla volta. Sinistra/destra cambiano giorno, OK guarda o rivede,
 * Indietro o Menu chiudono. Con [fromFullscreen] (guida aperta dallo schermo intero) non si cambia
 * giorno: destra chiude e sinistra non fa nulla.
 */
@Composable
fun GuideScreen(
    guide: GuideState,
    onFocus: (Long) -> Unit,
    onReplay: (Programme) -> Unit,
    onLive: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    fromFullscreen: Boolean = false,
) {
    val programmes = guide.programmes
    BackHandler { onClose() }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPreviewKeyEvent { event ->
                if (event.key != Key.Menu) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) onClose()
                true
            }
            .padding(horizontal = 40.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Header(guide.channel)
        when {
            programmes == null && guide.error == null -> Message("Carico la guida…", null) {
                FocusedButton("Indietro", onClose)
            }
            guide.error != null -> Message(guide.error.title, guide.error.hint) {
                FocusedButton("Riprova", onRetry)
                LumoButton("Indietro", onClose)
            }
            programmes.isNullOrEmpty() -> Message(
                "Guida non disponibile",
                "Il fornitore non manda i programmi di questo canale.",
            ) {
                FocusedButton("Guarda in diretta", onLive)
                LumoButton("Indietro", onClose)
            }
            else -> Programmes(guide, programmes, onFocus, onReplay, onLive, onClose, fromFullscreen)
        }
    }
}

@Composable
private fun Header(channel: Channel) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        ChannelLogo(channel)
        Text(channel.name, style = MaterialTheme.typography.headlineSmall)
        if (channel.hasArchive) {
            Text(
                if (channel.archiveDays == 1) "Replay: 1 giorno" else "Replay: ${channel.archiveDays} giorni",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Message(title: String, hint: String?, buttons: @Composable RowScope.() -> Unit) {
    Text(title, style = MaterialTheme.typography.titleLarge)
    if (hint != null) Text(hint)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), content = buttons)
}

@Composable
private fun FocusedButton(text: String, onClick: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(text) {
        withFrameNanos { }
        focus.requestFocus()
    }
    LumoButton(text, onClick, Modifier.focusRequester(focus))
}

@Composable
private fun ColumnScope.Programmes(
    guide: GuideState,
    programmes: List<Programme>,
    onFocus: (Long) -> Unit,
    onReplay: (Programme) -> Unit,
    onLive: () -> Unit,
    onClose: () -> Unit,
    fromFullscreen: Boolean,
) {
    val now = rememberNow()
    val focused = programmes.firstOrNull { it.start == guide.focus } ?: Guide.initial(programmes, now) ?: return
    val day = Guide.day(focused.start)
    val ofDay = programmes.filter { Guide.day(it.start) == day }
    val target = ofDay.indexOfFirst { it.start == focused.start }
    // Programma in onda con archivio: si chiede se guardare la diretta o ricominciare.
    var choice by remember { mutableStateOf<Programme?>(null) }

    choice?.let { programme ->
        BackHandler { choice = null }
        Message(programme.title, "Iniziato alle ${clockTime(programme.start)}.") {
            FocusedButton("Guarda in diretta") {
                choice = null
                onLive()
            }
            LumoButton("Dall'inizio", { onReplay(programme) })
        }
        return
    }

    DayBar(programmes, day, now, fromFullscreen)
    val targetFocus = remember { FocusRequester() }
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        key(day) {
            val listState = rememberLazyListState((target - 3).coerceAtLeast(0))
            LaunchedEffect(Unit) {
                withFrameNanos { }
                targetFocus.requestFocus()
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1.5f)
                    .focusGroup()
                    .onPreviewKeyEvent { event ->
                        val step = when (event.key) {
                            Key.DirectionLeft -> -1
                            Key.DirectionRight -> 1
                            else -> return@onPreviewKeyEvent false
                        }
                        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                            if (fromFullscreen) {
                                if (step > 0) onClose()
                            } else {
                                Guide.moveDay(programmes, focused, step)?.let { onFocus(it.start) }
                            }
                        }
                        true
                    },
            ) {
                items(ofDay, key = { it.start }) { programme ->
                    val replayable = Guide.canReplay(guide.channel, programme, now)
                    TvRow(
                        onClick = {
                            when {
                                programme.isNow(now) && replayable -> choice = programme
                                programme.isNow(now) -> onLive()
                                replayable -> onReplay(programme)
                            }
                        },
                        selected = programme.isNow(now),
                        modifier = (if (programme.start == focused.start) {
                            Modifier.focusRequester(targetFocus)
                        } else {
                            Modifier
                        }).onFocusChanged { if (it.isFocused) onFocus(programme.start) },
                    ) {
                        Text(clockTime(programme.start), modifier = Modifier.widthIn(min = 48.dp))
                        Text(
                            programme.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        val mark = when {
                            programme.isNow(now) -> "IN ONDA"
                            replayable -> "▶ Replay"
                            else -> null
                        }
                        if (mark != null) Text(mark, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Details(focused, guide.channel, now, Modifier.weight(1f))
    }
}

/** I giorni della guida come schede: quello mostrato è pieno, con le frecce se ce ne sono altri. */
@Composable
private fun DayBar(programmes: List<Programme>, day: Long, now: Long, fromFullscreen: Boolean) {
    val days = Guide.days(programmes)
    val index = days.indexOf(day)
    // Cinque schede al massimo, con il giorno mostrato il più possibile al centro.
    val first = (index - 2).coerceAtMost(days.size - 5).coerceAtLeast(0)
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!fromFullscreen) Arrow("◀", index > 0)
        days.drop(first).take(5).forEach { shown ->
            val selected = shown == day
            // Dallo schermo intero non si cambia giorno: si vede solo quello mostrato.
            if (fromFullscreen && !selected) return@forEach
            Text(
                dayTitle(shown, now),
                style = if (selected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                color = if (selected) colors.onPrimary else colors.onSurface,
                maxLines = 1,
                modifier = Modifier
                    .background(if (selected) colors.primary else colors.surface, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        if (!fromFullscreen) Arrow("▶", index < days.lastIndex)
        Text(
            if (fromFullscreen) "▶ torna al video" else "◀ ▶ cambia giorno",
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun Arrow(symbol: String, active: Boolean) {
    Text(
        symbol,
        style = MaterialTheme.typography.titleMedium,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
    )
}

private fun dayTitle(day: Long, now: Long): String {
    val today = Guide.day(now)
    return when (day) {
        today -> "Oggi"
        // Mezzogiorno del giorno accanto, così il cambio d'ora non conta.
        Guide.day(today - 43_200) -> "Ieri"
        Guide.day(today + 129_600) -> "Domani"
        else -> SimpleDateFormat("EEE d MMM", Locale.ITALY).format(Date(day * 1000))
            .replaceFirstChar { it.uppercase() }
    }
}

@Composable
private fun Details(programme: Programme, channel: Channel, now: Long, modifier: Modifier) {
    Column(modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(programme.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text("${clockTime(programme.start)} – ${clockTime(programme.stop)}", style = MaterialTheme.typography.labelLarge)
        if (programme.isNow(now)) {
            ProgressLine((now - programme.start).toFloat() / programme.durationSeconds, Modifier.width(220.dp))
        }
        val replayable = Guide.canReplay(channel, programme, now)
        Text(
            when {
                programme.isNow(now) && replayable -> "OK: diretta o dall'inizio"
                programme.isNow(now) -> "OK: guarda in diretta"
                replayable -> "OK: rivedi"
                programme.start > now -> "Non ancora in onda"
                else -> "Non disponibile in Replay"
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            programme.description,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 10,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
