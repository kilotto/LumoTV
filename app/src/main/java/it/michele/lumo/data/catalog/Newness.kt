package it.michele.lumo.data.catalog

import android.content.Context
import it.michele.lumo.data.library.accountPrefix
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.Title
import it.michele.lumo.data.xtream.XtreamCredentials

/**
 * Il segno «nuovo» davanti al titolo: film aggiunti dall'ultima volta che si è aperto
 * Film > «Aggiunti di recente» (e restano fino al prossimo arrivo), ma mai oltre [MAX_DAYS] giorni. Le serie no: la loro data
 * è quella dell'ultimo aggiornamento, non della comparsa.
 */
object Newness {
    const val MAX_DAYS = 14
    /** Prima volta su questo dispositivo: non c'è un'ultima visita. */
    const val FIRST_DAYS = 3

    /**
     * Da quando un film è nuovo (secondi Unix). Dopo una visita i segni restano ([baseline]) finché non
     * arriva almeno un film aggiunto dopo la visita ([newestAdded] > [lastSeen]): allora restano solo i nuovi arrivi.
     */
    fun since(lastSeen: Long, baseline: Long, newestAdded: Long, now: Long): Long {
        if (lastSeen <= 0) return now - FIRST_DAYS * 86_400L
        val floor = now - MAX_DAYS * 86_400L
        return maxOf(if (newestAdded > lastSeen) lastSeen else baseline.takeIf { it > 0 } ?: lastSeen, floor)
    }

    fun isNew(title: Title, since: Long, now: Long = System.currentTimeMillis() / 1000): Boolean =
        title is Movie && title.added > since && title.added <= now
}

/** L'ultima visita a «Aggiunti di recente», sul dispositivo e per account. */
class NewnessStore(context: Context) {
    private val preferences = context.getSharedPreferences("newness", Context.MODE_PRIVATE)

    fun lastSeen(account: XtreamCredentials): Long = preferences.getLong(accountPrefix(account) + "movies", 0L)

    /** Da dove valevano i segni quando si è visto l'elenco; 0 se non salvato. */
    fun baseline(account: XtreamCredentials): Long = preferences.getLong(accountPrefix(account) + "base", 0L)

    fun markSeen(account: XtreamCredentials, now: Long, baseline: Long) {
        preferences.edit()
            .putLong(accountPrefix(account) + "movies", now)
            .putLong(accountPrefix(account) + "base", baseline)
            .apply()
    }
}
