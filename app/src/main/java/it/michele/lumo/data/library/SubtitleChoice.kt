package it.michele.lumo.data.library

/** Una traccia di sottotitoli di un file, per come si riconosce da una visione all'altra. */
data class SubtitleTrack(val language: String?, val label: String?, val forced: Boolean)

/** La scelta fatta dal pannello per un film o un episodio. */
sealed interface SubtitleChoice {
    /** Spenti. */
    data object Off : SubtitleChoice

    /** Accesi: [track], che nel file era la numero [position] (da 0). */
    data class On(val track: SubtitleTrack, val position: Int) : SubtitleChoice {
        /**
         * Quale delle tracce di [available] riaccendere; null se nessuna corrisponde.
         * Prima quella identica, poi la stessa lingua (anche in un altro episodio).
         */
        fun pick(available: List<SubtitleTrack>): Int? {
            fun find(matches: (SubtitleTrack) -> Boolean): Int? =
                if (available.getOrNull(position)?.let(matches) == true) {
                    position
                } else {
                    available.indexOfFirst(matches).takeIf { it >= 0 }
                }
            find { it == track }?.let { return it }
            // Senza lingua non si indovina: un'altra traccia potrebbe essere in qualsiasi lingua.
            val language = track.language ?: return null
            return find { it.language == language && it.forced == track.forced }
                ?: find { it.language == language }
        }
    }

    fun encode(): String = when (this) {
        Off -> OFF
        // Il nome va per ultimo: può contenere qualsiasi carattere.
        is On -> listOf(ON, position, if (track.forced) 1 else 0, track.language.orEmpty(), track.label.orEmpty())
            .joinToString("|")
    }

    companion object {
        private const val OFF = "off"
        private const val ON = "on"

        fun decode(text: String): SubtitleChoice? {
            if (text == OFF) return Off
            val parts = text.split('|', limit = 5)
            if (parts.size != 5 || parts[0] != ON) return null
            val position = parts[1].toIntOrNull() ?: return null
            return On(
                SubtitleTrack(parts[3].ifEmpty { null }, parts[4].ifEmpty { null }, parts[2] == "1"),
                position,
            )
        }
    }
}
