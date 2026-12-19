package it.michele.lumo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.michele.lumo.data.isOnline
import it.michele.lumo.data.secure.CredentialStore
import it.michele.lumo.data.xtream.AccountInfo
import it.michele.lumo.data.xtream.CatalogCache
import it.michele.lumo.data.xtream.ServerAddress
import it.michele.lumo.data.xtream.XtreamClient
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.data.xtream.XtreamError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Starting : Screen

    /** [saved] è valorizzato quando si stanno modificando dati già salvati. */
    data class Login(
        val saved: XtreamCredentials? = null,
        val loading: Boolean = false,
        val error: XtreamError? = null,
        val saveFailed: Boolean = false,
    ) : Screen

    data class Home(
        val credentials: XtreamCredentials,
        val account: AccountInfo? = null,
        val loading: Boolean = false,
        val error: XtreamError? = null,
    ) : Screen
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = CredentialStore(application)
    private val client = XtreamClient()
    private var job: Job? = null

    private val _screen = MutableStateFlow<Screen>(Screen.Starting)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { store.load() }
            if (saved == null) _screen.value = Screen.Login() else openHome(saved)
        }
    }

    fun login(server: String, username: String, password: String) {
        val current = _screen.value as? Screen.Login ?: return
        if (current.loading) return
        val address = ServerAddress.normalize(server)
        if (address == null) {
            _screen.value = current.copy(error = XtreamError.InvalidAddress, saveFailed = false)
            return
        }
        val credentials = XtreamCredentials(address, username.trim(), password.trim())
        _screen.value = current.copy(loading = true, error = null, saveFailed = false)
        job = viewModelScope.launch {
            try {
                val account = authenticate(credentials)
                val saved = runCatching { withContext(Dispatchers.IO) { store.save(credentials) } }
                saved.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                _screen.value = if (saved.isSuccess) {
                    Screen.Home(credentials, account)
                } else {
                    current.copy(loading = false, saveFailed = true)
                }
            } catch (e: XtreamError) {
                _screen.value = current.copy(loading = false, error = e)
            }
        }
    }

    fun cancelLogin() {
        val current = _screen.value as? Screen.Login ?: return
        job?.cancel()
        _screen.value = current.copy(loading = false)
    }

    /** Ricontrolla l'abbonamento senza perdere le credenziali se il server non risponde. */
    fun refresh() {
        val current = _screen.value as? Screen.Home ?: return
        if (!current.loading) openHome(current.credentials)
    }

    fun editCredentials() {
        val current = _screen.value as? Screen.Home ?: return
        job?.cancel()
        _screen.value = Screen.Login(saved = current.credentials)
    }

    fun closeEditing() {
        val saved = (_screen.value as? Screen.Login)?.saved ?: return
        job?.cancel()
        openHome(saved)
    }

    fun logout() {
        job?.cancel()
        _screen.value = Screen.Starting
        job = viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.clear()
                CatalogCache(getApplication()).clear()
            }
            _screen.value = Screen.Login()
        }
    }

    private fun openHome(credentials: XtreamCredentials) {
        _screen.value = Screen.Home(credentials, loading = true)
        job = viewModelScope.launch {
            _screen.value = try {
                Screen.Home(credentials, authenticate(credentials))
            } catch (e: XtreamError) {
                Screen.Home(credentials, error = e)
            }
        }
    }

    private suspend fun authenticate(credentials: XtreamCredentials): AccountInfo {
        if (!getApplication<Application>().isOnline()) throw XtreamError.NoNetwork
        return client.authenticate(credentials)
    }
}
