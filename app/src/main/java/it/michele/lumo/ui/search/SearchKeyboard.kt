package it.michele.lumo.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

private const val SPACE = "Spazio"
private const val DELETE = "Cancella"
private const val CLEAR = "Svuota"
private const val COLUMNS = 6
private val keyWidth = 38.dp
private val keyHeight = 36.dp
private val keyGap = 4.dp

/** Larghezza della tastiera. */
val keyboardWidth = keyWidth * COLUMNS + keyGap * (COLUMNS - 1)

private val letterRows = "abcdefghijklmnopqrstuvwxyz1234567890".map { it.toString() }.chunked(COLUMNS)

/** Il tasto con cui la tastiera si apre. */
const val FIRST_KEY = "a"

/**
 * Tastiera in ordine alfabetico, sempre a schermo. [current] è il tasto usato per ultimo:
 * ha [currentFocus], così tornando dai risultati si riparte da lì.
 */
@Composable
fun SearchKeyboard(
    query: String,
    onQuery: (String) -> Unit,
    current: String,
    onCurrent: (String) -> Unit,
    currentFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    @Composable
    fun Key(id: String, label: String, width: Dp, edge: Modifier, press: () -> Unit) {
        Surface(
            onClick = press,
            modifier = Modifier
                .width(width)
                .height(keyHeight)
                .then(edge)
                .then(if (id == current) Modifier.focusRequester(currentFocus) else Modifier)
                .onFocusChanged { if (it.isFocused) onCurrent(id) },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = MaterialTheme.colorScheme.primary,
                focusedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(label, style = if (label.length == 1) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium)
            }
        }
    }

    Column(modifier.width(keyboardWidth), verticalArrangement = Arrangement.spacedBy(keyGap)) {
        letterRows.forEachIndexed { index, row ->
            // Sopra e sotto la tastiera non c'è niente: il focus non deve scappare tra i risultati.
            val edge = if (index == 0) Modifier.focusProperties { up = FocusRequester.Cancel } else Modifier
            Row(horizontalArrangement = Arrangement.spacedBy(keyGap)) {
                row.forEach { letter -> Key(letter, letter.uppercase(), keyWidth, edge) { onQuery(query + letter) } }
            }
        }
        val wide = keyWidth * 2 + keyGap
        val bottom = Modifier.focusProperties { down = FocusRequester.Cancel }
        Row(horizontalArrangement = Arrangement.spacedBy(keyGap)) {
            Key(SPACE, SPACE, wide, bottom) {
                if (query.isNotEmpty() && !query.endsWith(" ")) onQuery("$query ")
            }
            Key(DELETE, DELETE, wide, bottom) { onQuery(query.dropLast(1)) }
            Key(CLEAR, CLEAR, wide, bottom) { onQuery("") }
        }
    }
}
