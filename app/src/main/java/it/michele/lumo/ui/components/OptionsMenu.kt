package it.michele.lumo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/** Voce di un menu. [removes]: scegliendola, l'elemento sparisce dall'elenco da cui si è aperto. */
data class Option(val label: String, val removes: Boolean = false, val action: () -> Unit)

/** Menu contestuale. Indietro o Menu chiudono e il focus torna dov'era. */
@Composable
fun OptionsMenu(
    title: String,
    options: List<Option>,
    onChoose: (Option) -> Unit,
    onClose: () -> Unit,
    /** La voce che prende il focus all'apertura. */
    initial: Int = 0,
) {
    val focus = remember { FocusRequester() }
    // Le voci non devono cambiare scritta mentre il menu si chiude.
    val shown = remember { options }
    // Se il menu si apre tenendo premuto OK, il rilascio non deve scegliere la prima voce.
    var armed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            focus.requestFocus()
        }
        Column(
            Modifier
                .width(360.dp)
                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                .onPreviewKeyEvent { event ->
                    when (event.key) {
                        Key.Menu -> {
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) onClose()
                            true
                        }
                        Key.DirectionCenter, Key.Enter -> {
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) armed = true
                            !armed
                        }
                        else -> false
                    }
                }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            // Con molte voci (le categorie) l'elenco scorre; il focus porta in vista la voce.
            Column(
                Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                shown.forEachIndexed { index, option ->
                    TvRow(
                        onClick = {
                            onClose()
                            onChoose(option)
                        },
                        modifier = if (index == initial) Modifier.focusRequester(focus) else Modifier,
                    ) {
                        Text(option.label)
                    }
                }
            }
        }
    }
}

/** Il tasto Menu su un elemento a fuoco. */
fun Modifier.onMenuKey(action: () -> Unit): Modifier = onPreviewKeyEvent { event ->
    if (event.key != Key.Menu) return@onPreviewKeyEvent false
    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) action()
    true
}
