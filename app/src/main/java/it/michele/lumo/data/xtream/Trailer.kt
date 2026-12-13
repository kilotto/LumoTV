package it.michele.lumo.data.xtream

/**
 * Codice del video YouTube da quello che manda il fornitore: il codice da solo o un indirizzo
 * (watch, youtu.be, embed, shorts). Il resto si scarta, perché finisce in un indirizzo da aprire.
 */
object Trailer {
    /** Quante altre versioni dello stesso titolo interrogare se la scheda non ha il trailer. */
    const val MAX_VERSIONS = 6

    private val inAddress = Regex("""(?:[?&]v=|youtu\.be/|/embed/|/shorts/)([A-Za-z0-9_-]+)""")
    private val code = Regex("""[A-Za-z0-9_-]{6,20}""")

    fun youtubeId(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        val candidate = inAddress.find(text)?.groupValues?.get(1) ?: text
        return candidate.takeIf(code::matches)
    }
}
