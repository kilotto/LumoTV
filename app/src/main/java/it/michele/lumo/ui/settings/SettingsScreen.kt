package it.michele.lumo.ui.settings

import it.michele.lumo.data.xtream.Category
import it.michele.lumo.ui.theme.SelectedOnPanel
import it.michele.lumo.ui.components.SidePanel
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import it.michele.lumo.data.DeviceSettings
import it.michele.lumo.data.xtream.Channel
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
    PLAYBACK("Riproduzione", "Come si avviano i canali."),
    CATALOG("Catalogo", "Cosa vedere e come presentarlo."),
    HIDDEN("Nascosti", "Canali e categorie tolti dagli elenchi: si rimostrano da qui."),
    LIBRARY("Libreria", "Preferiti, Da vedere e cronologia."),
    ABOUT("Informazioni", "Versione e riconoscimenti."),
}

/** Le impostazioni del catalogo e ciò che serve per gestirle. */
class CatalogSettings(
    val hideSuperHigh: Boolean,
    val onHideSuperHigh: (Boolean) -> Unit,
    val hideAdult: Boolean,
    val onHideAdult: (Boolean) -> Unit,
    val channelCount: Int,
    val movieCount: Int,
    val seriesCount: Int,
    val hiddenChannels: List<Channel>,
    val onShowChannel: (Int) -> Unit,
    val onShowAllChannels: () -> Unit,
    val hiddenCategories: List<Category>,
    val onShowCategory: (String) -> Unit,
    val onShowAllCategories: () -> Unit,
    val onReload: () -> Unit,
)

/** Azioni sulla libreria: [unwatchedFavorites] sono i film e le serie preferiti non ancora finiti. */
class LibrarySettings(
    val unwatchedFavorites: Int,
    val onMoveUnwatched: () -> Unit,
    val onClearHistory: () -> Unit,
)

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
    catalog: CatalogSettings,
    library: LibrarySettings,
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
    val scope = rememberCoroutineScope()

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
            Modifier.weight(1f).padding(top = 24.dp, end = 48.dp).onFocusChanged { inContent = it.hasFocus }
                .verticalScroll(rememberScrollState()),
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
                Pane.PLAYBACK -> Playback(row.focusRequester(contentFocus))
                Pane.CATALOG -> Catalog(
                    catalog, row, row.focusRequester(contentFocus),
                    onOpenHidden = {
                        // Il focus passa dal menu alla voce, poi al suo contenuto: mai una riga a fuoco che sparisce.
                        scope.launch {
                            menuFocus.getValue(Pane.HIDDEN).requestFocus()
                            withFrameNanos { }
                            contentFocus.requestFocus()
                        }
                    },
                )
                Pane.HIDDEN -> HiddenChannels(catalog, row.focusRequester(contentFocus), row, contentFocus)
                Pane.LIBRARY -> LibraryPane(library, row, row.focusRequester(contentFocus))
                Pane.ABOUT -> About(update, onCheckUpdate, onOpenUpdate, row.focusRequester(contentFocus))
            }
        }
    }
}

@Composable
private fun Toggle(label: String, value: String, onClick: () -> Unit, modifier: Modifier) {
    TvRow(onClick = onClick, selected = true, modifier = modifier) {
        Text(label, Modifier.weight(1f))
        Text(value)
    }
}

@Composable
private fun Playback(first: Modifier) {
    val context = LocalContext.current
    val settings = remember { DeviceSettings(context) }
    var seconds by remember { mutableIntStateOf(settings.liveTimeoutSeconds) }
    Toggle(
        "Attesa all'avvio di un canale", "$seconds secondi",
        onClick = {
            seconds = TIMEOUTS[(TIMEOUTS.indexOf(seconds) + 1) % TIMEOUTS.size]
            settings.liveTimeoutSeconds = seconds
        },
        modifier = first,
    )
    Note(
        "Quanto aspettare un canale che non parte prima di dire che non va. Un'attesa breve rende lo " +
            "zapping più rapido; una più lunga lascia tempo ai canali lenti. Vale dal prossimo canale aperto.",
    )
}

private val TIMEOUTS = listOf(8, 12, 15, 20, 30)

@Composable
private fun Catalog(
    catalog: CatalogSettings,
    row: Modifier,
    first: Modifier,
    onOpenHidden: () -> Unit,
) {
    var reloaded by remember { mutableStateOf(false) }
    Toggle(
        "Altissima qualità", if (catalog.hideSuperHigh) "Nascosta" else "Visibile",
        { catalog.onHideSuperHigh(!catalog.hideSuperHigh) }, first,
    )
    Note(
        "Se è nascosta non compaiono canali, film e serie 4K, UHD, RAW e REMUX: utile con una " +
            "connessione lenta o un televisore non 4K. I preferiti e le altre tue liste restano " +
            "visibili. Vale solo per questo dispositivo.",
    )
    Toggle(
        "Contenuti per adulti", if (catalog.hideAdult) "Nascosti" else "Visibili",
        { catalog.onHideAdult(!catalog.hideAdult) }, row,
    )
    Toggle("Canali e categorie nascosti", "${catalog.hiddenChannels.size + catalog.hiddenCategories.size}", onOpenHidden, row)
    Toggle(
        "Aggiorna catalogo", if (reloaded) "Avviato" else "",
        onClick = {
            reloaded = true
            catalog.onReload()
        },
        modifier = row,
    )
    Detail("Canali", "${catalog.channelCount}")
    Detail("Film", "${catalog.movieCount}")
    Detail("Serie", "${catalog.seriesCount}")
    Note(
        "Per nascondere un canale o una categoria: nella lista tieni premuto OK e scegli «Nascondi canale» " +
            "o «Nascondi categoria».",
    )
}

/** Canali e categorie nascosti: si rimostrano uno alla volta o tutti insieme. «Mostra tutti» c'è sempre: tiene il focus. */
@Composable
private fun HiddenChannels(catalog: CatalogSettings, first: Modifier, row: Modifier, firstFocus: FocusRequester) {
    val total = catalog.hiddenChannels.size + catalog.hiddenCategories.size
    TvRow(
        onClick = {
            if (total > 0) {
                catalog.onShowAllChannels()
                catalog.onShowAllCategories()
            }
        },
        selected = true,
        modifier = first,
    ) {
        Text("Mostra tutti", Modifier.weight(1f))
        Text("$total")
    }
    if (total == 0) {
        Note(
            "Niente di nascosto. Per nascondere un canale o una categoria: nella lista tieni premuto OK " +
                "e scegli «Nascondi canale» o «Nascondi categoria».",
        )
    }
    // La riga premuta esce dall'elenco: il focus va prima alla prima riga, sempre presente.
    catalog.hiddenCategories.forEach { category ->
        TvRow(
            onClick = {
                firstFocus.requestFocus()
                catalog.onShowCategory(category.id)
            },
            modifier = row,
        ) {
            Text("Categoria · ${category.name}", Modifier.weight(1f), maxLines = 1)
            Text("Mostra")
        }
    }
    catalog.hiddenChannels.forEach { channel ->
        TvRow(
            onClick = {
                firstFocus.requestFocus()
                catalog.onShowChannel(channel.id)
            },
            modifier = row,
        ) {
            Text(channel.name, Modifier.weight(1f), maxLines = 1)
            Text("Mostra")
        }
    }
}

@Composable
private fun LibraryPane(library: LibrarySettings, row: Modifier, first: Modifier) {
    var confirmMove by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val count = library.unwatchedFavorites
    Toggle(
        "Sposta in Da vedere i preferiti non visti",
        when {
            count == 0 -> "Nessuno"
            confirmMove -> "Premi di nuovo: $count"
            else -> "$count"
        },
        onClick = {
            if (count == 0) return@Toggle
            if (confirmMove) {
                library.onMoveUnwatched()
                confirmMove = false
            } else {
                confirmMove = true
            }
        },
        modifier = first.onFocusChanged { if (!it.isFocused) confirmMove = false },
    )
    Note(
        "Il cuore è per ciò che hai amato e guida i suggerimenti; il segnalibro per ciò che vuoi vedere. " +
            "Questa azione sposta tra i Da vedere i film e le serie preferiti che non hai ancora finito.",
    )
    Toggle(
        "Cancella cronologia e progressi",
        if (confirmClear) "Premi di nuovo" else "",
        onClick = {
            if (confirmClear) {
                library.onClearHistory()
                confirmClear = false
            } else {
                confirmClear = true
            }
        },
        modifier = row.onFocusChanged { if (!it.isFocused) confirmClear = false },
    )
    Note("Toglie canali recenti, Continua a guardare, visti e punti raggiunti. Preferiti e Da vedere restano.")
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
