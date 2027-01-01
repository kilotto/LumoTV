package it.michele.lumo.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.player.TrackChoices
import it.michele.lumo.player.TrackOption
import it.michele.lumo.ui.components.TvRow

private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

/** "1,25×"; la velocità 1 è "Normale". */
fun speedLabel(speed: Float): String =
    if (speed == 1f) "Normale" else speed.toString().removeSuffix(".0").replace('.', ',') + "×"

/**
 * Il pannello del tasto Menu: velocità e, per film ed episodi ([tracks] non null), audio e
 * sottotitoli. Il video continua; Indietro o Menu chiudono.
 */
@Composable
fun PlayerMenu(
    speed: Float,
    onSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier,
    tracks: TrackChoices? = null,
    onAudio: (TrackOption) -> Unit = {},
    onSubtitles: (TrackOption?) -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    // Il focus parte dalla velocità in uso.
    val start = remember { SPEEDS.indexOf(speed).coerceAtLeast(0) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focus.requestFocus()
    }
    Column(
        modifier
            .width(360.dp)
            .fillMaxHeight()
            .background(Color(0xF208161F))
            // Il focus resta nel pannello.
            .onPreviewKeyEvent { it.key == Key.DirectionLeft || it.key == Key.DirectionRight }
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Velocità", style = MaterialTheme.typography.titleMedium)
        SPEEDS.forEachIndexed { index, option ->
            MenuRow(speedLabel(option), option == speed, if (index == start) Modifier.focusRequester(focus) else Modifier) {
                onSpeed(option)
            }
        }
        if (tracks != null) TrackRows(tracks, onAudio, onSubtitles)
    }
}

@Composable
private fun ColumnScope.TrackRows(
    tracks: TrackChoices,
    onAudio: (TrackOption) -> Unit,
    onSubtitles: (TrackOption?) -> Unit,
) {
    Text("Audio", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp))
    tracks.audio.forEach { option -> MenuRow(option.label, option.selected) { onAudio(option) } }
    if (tracks.audio.isEmpty()) Text("Nessuna scelta disponibile")
    Text("Sottotitoli", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp))
    MenuRow(
        if (tracks.subtitles.isEmpty()) "Nessuno nel file" else "Spenti",
        tracks.subtitles.none { it.selected },
    ) { onSubtitles(null) }
    tracks.subtitles.forEach { option -> MenuRow(option.label, option.selected) { onSubtitles(option) } }
}

@Composable
private fun MenuRow(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvRow(onClick = onClick, selected = selected, modifier = modifier) {
        Text(if (selected) "●" else "○")
        Text(label)
    }
}
