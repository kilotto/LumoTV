package it.michele.lumo.data.catalog

import java.text.Normalizer

/** Canali, film e serie in altissima qualità (4K, UHD, RAW, REMUX), da nascondere se richiesto. Come nella versione Apple. */
object SuperHighQuality {
    private val quick = WordScan(listOf("4K", "UHD", "2160", "RAW", "REMUX"))
    private val markers = setOf("4K", "UHD", "2160", "2160P", "RAW", "REMUX")

    /** Riconosce i marcatori come parole intere, anche scritti in apice (es. "ᴿᴬᵂ"). */
    fun matches(text: String): Boolean {
        // Nel testo solo ASCII un marcatore deve comparire per forza: quasi tutti i titoli si scartano qui.
        if (text.all { it.code < 128 } && !quick.containsAny(text)) return false
        // Il testo solo ASCII non cambia con la normalizzazione: si evita, e la regex per ogni titolo.
        val normalized = if (text.all { it.code < 128 }) text else Normalizer.normalize(text, Normalizer.Form.NFKC)
        val upper = normalized.uppercase()
        var start = -1
        var i = 0
        while (i <= upper.length) {
            val cp = if (i < upper.length) upper.codePointAt(i) else -1
            val word = cp >= 0 && MovieTitles.isWordChar(cp)
            if (word && start < 0) start = i
            if (!word && start >= 0) {
                if (upper.substring(start, i) in markers) return true
                start = -1
            }
            i += if (cp >= 0) Character.charCount(cp) else 1
        }
        return false
    }
}
