package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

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

    fun days(programmes: List<Programme>, zone: TimeZone = TimeZone.getDefault()): List<Long> =
        programmes.map { day(it.start, zone) }.distinct()

    /**
     * Passando al giorno prima (-1) o dopo (+1) si resta circa alla stessa ora.
     * null se in quella direzione non c'è altro.
     */
    fun moveDay(
        programmes: List<Programme>,
        from: Programme,
        step: Int,
        zone: TimeZone = TimeZone.getDefault(),
    ): Programme? {
        val days = days(programmes, zone)
        val current = day(from.start, zone)
        val target = days.getOrNull(days.indexOf(current) + step) ?: return null
        val wanted = target + (from.start - current)
        return programmes.filter { day(it.start, zone) == target }.minByOrNull { abs(it.start - wanted) }
    }

    private const val DAY = 86_400L
}
