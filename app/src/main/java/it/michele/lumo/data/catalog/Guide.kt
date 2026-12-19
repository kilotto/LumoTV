package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import java.util.Calendar
import java.util.TimeZone

/** Regole della guida TV, senza dipendenze da Android. */
object Guide {
    fun now(programmes: List<Programme>, now: Long): Programme? = programmes.firstOrNull { it.isNow(now) }

    fun next(programmes: List<Programme>, now: Long): Programme? = programmes.firstOrNull { it.start > now }

    /** Si può rivedere (o ricominciare) solo ciò che è già iniziato ed è ancora in archivio. */
    fun canReplay(channel: Channel, programme: Programme, now: Long): Boolean =
        channel.hasArchive && programme.start < now && programme.start > now - channel.archiveDays * DAY

    /**
     * Il programma subito dopo [current], solo se è la stessa trasmissione (stesso titolo prima di
     * «:» o « - ») e si può rivedere: serve a far proseguire il Replay (puntate di fila).
     */
    fun nextOfSameShow(channel: Channel, programmes: List<Programme>, current: Programme, now: Long): Programme? {
        val next = programmes.filter { it.start >= current.stop - SEQUENCE_TOLERANCE && it !== current }
            .minByOrNull { it.start } ?: return null
        // Deve seguire senza buchi: un programma di ore dopo non è il «successivo».
        if (next.start - current.stop > SEQUENCE_TOLERANCE) return null
        return next.takeIf { sameShow(current.title, it.title) && canReplay(channel, it, now) }
    }

    fun sameShow(a: String, b: String): Boolean {
        val first = showName(a)
        return first.isNotEmpty() && first == showName(b)
    }

    private fun showName(title: String): String =
        title.split(':', '–', '—', '…').first().substringBefore(" - ")
            .lowercase().filter { it.isLetterOrDigit() }

    /** Programma su cui aprire la guida: quello in onda, altrimenti il prossimo, altrimenti l'ultimo. */
    fun initial(programmes: List<Programme>, now: Long): Programme? =
        now(programmes, now) ?: next(programmes, now) ?: programmes.lastOrNull()

    /** Mezzanotte del giorno di [time], nel fuso del dispositivo. */
    fun day(time: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val calendar = Calendar.getInstance(zone)
        calendar.timeInMillis = time * 1000
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis / 1000
    }

    private const val DAY = 86_400L
    private const val SEQUENCE_TOLERANCE = 300L
}
