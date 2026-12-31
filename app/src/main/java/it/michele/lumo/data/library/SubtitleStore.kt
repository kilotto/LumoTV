package it.michele.lumo.data.library

import android.content.Context
import it.michele.lumo.data.xtream.XtreamCredentials

/** La scelta dei sottotitoli di film ed episodi, sul dispositivo e separata per account. */
class SubtitleStore(context: Context, isEpisode: Boolean) {
    private val preferences = context.getSharedPreferences(
        if (isEpisode) "subtitles_episodes" else "subtitles_movies",
        Context.MODE_PRIVATE,
    )

    /** null = mai scelto. */
    fun load(account: XtreamCredentials, id: String): SubtitleChoice? =
        preferences.getString(accountPrefix(account) + id, null)?.let(SubtitleChoice::decode)

    fun save(account: XtreamCredentials, id: String, choice: SubtitleChoice) {
        preferences.edit().putString(accountPrefix(account) + id, choice.encode()).apply()
    }

    fun clear(account: XtreamCredentials) {
        val prefix = accountPrefix(account)
        preferences.edit().apply { preferences.all.keys.filter { it.startsWith(prefix) }.forEach(::remove) }.apply()
    }
}
