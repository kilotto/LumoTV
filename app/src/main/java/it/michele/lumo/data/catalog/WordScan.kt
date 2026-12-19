package it.michele.lumo.data.catalog

/**
 * Cerca parole ASCII dentro un testo senza maiuscole/minuscole, guardando solo dove una parola può cominciare.
 * Su decine di migliaia di titoli, su una Fire TV, `contains(ignoreCase = true)` per ogni parola era lento.
 * Equivale a `words.any { text.contains(it, ignoreCase = true) }` per parole ASCII.
 */
internal class WordScan(words: List<String>) {
    private val words = words.map { it.lowercase() }
    private val starts = BooleanArray(128).also { table ->
        this.words.forEach { word ->
            table[word[0].code] = true
            table[word[0].uppercaseChar().code] = true
        }
    }

    fun containsAny(text: CharSequence): Boolean {
        for (i in text.indices) {
            val c = text[i].code
            if (c < 128 && starts[c]) {
                for (word in words) {
                    if (matchesAt(text, i, word)) return true
                }
            }
        }
        return false
    }

    private fun matchesAt(text: CharSequence, start: Int, word: String): Boolean {
        if (start + word.length > text.length) return false
        for (k in word.indices) {
            val c = text[start + k]
            val lower = if (c in 'A'..'Z') c + 32 else c
            if (lower != word[k]) return false
        }
        return true
    }
}
