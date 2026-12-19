package it.michele.lumo.ui.update

import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.michele.lumo.BuildConfig
import it.michele.lumo.data.isOnline
import it.michele.lumo.data.update.UpdateClient
import it.michele.lumo.data.update.UpdateError
import it.michele.lumo.data.update.UpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val done: Long, val total: Long) : UpdateState
    /** Scaricato e verificato: si sta per aprire l'installazione di Android. */
    data class Downloaded(val info: UpdateInfo, val file: File) : UpdateState
    /** Manca il permesso "installa app sconosciute". */
    data class NeedsPermission(val info: UpdateInfo, val file: File) : UpdateState
    /** La finestra di Android è stata aperta: serve l'OK con il telecomando. */
    data class Installing(val info: UpdateInfo, val file: File) : UpdateState
    /** [info] è valorizzato se l'aggiornamento era già stato trovato (per riprovare). */
    data class Failed(val error: UpdateError, val info: UpdateInfo?) : UpdateState
}

/** [visible]: la schermata a tutto schermo è aperta. */
data class UpdateUi(val state: UpdateState = UpdateState.Idle, val visible: Boolean = false) {
    /** Obbligatorio: la versione nuova ha più di 7 giorni, non si può rimandare. */
    val mandatory: Boolean get() = state.info()?.isMandatory(System.currentTimeMillis() / 1000) == true
}

/** L'aggiornamento a cui lo stato si riferisce, se lo sa. */
fun UpdateState.info(): UpdateInfo? = when (this) {
    is UpdateState.Available -> info
    is UpdateState.Downloading -> info
    is UpdateState.Downloaded -> info
    is UpdateState.NeedsPermission -> info
    is UpdateState.Installing -> info
    is UpdateState.Failed -> info
    else -> null
}

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    // BuildConfig.UPDATE_MANIFEST è vuoto in ogni build vera: serve solo alle prove locali.
    private val client = if (BuildConfig.UPDATE_MANIFEST.isEmpty()) {
        UpdateClient()
    } else {
        UpdateClient(BuildConfig.UPDATE_MANIFEST, allowHttp = true)
    }
    private var job: Job? = null
    private val startedAt = SystemClock.elapsedRealtime()
    private val _ui = MutableStateFlow(UpdateUi())
    val ui: StateFlow<UpdateUi> = _ui.asStateFlow()

    private val dir get() = File(getApplication<Application>().cacheDir, "update")

    private val installedCode: Int
        get() {
            val app = getApplication<Application>()
            return PackageInfoCompat.getLongVersionCode(app.packageManager.getPackageInfo(app.packageName, 0)).toInt()
        }

    init {
        check(auto = true)
    }

    /** Dalle Impostazioni: controlla e, se c'è una versione nuova, apre la schermata. */
    fun checkNow() = check(auto = false)

    private fun check(auto: Boolean) {
        val state = _ui.value.state
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        _ui.value = _ui.value.copy(state = UpdateState.Checking)
        job = viewModelScope.launch {
            try {
                if (!getApplication<Application>().isOnline()) throw UpdateError.NoNetwork
                val info = client.latest()
                if (info.isNewerThan(installedCode)) {
                    // All'avvio la proposta compare solo se arriva subito: non deve interrompere chi ha già iniziato a guardare.
                    val show = !auto || SystemClock.elapsedRealtime() - startedAt < AUTO_WINDOW_MS
                    _ui.value = UpdateUi(UpdateState.Available(info), visible = show)
                } else {
                    dir.deleteRecursively()
                    _ui.value = UpdateUi(UpdateState.UpToDate)
                }
            } catch (e: UpdateError) {
                // Il controllo automatico fallito non disturba nessuno.
                _ui.value = if (auto) UpdateUi() else UpdateUi(UpdateState.Failed(e, null), visible = false)
            }
        }
    }

    /** Dalla riga delle Impostazioni quando la versione nuova è già stata trovata. */
    fun open() {
        _ui.value = _ui.value.copy(visible = true)
    }

    /** "Più tardi" o Indietro: se si sta scaricando, annulla. */
    fun dismiss() {
        val state = _ui.value.state
        if (state is UpdateState.Downloading) {
            job?.cancel()
            _ui.value = UpdateUi(UpdateState.Available(state.info), visible = true)
            return
        }
        // Obbligatorio: non si esce dalla schermata, si torna alla proposta con «Aggiorna ora» e «Esci».
        state.info()?.takeIf { it.isMandatory(System.currentTimeMillis() / 1000) }?.let {
            _ui.value = UpdateUi(UpdateState.Available(it), visible = true)
            return
        }
        // Permesso negato o installazione abbandonata: l'aggiornamento resta disponibile.
        val info = when (state) {
            is UpdateState.NeedsPermission -> state.info
            is UpdateState.Installing -> state.info
            is UpdateState.Downloaded -> state.info
            else -> null
        }
        _ui.value = UpdateUi(if (info != null) UpdateState.Available(info) else state, visible = false)
    }

    fun download() {
        val info = when (val s = _ui.value.state) {
            is UpdateState.Available -> s.info
            is UpdateState.Failed -> s.info ?: return retryCheck()
            is UpdateState.Installing -> s.info
            else -> return
        }
        if (!getApplication<Application>().isOnline()) {
            _ui.value = _ui.value.copy(state = UpdateState.Failed(UpdateError.NoNetwork, info))
            return
        }
        _ui.value = _ui.value.copy(state = UpdateState.Downloading(info, 0, info.size), visible = true)
        job = viewModelScope.launch {
            try {
                dir.deleteRecursively()
                val file = client.download(info, File(dir, "lumo-${info.versionCode}.apk")) { done, total ->
                    _ui.value = _ui.value.copy(state = UpdateState.Downloading(info, done, total))
                }
                _ui.value = _ui.value.copy(state = UpdateState.Downloaded(info, file))
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateError) {
                _ui.value = _ui.value.copy(state = UpdateState.Failed(e, info))
            }
        }
    }

    private fun retryCheck() {
        _ui.value = UpdateUi()
        checkNow()
    }

    /** Apre l'installazione di Android, o chiede prima il permesso. */
    fun install(activity: Activity) {
        val (info, file) = when (val s = _ui.value.state) {
            is UpdateState.Downloaded -> s.info to s.file
            is UpdateState.NeedsPermission -> s.info to s.file
            is UpdateState.Installing -> s.info to s.file
            else -> return
        }
        if (!canInstall(activity)) {
            _ui.value = _ui.value.copy(state = UpdateState.NeedsPermission(info, file))
            return
        }
        try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.update", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            activity.startActivity(intent)
            _ui.value = _ui.value.copy(state = UpdateState.Installing(info, file))
        } catch (e: ActivityNotFoundException) {
            _ui.value = _ui.value.copy(state = UpdateState.Failed(UpdateError.CannotInstall, info))
        } catch (e: IllegalArgumentException) {
            _ui.value = _ui.value.copy(state = UpdateState.Failed(UpdateError.CannotInstall, info))
        }
    }

    /** Apre la pagina di Android dove si concede il permesso a Lumo. */
    fun openPermissionSettings(activity: Activity) {
        // Fire OS 5 (Android 7.1) ha solo l'interruttore generale "App da origini sconosciute".
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
        try {
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            val info = (_ui.value.state as? UpdateState.NeedsPermission)?.info
            _ui.value = _ui.value.copy(state = UpdateState.Failed(UpdateError.CannotInstall, info))
        }
    }

    /** Tornati dalle impostazioni di Android: se il permesso c'è, si prosegue. */
    fun onResume(activity: Activity) {
        if (_ui.value.state is UpdateState.NeedsPermission && canInstall(activity)) {
            install(activity)
        }
    }

    @Suppress("DEPRECATION")
    private fun canInstall(activity: Activity): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity.packageManager.canRequestPackageInstalls()
        } else {
            Settings.Secure.getInt(activity.contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 0) == 1
        }

    private companion object {
        const val AUTO_WINDOW_MS = 20_000L
    }
}
