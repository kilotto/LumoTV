package it.michele.lumo.data.library

import it.michele.lumo.data.xtream.Episode

/** Cosa propone il pulsante principale della scheda di una serie. */
data class Resume(val episode: Episode, val kind: Kind, val startMillis: Long = 0) {
    enum class Kind {
        /** Dall'inizio di un episodio mai cominciato. */
        START,
        /** A metà di un episodio. */
        CONTINUE,
        /** L'ultimo è finito: quello dopo. */
        NEXT,
        /** Visto tutto: si ricomincia. */
        AGAIN,
    }

    companion object {
        /**
         * [episodes] in ordine; [lastId] è l'ultimo episodio guardato o segnato.
         * null se non ci sono episodi.
         */
        fun of(episodes: List<Episode>, progress: Map<String, WatchProgress>, lastId: String?): Resume? {
            val first = episodes.firstOrNull() ?: return null
            val index = episodes.indexOfFirst { it.id == lastId }
            if (index < 0) return Resume(first, Kind.START)
            val last = episodes[index]
            val saved = progress[last.id]
            if (saved?.resumable == true) return Resume(last, Kind.CONTINUE, saved.positionMillis)
            if (saved?.finished != true) return Resume(last, Kind.START)
            val next = episodes.drop(index + 1).firstOrNull { progress[it.id]?.finished != true }
            if (next == null) return Resume(first, Kind.AGAIN)
            val started = progress[next.id]
            return if (started?.resumable == true) {
                Resume(next, Kind.CONTINUE, started.positionMillis)
            } else {
                Resume(next, Kind.NEXT)
            }
        }
    }
}
