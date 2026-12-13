package it.michele.lumo.player

import java.util.Locale

/** Nomi delle tracce audio e dei sottotitoli come si leggono nel pannello. */
object TrackLabels {
    fun label(language: String?, name: String?, channels: Int, forced: Boolean, number: Int): String {
        val code = language?.takeIf { it.isNotBlank() && it != "und" }
        val spoken = code?.let {
            Locale.forLanguageTag(it).getDisplayLanguage(Locale.ITALIAN)
                .replaceFirstChar { first -> first.uppercase() }
        }
        val title = name?.trim()?.takeIf { it.isNotEmpty() && !it.equals(spoken, ignoreCase = true) }
        val layout = when {
            channels >= 8 -> "7.1"
            channels >= 6 -> "5.1"
            channels == 2 -> "stereo"
            channels == 1 -> "mono"
            else -> null
        }
        return listOfNotNull(spoken ?: title ?: "Traccia $number", title?.takeIf { spoken != null }, layout,
            "forzati".takeIf { forced }).joinToString("  ·  ")
    }
}
