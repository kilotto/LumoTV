package it.michele.lumo.data.library

import android.content.Context
import it.michele.lumo.data.xtream.XtreamCredentials

/** Punto raggiunto negli episodi e ultimo episodio di ogni serie, sul dispositivo e separati per account. */
class EpisodeStore(context: Context) {
    private val progress = context.getSharedPreferences("watch_episodes", Context.MODE_PRIVATE)
    private val last = context.getSharedPreferences("watch_series", Context.MODE_PRIVATE)

    /** Per numero di episodio. */
    fun progress(account: XtreamCredentials): Map<String, WatchProgress> {
        val prefix = accountPrefix(account)
        return progress.all.entries.mapNotNull { (key, value) ->
            if (!key.startsWith(prefix)) return@mapNotNull null
            WatchProgress.decode(value as? String ?: return@mapNotNull null)?.let { key.removePrefix(prefix) to it }
        }.toMap()
    }

    /** Per numero di serie, l'ultimo episodio guardato. */
    fun lastEpisodes(account: XtreamCredentials): Map<Int, String> {
        val prefix = accountPrefix(account)
        return last.all.entries.mapNotNull { (key, value) ->
            if (!key.startsWith(prefix)) return@mapNotNull null
            val series = key.removePrefix(prefix).toIntOrNull() ?: return@mapNotNull null
            series to (value as? String ?: return@mapNotNull null)
        }.toMap()
    }

    /** [value] null = non più visto. */
    fun save(account: XtreamCredentials, episodes: List<String>, value: WatchProgress?) {
        val prefix = accountPrefix(account)
        progress.edit().apply {
            episodes.forEach { if (value == null) remove(prefix + it) else putString(prefix + it, value.encode()) }
        }.apply()
    }

    /** Via il punto raggiunto in tutti gli episodi di [account] e le serie «ultimo episodio». */
    fun clear(account: XtreamCredentials) {
        val prefix = accountPrefix(account)
        progress.edit().apply { progress.all.keys.filter { it.startsWith(prefix) }.forEach(::remove) }.apply()
        last.edit().apply { last.all.keys.filter { it.startsWith(prefix) }.forEach(::remove) }.apply()
    }

    fun saveLast(account: XtreamCredentials, seriesId: Int, episodeId: String) {
        last.edit().putString(accountPrefix(account) + seriesId, episodeId).apply()
    }
}
