package it.michele.lumo.ui.update

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.ProgressLine

/** Schermata a tutto schermo dell'aggiornamento. Il primo pulsante ha sempre il focus; Indietro = "Più tardi" o annulla. */
@Composable
fun UpdateScreen(
    state: UpdateState,
    currentVersion: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    onOpenPermission: () -> Unit,
    /** Se l'aggiornamento è obbligatorio, «Esci» al posto di «Più tardi». */
    mandatory: Boolean = false,
    onQuit: () -> Unit = {},
) {
    val focus = remember(state::class) { FocusRequester() }
    LaunchedEffect(state::class) { runCatching { focus.requestFocus() } }
    // Obbligatorio: Indietro dalla proposta esce dall'app, non la salta.
    BackHandler(onBack = if (mandatory && state is UpdateState.Available) onQuit else onDismiss)

    Column(
        Modifier.fillMaxSize().padding(horizontal = 96.dp, vertical = 56.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state) {
            is UpdateState.Available -> {
                Title(if (mandatory) "Aggiornamento necessario" else "Aggiornamento disponibile")
                Body("Lumo ${state.info.versionName} è pronta (tu hai la $currentVersion).")
                if (mandatory) Body("La tua versione è troppo vecchia: per continuare a usare Lumo serve aggiornare.")
                if (state.info.notes.isNotEmpty()) {
                    Text("Novità", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                    state.info.notes.take(6).forEach { Body("• $it") }
                }
                Buttons {
                    LumoButton("Aggiorna ora", onDownload, Modifier.focusRequester(focus))
                    if (mandatory) LumoButton("Esci da Lumo", onQuit) else LumoButton("Più tardi", onDismiss)
                }
                Small(
                    (if (state.info.size > 0) "Verrà scaricato un file di circa ${megabytes(state.info.size)}. " else "") +
                        "I tuoi dati restano al loro posto.",
                )
            }
            is UpdateState.Downloading -> {
                Title("Scarico Lumo ${state.info.versionName}…")
                Body(if (state.total > 0) "${megabytes(state.done)} di ${megabytes(state.total)}" else megabytes(state.done))
                ProgressLine(
                    if (state.total > 0) state.done.toFloat() / state.total else 0f,
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    thickness = 10.dp,
                )
                Buttons { LumoButton("Annulla", onDismiss, Modifier.focusRequester(focus)) }
            }
            is UpdateState.Downloaded -> {
                Title("Scaricato")
                Body("Apro l'installazione di Android…")
                Buttons { LumoButton("Chiudi", onDismiss, Modifier.focusRequester(focus)) }
            }
            is UpdateState.Installing -> {
                Title("Conferma l'installazione")
                Body("Android sta chiedendo il permesso di installare Lumo ${state.info.versionName}: premi OK sul telecomando.")
                Body("Se la finestra è sparita, riaprila qui sotto.")
                Buttons {
                    LumoButton("Installa", onInstall, Modifier.focusRequester(focus))
                    LumoButton("Chiudi", onDismiss)
                }
            }
            is UpdateState.NeedsPermission -> {
                Title("Serve un permesso")
                Body("Per installare l'aggiornamento Android deve consentire a Lumo di installare app. Lo fai una volta sola:")
                Body("1. Premi \"Apri impostazioni\"")
                Body("2. Attiva l'interruttore accanto a Lumo")
                Body("3. Premi Indietro per tornare qui")
                Buttons {
                    LumoButton("Apri impostazioni", onOpenPermission, Modifier.focusRequester(focus))
                    LumoButton("Annulla", onDismiss)
                }
            }
            is UpdateState.Failed -> {
                Title("Aggiornamento non riuscito", error = true)
                Text(state.error.title, style = MaterialTheme.typography.titleMedium)
                Body(state.error.hint)
                Buttons {
                    LumoButton("Riprova", onDownload, Modifier.focusRequester(focus))
                    LumoButton("Chiudi", onDismiss)
                }
            }
            else -> {
                Title("Aggiornamento")
                Buttons { LumoButton("Chiudi", onDismiss, Modifier.focusRequester(focus)) }
            }
        }
    }
}

@Composable
private fun Title(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.headlineLarge,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
private fun Body(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Small(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun Buttons(content: @Composable () -> Unit) {
    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { content() }
}

private fun megabytes(bytes: Long) = "%.1f MB".format(java.util.Locale.ITALY, bytes / 1_048_576.0)
