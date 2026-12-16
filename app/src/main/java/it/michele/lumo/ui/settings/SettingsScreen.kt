package it.michele.lumo.ui.settings

import it.michele.lumo.ui.theme.SelectedOnPanel
import it.michele.lumo.ui.components.SidePanel
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.ui.Screen
import it.michele.lumo.ui.update.UpdateState
import it.michele.lumo.ui.components.TvRow
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Le voci del menu, come nella versione Apple. */
private enum class Pane(val title: String, val subtitle: String) {
    ACCOUNT("Account", "Il tuo accesso e lo stato dell'abbonamento."),
    CATALOG("Catalogo", "Cosa vedere e come presentarlo."),
    ABOUT("Informazioni", "Versione e riconoscimenti."),
}

/**
 * Menu a sinistra e contenuto a destra. La voce si apre appena ha il focus; destra (o OK) entra,
 * sinistra o Indietro tornano al menu. Finché l'abbonamento non è verificato c'è solo l'Account.
 */
@Composable
fun SettingsScreen(
    state: Screen.Home,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onLogout: () -> Unit,
    hideSuperHigh: Boolean,
    onHideSuperHigh: (Boolean) -> Unit,
    update: UpdateState,
    onCheckUpdate: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    val verified = state.account != null
    var pane by rememberSaveable { mutableStateOf(Pane.ACCOUNT) }
    val menuFocus = remember { Pane.entries.associateWith { FocusRequester() } }
    /** La prima voce del contenuto a schermo. */
    val contentFocus = remember { FocusRequester() }
    var inContent by remember { mutableStateOf(false) }
    val hasContent = true

    LaunchedEffect(verified) {
        withFrameNanos { }
        if (verified) menuFocus.getValue(pane).requestFocus() else contentFocus.requestFocus()
    }
    BackHandler(enabled = verified && inContent) { menuFocus.getValue(pane).requestFocus() }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        SidePanel("Impostazioni") {
            Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Pane.entries.filter { verified || it == Pane.ACCOUNT }.forEach { item ->
                TvRow(
                    onClick = { if (hasContent) contentFocus.requestFocus() },
                    selected = item == pane,
                    selectedColor = SelectedOnPanel,
                    modifier = Modifier
                        .focusRequester(menuFocus.getValue(item))
                        .focusProperties { right = contentFocus }
                        .onFocusChanged { if (it.isFocused) pane = item },
                ) {
                    Text(item.title)
                }
            }
            }
        }

        // Da qui sinistra torna sempre alla voce del menu da cui si è partiti.
        val row = Modifier.focusProperties { if (verified) left = menuFocus.getValue(pane) }
        Column(
            Modifier.weight(1f).padding(top = 24.dp, end = 48.dp).onFocusChanged { inContent = it.hasFocus },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(pane.title, style = MaterialTheme.typography.headlineLarge)
            Text(
                pane.subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            when (pane) {
                Pane.ACCOUNT -> Account(state, onRefresh, onEdit, onLogout, row, row.focusRequester(contentFocus))
                Pane.CATALOG -> {
                    TvRow(
                        onClick = { onHideSuperHigh(!hideSuperHigh) },
                        selected = true,
                        modifier = row.focusRequester(contentFocus),
                    ) {
                        Text("Altissima qualità", Modifier.weight(1f))
                        Text(if (hideSuperHigh) "Nascosta" else "Visibile")
                    }
                    Note(
                        "Se è nascosta non compaiono canali, film e serie 4K, UHD, RAW e REMUX: utile con una " +
                            "connessione lenta o un televisore non 4K. I preferiti e le altre tue liste restano " +
                            "visibili. Vale solo per questo dispositivo.",
                    )
                }
                Pane.ABOUT -> About(update, onCheckUpdate, onOpenUpdate, row.focusRequester(contentFocus))
            }
        }
    }
}

/** [first] è il modificatore della prima voce, [row] quello delle altre. */
@Composable
private fun Account(
    state: Screen.Home,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onLogout: () -> Unit,
    row: Modifier,
    first: Modifier,
) {
    var confirmLogout by remember { mutableStateOf(false) }
    val error = state.error
    if (error != null) {
        Text(error.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        Text(error.hint)
    }
    state.account?.let { account ->
        val expiry = account.expiresAt
            ?.let { DateFormat.getDateInstance(DateFormat.LONG, Locale.ITALY).format(Date(it * 1000)) }
            ?: "nessuna"
        Detail("Scadenza", expiry + if (account.isTrial) " (prova)" else "")
        account.maxConnections?.let { Detail("Connessioni consentite", "$it") }
    }

    // Senza abbonamento verificato la prima voce serve a riprovare, o mostra che si sta aspettando.
    val waiting = state.account == null || error != null
    if (waiting) {
        TvRow(onClick = { if (!state.loading) onRefresh() }, selected = true, modifier = first) {
            Text(if (state.loading) "Connessione in corso…" else if (error != null) "Riprova" else "Attendi…")
        }
    }
    TvRow(onClick = onEdit, selected = true, modifier = if (waiting) row else first) { Text("Modifica dati") }
    TvRow(
        onClick = { if (confirmLogout) onLogout() else confirmLogout = true },
        selected = true,
        modifier = row.onFocusChanged { if (!it.isFocused) confirmLogout = false },
    ) {
        Text(if (confirmLogout) "Premi di nuovo per uscire" else "Esci")
    }
}

@Composable
private fun About(update: UpdateState, onCheck: () -> Unit, onOpen: () -> Unit, first: Modifier) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Detail("Versione", version)
    val busy = update is UpdateState.Checking || update is UpdateState.Downloading
    TvRow(
        onClick = {
            when {
                busy -> Unit
                update is UpdateState.Available || update is UpdateState.Downloading -> onOpen()
                else -> onCheck()
            }
        },
        selected = true,
        modifier = first,
    ) {
        Text(
            when (update) {
                is UpdateState.Available -> "Aggiorna a ${update.info.versionName}"
                is UpdateState.Checking -> "Controllo in corso…"
                is UpdateState.Failed -> "Riprova a cercare aggiornamenti"
                else -> "Cerca aggiornamenti"
            },
            Modifier.weight(1f),
        )
        Text(
            when (update) {
                is UpdateState.UpToDate -> "Sei aggiornato"
                is UpdateState.Available -> "Nuova"
                is UpdateState.Failed -> update.error.title
                else -> ""
            },
        )
    }
    Note(
        "Lumo è un lettore: non fornisce canali, film o serie. Per la riproduzione usa AndroidX Media3 " +
            "(Apache 2.0) e il decoder FFmpeg di Jellyfin (GPL-3.0): chi riceve l'app ha diritto al sorgente. " +
            "Il carattere è Sora, con licenza SIL Open Font License 1.1.",
    )
}

@Composable
private fun Detail(label: String, value: String) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
