package it.michele.lumo.ui.guide

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.ui.live.SummaryText
import it.michele.lumo.R
import it.michele.lumo.data.catalog.Guide
import it.michele.lumo.data.catalog.GuideGrid
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.ui.components.Option
import it.michele.lumo.ui.components.OptionsMenu
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.ui.components.rememberNow
import it.michele.lumo.ui.live.ChannelLogo
import it.michele.lumo.ui.live.GuideRow
import it.michele.lumo.ui.live.GuideState
import it.michele.lumo.ui.theme.NowLine
import it.michele.lumo.ui.theme.SelectedOnPanel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** Misure della griglia che servono anche a [it.michele.lumo.ui.live.LiveArea] per il video. */
object GuideLayout {
    val horizontalMargin = 24.dp
    val verticalMargin = 20.dp
    val videoWidth = 256.dp
    val videoHeight = 144.dp
}

private val channelColumn = 176.dp
private val rulerHeight = 24.dp
private val CHIP_BAND = 34.dp
private val rowHeight = 48.dp
private val rowSpacing = 4.dp
private const val ROWS = 6
private const val SETTLE_MILLIS = 300L

/**
 * Guida a griglia: in alto il programma a fuoco, sotto i canali con il tempo in orizzontale. Su/giù
 * cambiano canale, sinistra/destra programma, riavvolgi/avanti giorno, OK guarda o rivede, Indietro o
 * Menu chiudono. Il focus è disegnato qui (riga e ora in [GuideState]): i tasti arrivano tutti alla
 * griglia, così non si perde mentre le righe si caricano. Con [hasVideo] lo spazio in alto a destra
 * resta al video, e non si disegna nessuno sfondo.
 */
@Composable
fun GuideScreen(
    guide: GuideState,
    /** Se ci sono, a sinistra una colonna per cambiare categoria (non c'è con il video in piccolo). */
    categories: List<GuideCategory>,
    categoryId: String,
    onCategory: (String) -> Unit,
    onMove: (row: Int, cursor: Long, window: Long) -> Unit,
    loadRow: suspend (Int) -> Unit,
    onReplay: (Programme) -> Unit,
    onLive: () -> Unit,
    onRetry: (Int) -> Unit,
    onClose: () -> Unit,
    hasVideo: Boolean,
) {
    val now = rememberNow()
    val channel = guide.channel
    val row = guide.rows[channel.id]
    val programmes = (row as? GuideRow.Loaded)?.programmes.orEmpty()
    val focused = GuideGrid.at(programmes, guide.cursor)
    val window = GuideGrid.window(GuideGrid.anchor(focused, guide.cursor), guide.window)

    var top by remember { mutableIntStateOf((guide.row - 2).coerceAtLeast(0)) }
    top = GuideGrid.top(guide.row, top, guide.channels.size, ROWS)
    val visible = guide.channels.drop(top).take(ROWS)

    // Solo le righe a schermo, una alla volta, quando ci si ferma; quella a fuoco per prima.
    var retries by remember { mutableIntStateOf(0) }
    LaunchedEffect(top, guide.row, retries) {
        delay(SETTLE_MILLIS)
        (listOf(channel) + visible).forEach { loadRow(it.id) }
    }

    // Programma in onda con archivio: si chiede se guardare la diretta o ricominciare.
    var choice by remember { mutableStateOf<Programme?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(choice == null) {
        if (choice == null) {
            withFrameNanos { }
            focus.requestFocus()
        }
    }
    // OK agisce al rilascio, e solo se la pressione è cominciata qui.
    var armed by remember { mutableStateOf(false) }
    // Con il video in piccolo il canale in onda è un indice della categoria: non si cambia da qui.
    val canChooseCategory = !hasVideo && categories.isNotEmpty()
    // Il focus sul nome della categoria, sopra la griglia (▲ dalla prima riga), e il suo menu.
    var onChip by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    BackHandler {
        if (onChip) onChip = false else onClose()
    }
    if (categoryMenu) {
        OptionsMenu(
            "Categoria",
            categories.map { item -> Option("${item.name}  ·  ${item.count}") { if (item.count > 0) onCategory(item.id) } },
            onChoose = { it.action() },
            onClose = {
                categoryMenu = false
                onChip = false
            },
            initial = categories.indexOfFirst { it.id == categoryId }.coerceAtLeast(0),
        )
    }
    choice?.let { programme ->
        OptionsMenu(
            programme.title,
            listOf(
                Option("Guarda in diretta", action = onLive),
                Option("Dall'inizio", action = { onReplay(programme) }),
            ),
            onChoose = { it.action() },
            onClose = { choice = null },
        )
    }

    fun move(to: Programme) {
        val cursor = GuideGrid.cursorOn(to, now)
        onMove(guide.row, cursor, GuideGrid.window(cursor, window))
    }

    fun select() {
        if (onChip) {
            categoryMenu = true
            return
        }
        when {
            row is GuideRow.Failed -> {
                onRetry(channel.id)
                retries++
            }
            row == null -> Unit
            focused == null -> onLive()
            focused.isNow(now) && Guide.canReplay(channel, focused, now) -> choice = focused
            focused.isNow(now) -> onLive()
            Guide.canReplay(channel, focused, now) -> onReplay(focused)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onPreviewKeyEvent { event ->
                val down = event.type == KeyEventType.KeyDown
                val first = down && event.nativeKeyEvent.repeatCount == 0
                if (onChip) {
                    when (event.key) {
                        Key.DirectionDown -> if (first) onChip = false
                        Key.DirectionUp, Key.DirectionLeft, Key.DirectionRight, Key.MediaRewind, Key.MediaFastForward -> Unit
                        Key.DirectionCenter, Key.Enter -> when {
                            first -> armed = true
                            !down && armed -> {
                                armed = false
                                select()
                            }
                        }
                        Key.Menu -> if (first) onClose()
                        else -> return@onPreviewKeyEvent false
                    }
                    return@onPreviewKeyEvent true
                }
                when (event.key) {
                    Key.DirectionUp -> when {
                        down && guide.row > 0 -> onMove(guide.row - 1, guide.cursor, window)
                        // In cima alla lista (un solo tocco, non tenendo premuto): le categorie.
                        first && canChooseCategory -> onChip = true
                    }
                    Key.DirectionDown -> if (down && guide.row < guide.channels.lastIndex) {
                        onMove(guide.row + 1, guide.cursor, window)
                    }
                    Key.DirectionLeft, Key.DirectionRight -> if (down) {
                        val step = if (event.key == Key.DirectionLeft) -1 else 1
                        val next = focused?.let { GuideGrid.step(programmes, it, step) }
                        if (next != null) move(next)
                    }
                    Key.MediaRewind, Key.MediaFastForward -> if (first && programmes.isNotEmpty()) {
                        val step = if (event.key == Key.MediaRewind) -1 else 1
                        val cursor = GuideGrid.jumpDay(programmes, guide.cursor, step)
                        onMove(guide.row, cursor, GuideGrid.window(cursor, null))
                    }
                    Key.DirectionCenter, Key.Enter -> when {
                        first -> armed = true
                        !down && armed -> {
                            armed = false
                            select()
                        }
                    }
                    Key.Menu -> if (first) onClose()
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .focusable()
            .padding(horizontal = GuideLayout.horizontalMargin, vertical = GuideLayout.verticalMargin),
    ) {
        Details(
            channel, row, focused, now,
            Modifier
                .fillMaxWidth()
                // Senza video, in fondo alla fascia c'è posto per la categoria.
                .height(GuideLayout.videoHeight - if (hasVideo) 0.dp else CHIP_BAND)
                .padding(end = if (hasVideo) GuideLayout.videoWidth + 24.dp else 0.dp),
        )
        if (!hasVideo) {
            // A sinistra, appena sopra «Oggi»: in alto a destra rischiava di finire fuori schermo.
            categories.firstOrNull { it.id == categoryId }?.let {
                CategoryChip(
                    it,
                    onChip,
                    Modifier.align(Alignment.TopStart).offset(y = GuideLayout.videoHeight - CHIP_BAND + 2.dp).widthIn(max = 420.dp),
                )
            }
        }
        BoxWithConstraints(
            Modifier.fillMaxWidth().fillMaxHeight().padding(top = GuideLayout.videoHeight + 12.dp),
        ) {
            val timeWidth = maxWidth - channelColumn
            fun x(time: Long): Dp = timeWidth * ((time - window).toFloat() / GuideGrid.SPAN)

            Ruler(window, now, ::x)
            visible.forEachIndexed { index, item ->
                val y = rulerHeight + (rowHeight + rowSpacing) * index
                GridRow(
                    channel = item,
                    row = guide.rows[item.id],
                    // Con il focus sulle categorie la griglia non ne mostra uno.
                    focused = if (item.id == channel.id && !onChip) focused else null,
                    current = item.id == channel.id && !onChip,
                    window = window,
                    now = now,
                    timeWidth = timeWidth,
                    modifier = Modifier.offset(y = y).fillMaxWidth().height(rowHeight),
                )
            }
            if (now in window until window + GuideGrid.SPAN) {
                Box(
                    Modifier
                        .offset(x = channelColumn + x(now), y = rulerHeight - 4.dp)
                        .width(2.dp)
                        .height((rowHeight + rowSpacing) * visible.size + 4.dp)
                        .background(NowLine),
                )
            }
        }
    }
}

/** Una categoria nella colonna a sinistra della guida. */
data class GuideCategory(val id: String, val name: String, val count: Int)

/** Il nome della categoria in uso, a sinistra sopra «Oggi»; con il focus (▲ dalla prima riga) OK apre il menu. */
@Composable
internal fun CategoryChip(category: GuideCategory, focused: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .background(if (focused) SelectedOnPanel else colors.surface, shape)
            .then(if (focused) Modifier.border(3.dp, colors.primary, shape) else Modifier)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(category.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${category.count}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Text("▾", style = MaterialTheme.typography.labelLarge)
    }
}

/** Il giorno a sinistra e le mezz'ore sopra la griglia. */
@Composable
private fun Ruler(window: Long, now: Long, x: (Long) -> Dp) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Text(dayTitle(Guide.day(window + GuideGrid.HALF_HOUR), now), style = MaterialTheme.typography.labelMedium, color = muted)
    var time = window
    while (time < window + GuideGrid.SPAN) {
        Text(
            clockTime(time),
            style = MaterialTheme.typography.labelMedium,
            color = muted,
            modifier = Modifier.offset(x = channelColumn + x(time) + 4.dp),
        )
        time += GuideGrid.HALF_HOUR
    }
}

@Composable
private fun GridRow(
    channel: Channel,
    row: GuideRow?,
    focused: Programme?,
    current: Boolean,
    window: Long,
    now: Long,
    timeWidth: Dp,
    modifier: Modifier,
) {
    val end = window + GuideGrid.SPAN
    val shown = GuideGrid.cells((row as? GuideRow.Loaded)?.programmes.orEmpty())
        .filter { (programme, stop) -> stop > window && programme.start < end }
    Box(modifier) {
        Row(
            Modifier.width(channelColumn).fillMaxHeight().padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelLogo(channel, width = 44.dp)
            Text(channel.name, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        fun x(time: Long): Dp = timeWidth * ((time - window).toFloat() / GuideGrid.SPAN)
        shown.forEach { (programme, stop) ->
            val left = x(programme.start.coerceAtLeast(window))
            val width = x(stop.coerceAtMost(end)) - left - 4.dp
            if (width > 0.dp) {
                Cell(
                    programme.title,
                    focused = programme == focused,
                    past = programme.stop <= now,
                    replay = programme.stop <= now && Guide.canReplay(channel, programme, now),
                    modifier = Modifier.offset(x = channelColumn + left).size(width, rowHeight),
                )
            }
        }
        // Senza programmi a quest'ora la riga ha comunque una casella, per vedere dov'è il focus.
        val placeholder = when {
            row == null -> "Carico…"
            row is GuideRow.Failed -> "Guida non arrivata"
            shown.isEmpty() -> "Guida non disponibile"
            else -> null
        }
        if (placeholder != null) {
            Cell(
                placeholder,
                focused = current,
                past = false,
                replay = false,
                modifier = Modifier.offset(x = channelColumn).size(timeWidth - 4.dp, rowHeight),
            )
        }
    }
}

@Composable
private fun Cell(title: String, focused: Boolean, past: Boolean, replay: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier
            .background(if (focused) SelectedOnPanel else colors.surface, shape)
            .then(if (focused) Modifier.border(3.dp, colors.primary, shape) else Modifier)
            // Ciò che è passato si vede più tenue.
            .alpha(if (past && !focused) 0.55f else 1f)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (replay) Icon(painterResource(R.drawable.ic_replay), null, Modifier.size(12.dp), tint = colors.onSurface)
        Text(
            title,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Details(channel: Channel, row: GuideRow?, programme: Programme?, now: Long, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            when {
                programme != null -> programme.title
                row is GuideRow.Failed -> row.error.title
                row == null -> "Carico la guida…"
                else -> "Guida non disponibile"
            },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val minutesLeft = programme?.takeIf { it.isNow(now) }?.let { "restano ${(it.stop - now + 59) / 60} min" }
        Text(
            listOfNotNull(
                channel.name,
                programme?.let { "${clockTime(it.start)} – ${clockTime(it.stop)}" },
                minutesLeft,
            ).joinToString("  ·  "),
            style = MaterialTheme.typography.labelLarge,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (programme != null && programme.isNow(now)) {
            ProgressLine((now - programme.start).toFloat() / programme.durationSeconds.coerceAtLeast(1), Modifier.width(220.dp))
        }
        // La descrizione prende lo spazio che resta.
        if (programme != null) {
            SummaryText(programme.description, Modifier.weight(1f), textLines = 8, castLines = 3)
        } else {
            Text(
                when {
                    row is GuideRow.Failed -> row.error.hint
                    row != null -> "Il fornitore non manda i programmi di questo canale."
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        val replayable = programme != null && Guide.canReplay(channel, programme, now)
        Text(
            when {
                row == null || row is GuideRow.Failed || programme == null -> ""
                programme.isNow(now) || replayable -> ""
                programme.start > now -> "Non ancora in onda"
                else -> "Non disponibile in Replay"
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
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
