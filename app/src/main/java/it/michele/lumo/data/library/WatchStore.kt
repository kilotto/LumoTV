package it.michele.lumo.data.library

import android.content.Context
import it.michele.lumo.data.xtream.XtreamCredentials
import java.security.MessageDigest

/**
 * Punto raggiunto nei film, sul dispositivo e separato per account (i numeri dei film valgono solo
 * per il loro server). Non contiene credenziali: l'account è riconosciuto da un'impronta.
 */
class WatchStore(context: Context) {
    private val preferences = context.getSharedPreferences("watch_movies", Context.MODE_PRIVATE)

    fun load(account: XtreamCredentials): Map<Int, WatchProgress> {
        val prefix = accountPrefix(account)
        return preferences.all.entries.mapNotNull { (key, value) ->
            if (!key.startsWith(prefix)) return@mapNotNull null
            val id = key.removePrefix(prefix).toIntOrNull() ?: return@mapNotNull null
            WatchProgress.decode(value as? String ?: return@mapNotNull null)?.let { id to it }
        }.toMap()
    }

    /** Via il punto raggiunto in tutti i film di [account]. */
    fun clear(account: XtreamCredentials) {
        val prefix = accountPrefix(account)
        preferences.edit().apply { preferences.all.keys.filter { it.startsWith(prefix) }.forEach(::remove) }.apply()
    }

    /** [progress] null = non più visto. */
    fun save(account: XtreamCredentials, movieId: Int, progress: WatchProgress?) {
        val key = accountPrefix(account) + movieId
        preferences.edit().apply {
            if (progress == null) remove(key) else putString(key, progress.encode())
        }.apply()
    }
}

/** Riconosce l'account con un'impronta: nelle chiavi non entrano né server né utente in chiaro. */
internal fun accountPrefix(account: XtreamCredentials): String =
    MessageDigest.getInstance("SHA-256")
        .digest("${account.server}\n${account.username}".toByteArray())
        .take(8)
        .joinToString("") { "%02x".format(it) } + ":"
