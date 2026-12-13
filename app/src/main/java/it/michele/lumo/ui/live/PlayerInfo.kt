package it.michele.lumo.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.data.catalog.Guide
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.clockTime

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
fun KeyHint(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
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
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val current = programmes?.let { Guide.now(it, now) }
    val next = programmes?.let { Guide.next(it, now) }
    InfoPanel(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            ChannelLogo(channel, width = 112.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Canale, caratteristiche e ora stanno su una riga: sotto, il titolo ha tutta la larghezza.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        listOfNotNull(
                            channel.number.takeIf { it > 0 }?.toString(),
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
                    Text(clockTime(now), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
                }
                Text(
                    current?.title ?: if (programmes == null) channel.name else "Guida non disponibile",
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (current != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${clockTime(current.start)}–${clockTime(current.stop)}", style = MaterialTheme.typography.labelLarge)
                        ProgressLine((now - current.start).toFloat() / current.durationSeconds, Modifier.width(240.dp))
                        Text(
                            "restano ${(current.stop - now + 59) / 60} min",
                            style = MaterialTheme.typography.labelLarge,
                            color = muted,
                        )
                    }
                    if (current.description.isNotEmpty()) {
                        Text(
                            current.description,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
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
        KeyHint("▲ ▼ cambia canale  ·  ◀ lista  ·  ▶ guida TV  ·  Indietro esce")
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOfNotNull(channel.number.takeIf { it > 0 }?.toString(), channel.name).joinToString("  ·  "),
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
        if (current != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${clockTime(current.start)}–${clockTime(current.stop)}", style = MaterialTheme.typography.labelLarge)
                ProgressLine((now - current.start).toFloat() / current.durationSeconds, Modifier.weight(1f))
            }
        }
        // La descrizione prende lo spazio che resta.
        Text(
            current?.description.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (next != null) {
            Text(
                "Dopo, ${clockTime(next.start)}  ${next.title}",
                style = MaterialTheme.typography.labelLarge,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        KeyHint("OK schermo intero  ·  ▶ guida TV  ·  ◀ chiude")
    }
}
