package it.michele.lumo.ui.live

import androidx.compose.runtime.remember
import it.michele.lumo.data.xtream.ProgramSummary
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.data.catalog.Guide
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.ui.theme.ProgressTrack

/** Fascia in basso sopra il video, sfumata verso l'alto. */
@Composable
fun InfoPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val background = MaterialTheme.colorScheme.background
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.25f to background.copy(alpha = 0.85f), 1f to background))
            .padding(start = 48.dp, end = 48.dp, top = 48.dp, bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
internal fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Titolo della fascia: sempre per intero, in grassetto. */
@Composable
internal fun BandTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
}

/** Riga di avanzamento: [start], barra, [end] e, se c'è, un testo smorzato. */
@Composable
internal fun BandProgress(fraction: Float, start: String, end: String, trailing: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(start, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        ProgressLine(fraction, Modifier.weight(1f))
        Text(end, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Canale, programma in onda e successivo della diretta. [programmes] è null finché si caricano. */
@Composable
fun LiveInfo(
    channel: Channel,
    categoryName: String,
    programmes: List<Programme>?,
    now: Long,
    streamInfo: String,
    modifier: Modifier = Modifier,
    /** Promemoria dei tasti, accanto all'ora. */
    hint: String? = null,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val current = programmes?.let { Guide.now(it, now) }
    val next = programmes?.let { Guide.next(it, now) }
    InfoPanel(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            ChannelLogo(channel, width = 128.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Canale, caratteristiche e ora stanno su una riga: sotto, il titolo ha tutta la larghezza.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        listOfNotNull(
                            channel.name,
                            categoryName.ifEmpty { null },
                        ).joinToString("  ·  "),
                        style = MaterialTheme.typography.labelLarge,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (channel.hasArchive) Label("Replay")
                    streamInfo.split("·").map { it.trim() }.filter { it.isNotEmpty() }.forEach { Label(it) }
                    if (hint != null) Text(hint, style = MaterialTheme.typography.labelMedium, color = muted)
                    Text(
                        clockTime(now),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                BandTitle(current?.title ?: if (programmes == null) channel.name else "Guida non disponibile")
                if (current != null) {
                    BandProgress(
                        (now - current.start).toFloat() / current.durationSeconds,
                        clockTime(current.start),
                        clockTime(current.stop),
                        "restano ${(current.stop - now + 59) / 60} min",
                    )
                    val line = ProgramSummary.of(current.description).run { text.replace('\n', ' ').ifEmpty { cast } }
                    if (line.isNotEmpty()) {
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (next != null) {
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(1.dp).background(ProgressTrack))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Dopo ${clockTime(next.start)}", style = MaterialTheme.typography.labelLarge, color = muted, fontWeight = FontWeight.SemiBold)
                        Text(
                            next.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Sotto l'anteprima: cosa c'è in onda sul canale che si sta vedendo nel riquadro. */
@Composable
fun PreviewInfo(
    channel: Channel,
    programmes: List<Programme>?,
    now: Long,
    streamInfo: String,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val current = programmes?.let { Guide.now(it, now) }
    val next = programmes?.let { Guide.next(it, now) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel, width = 72.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        channel.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (channel.hasArchive) Label("Replay")
                    // Qui lo spazio è poco: il dettaglio dell'audio si vede a schermo intero.
                    streamInfo.split("·").firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { Label(it) }
                }
                Text(
                    current?.title ?: if (programmes == null) channel.name else "Guida non disponibile",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
        if (current != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${clockTime(current.start)}–${clockTime(current.stop)}", style = MaterialTheme.typography.labelLarge)
                ProgressLine((now - current.start).toFloat() / current.durationSeconds, Modifier.weight(1f))
            }
        }
        // La descrizione prende lo spazio che resta.
        SummaryText(current?.description.orEmpty(), Modifier.weight(1f), textLines = 6, castLines = 2)
        if (next != null) {
            Text(
                "Dopo, ${clockTime(next.start)}  ${next.title}",
                style = MaterialTheme.typography.labelLarge,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Trama e, sotto in grigio, il cast: ognuno con le sue righe al massimo. */
@Composable
fun SummaryText(description: String, modifier: Modifier = Modifier, textLines: Int, castLines: Int) {
    val summary = remember(description) { ProgramSummary.of(description) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (summary.text.isNotEmpty()) {
            // Il peso lascia al cast il suo posto anche quando la trama è lunga.
            Text(
                summary.text,
                style = MaterialTheme.typography.bodySmall,
                maxLines = textLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (summary.people.isNotEmpty()) {
            Text(
                summary.cast,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = castLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

