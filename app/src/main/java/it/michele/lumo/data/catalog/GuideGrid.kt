package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Programme

/**
 * La griglia della guida: canali in righe, tempo in orizzontale. Il focus è una riga e un istante
 * (il cursore); il programma a fuoco è quello di quella riga a quell'ora. Tutto in secondi.
 */
object GuideGrid {
    /** Quanto tempo sta sullo schermo. */
    const val SPAN = 150 * 60L
    const val HALF_HOUR = 30 * 60L
    const val DAY = 86_400L

    private fun halfHour(time: Long) = time - Math.floorMod(time, HALF_HOUR)

    /**
     * Inizio della finestra che mostra [anchor]. [current] resta se l'istante si vede già, lasciando
     * mezz'ora libera a destra; altrimenti la finestra comincia mezz'ora prima.
     */
    fun window(anchor: Long, current: Long?): Long =
        if (current != null && anchor >= current && anchor <= current + SPAN - HALF_HOUR) {
            current
        } else {
            halfHour(anchor) - HALF_HOUR
        }

    /**
     * Dove finisce la casella di ogni programma: dove comincia il successivo, se il fornitore li manda
     * accavallati. Così i titoli non si sovrappongono (e vale la regola di [at]).
     */
    fun cells(programmes: List<Programme>): List<Pair<Programme, Long>> = programmes.mapIndexed { index, programme ->
        programme to minOf(programme.stop, programmes.getOrNull(index + 1)?.start ?: programme.stop)
    }

    /** Il programma a quell'ora; se c'è un buco, il successivo, altrimenti l'ultimo. */
    fun at(programmes: List<Programme>, time: Long): Programme? =
        // Se due si sovrappongono vale quello cominciato dopo, così spostandosi si va sempre avanti.
        programmes.lastOrNull { it.start <= time && time < it.stop }
            ?: programmes.firstOrNull { it.start > time }
            ?: programmes.lastOrNull()

    /** L'istante da usare per la finestra: il cursore, o l'inizio del programma se non lo contiene. */
    fun anchor(focused: Programme?, cursor: Long): Long =
        if (focused == null || cursor in focused.start until focused.stop) cursor else focused.start

    /** Il cursore su un programma: l'ora attuale se è in onda, altrimenti il suo inizio. */
    fun cursorOn(programme: Programme, now: Long): Long = if (programme.isNow(now)) now else programme.start

    /** Il programma prima (-1) o dopo (+1); null agli estremi. */
    fun step(programmes: List<Programme>, from: Programme, direction: Int): Programme? {
        val index = programmes.indexOf(from)
        return if (index < 0) null else programmes.getOrNull(index + direction)
    }

    /** Un giorno prima o dopo, restando dentro i programmi che ci sono. */
    fun jumpDay(programmes: List<Programme>, cursor: Long, direction: Int): Long {
        if (programmes.isEmpty()) return cursor
        return (cursor + direction * DAY).coerceIn(programmes.first().start, programmes.last().start)
    }

    /** La prima riga a schermo, spostata quel tanto che serve per vedere [row]. */
    fun top(row: Int, current: Int, count: Int, visible: Int): Int =
        current.coerceIn(row - visible + 1, row).coerceIn(0, (count - visible).coerceAtLeast(0))
}
