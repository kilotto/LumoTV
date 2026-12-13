package it.michele.lumo.data.library

/** A che punto si è arrivati in un film o in un episodio. */
data class WatchProgress(val positionMillis: Long, val durationMillis: Long) {
    val fraction: Float
        get() = if (durationMillis > 0) (positionMillis.toFloat() / durationMillis).coerceIn(0f, 1f) else 0f

    /** Oltre il 95% conta come visto. */
    val finished: Boolean get() = fraction > 0.95f

    /** Ha senso proporre "Riprendi". */
    val resumable: Boolean get() = !finished && positionMillis > MIN_MILLIS

    fun encode(): String = "$positionMillis,$durationMillis"

    companion object {
        /** Sotto i 30 secondi non si ricorda nulla. */
        const val MIN_MILLIS = 30_000L

        /** Segnato come visto a mano: la durata vera non serve. */
        val WATCHED = WatchProgress(1, 1)

        fun decode(text: String): WatchProgress? {
            val parts = text.split(',').mapNotNull { it.toLongOrNull() }
            return if (parts.size == 2) WatchProgress(parts[0], parts[1]) else null
        }
    }
}
