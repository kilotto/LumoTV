package it.michele.lumo.data.catalog

import java.text.Normalizer

/** Canali, film e serie in altissima qualità (4K, UHD, RAW, REMUX), da nascondere se richiesto. Come nella versione Apple. */
object SuperHighQuality {
    private val markers = setOf("4K", "UHD", "2160", "2160P", "RAW", "REMUX")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    /** Riconosce i marcatori come parole intere, anche scritti in apice (es. "ᴿᴬᵂ"). */
    fun matches(text: String): Boolean =
        Normalizer.normalize(text, Normalizer.Form.NFKC).uppercase().split(separators).any { it in markers }
}
