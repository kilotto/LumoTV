package it.michele.lumo.ui.login

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.R
import it.michele.lumo.ui.Screen
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.TvTextField

@Composable
fun LoginScreen(
    state: Screen.Login,
    onLogin: (server: String, username: String, password: String) -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
) {
    // La password non usa rememberSaveable: non deve finire nello stato salvato su disco.
    var server by rememberSaveable { mutableStateOf(state.saved?.server.orEmpty()) }
    var username by rememberSaveable { mutableStateOf(state.saved?.username.orEmpty()) }
    var password by remember { mutableStateOf(state.saved?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }

    val serverFocus = remember { FocusRequester() }
    val usernameFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    val complete = server.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    LaunchedEffect(Unit) { serverFocus.requestFocus() }
    BackHandler(enabled = state.loading) { onCancel() }
    BackHandler(enabled = !state.loading && state.saved != null) { onClose() }

    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 58.dp),
        horizontalArrangement = Arrangement.spacedBy(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Image(painterResource(R.drawable.logo_lumo), contentDescription = "Lumo", modifier = Modifier.width(240.dp))
            Text(
                "Inserisci i dati Xtream Codes che ti ha dato il tuo fornitore. " +
                    "Restano cifrati su questo dispositivo.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            modifier = Modifier
                .width(400.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 27.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvTextField(
                label = "Server",
                value = server,
                onValueChange = { server = it },
                focusRequester = serverFocus,
                placeholder = "nome.dominio:8080",
                keyboardType = KeyboardType.Uri,
                onImeAction = { usernameFocus.requestFocus() },
            )
            TvTextField(
                label = "Nome utente",
                value = username,
                onValueChange = { username = it },
                focusRequester = usernameFocus,
                keyboardType = KeyboardType.Email,
                onImeAction = { passwordFocus.requestFocus() },
            )
            TvTextField(
                label = "Password",
                value = password,
                onValueChange = { password = it },
                focusRequester = passwordFocus,
                keyboardType = KeyboardType.Password,
                hidden = !showPassword,
                imeAction = ImeAction.Done,
                onImeAction = { submitFocus.requestFocus() },
            )
            LumoButton(
                text = if (showPassword) "Nascondi password" else "Mostra password",
                onClick = { showPassword = !showPassword },
            )

            val error = state.error
            when {
                state.loading -> Text("Connessione in corso…")
                state.saveFailed -> ErrorText(
                    "Impossibile salvare le credenziali",
                    "Riavvia la Fire TV e riprova.",
                )
                error != null -> ErrorText(error.title, error.hint)
                !complete -> Text(
                    "Compila tutti e tre i campi.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LumoButton(
                text = if (state.loading) "Annulla" else "Accedi",
                onClick = {
                    if (state.loading) onCancel()
                    else if (complete) onLogin(server, username, password)
                },
                modifier = Modifier.focusRequester(submitFocus),
            )
        }
    }
}

@Composable
private fun ErrorText(title: String, hint: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        Text(hint, style = MaterialTheme.typography.bodyMedium)
    }
}
