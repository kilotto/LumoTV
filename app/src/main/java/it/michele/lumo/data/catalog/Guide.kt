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
}
