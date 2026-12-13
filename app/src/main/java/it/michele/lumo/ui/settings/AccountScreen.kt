package it.michele.lumo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.ui.Screen
import it.michele.lumo.ui.components.LumoButton
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Stato dell'abbonamento e gestione dei dati di accesso. */
@Composable
fun AccountScreen(
    state: Screen.Home,
    onHome: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onLogout: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    var confirmLogout by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 58.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val error = state.error
        Text(
            text = when {
                state.loading -> "Connessione in corso…"
                error != null -> error.title
                else -> "Account"
            },
            style = MaterialTheme.typography.headlineLarge,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
        )
        if (error != null) Text(error.hint, style = MaterialTheme.typography.bodyLarge)

        state.account?.let { account ->
            val expiry = account.expiresAt
                ?.let { DateFormat.getDateInstance(DateFormat.LONG, Locale.ITALY).format(Date(it * 1000)) }
                ?: "nessuna"
            Text("Scadenza: $expiry" + if (account.isTrial) " (prova)" else "")
            account.maxConnections?.let { Text("Connessioni consentite: $it") }
        }

        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LumoButton(
                text = when {
                    state.error != null -> "Riprova"
                    state.account != null -> "Torna alla Home"
                    else -> "Attendi…"
                },
                onClick = {
                    if (state.account != null) onHome() else if (!state.loading) onRefresh()
                },
                modifier = Modifier.focusRequester(firstFocus),
            )
            LumoButton("Modifica dati", onEdit)
            LumoButton(
                text = if (confirmLogout) "Premi di nuovo per uscire" else "Esci",
                onClick = { if (confirmLogout) onLogout() else confirmLogout = true },
                modifier = Modifier.onFocusChanged { if (!it.isFocused) confirmLogout = false },
            )
        }
    }
}
