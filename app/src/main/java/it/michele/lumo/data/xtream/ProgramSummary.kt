package it.michele.lumo.data.xtream

/**
 * La descrizione di un programma, ripulita come nella versione Apple: alcune guide mandano un nome
 * del cast per riga, la firma del servizio e le date di disponibilità.
 */
data class ProgramSummary(val text: String, val people: List<String>) {

    /** «Con …», oppure vuoto. */
    val cast: String get() = if (people.isEmpty()) "" else "Con ${people.joinToString(", ")}"

    companion object {
        // Firma del servizio che compila la guida: «- EPG by epg-guide.com».
        private val SIGNATURE = Regex("""[\s\-–]*\bEPG by \S+\s*$""", RegexOption.IGNORE_CASE)

        // Righe che dicono solo quando il titolo è disponibile: «Italia: 23/11/2026 al 07/12/2026.»
        private val AVAILABILITY = Regex("""\p{L}+:\s*\d{1,2}/\d{1,2}/\d{4}\s+al\s+\d{1,2}/\d{1,2}/\d{4}\.?""")

        fun of(raw: String): ProgramSummary {
            val lines = raw.replace(SIGNATURE, "").lines().map { it.trim() }
                .filter { it.isNotEmpty() && !AVAILABILITY.matches(it) }
            val prose = mutableListOf<String>()
            val people = mutableListOf<String>()
            val run = mutableListOf<String>()
            fun closeRun() {
                // Almeno tre righe di fila, in maggioranza nome e cognome: altrimenti è testo normale.
                val fullNames = run.count { ' ' in it }
                if (run.size >= 3 && fullNames * 2 > run.size) people += run else prose += run
                run.clear()
            }
            for (line in lines) {
                if (looksLikeName(line)) {
                    run += line
                } else {
                    closeRun()
                    prose += line
                }
            }
            closeRun()
            return ProgramSummary(prose.joinToString("\n"), people)
        }

        private fun looksLikeName(line: String): Boolean {
            val words = line.split(' ').filter { it.isNotEmpty() }
            return line.length <= 40 && words.size in 1..5 &&
                words.first().first().isUpperCase() && words.last().first().isUpperCase() &&
                line.none { it.isDigit() || it in ",:;!?" }
        }
    }
}
