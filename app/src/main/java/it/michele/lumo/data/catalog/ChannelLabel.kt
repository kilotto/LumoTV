package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Channel
import java.text.Normalizer

/**
 * Nome «pulito» di un canale e le sue etichette tecniche, ricavati dal nome del fornitore, come nella
 * versione Apple. Es. «IT | RAI 1 FHD» → nome «RAI 1», etichette [FHD].
 */
data class ChannelLabel(val name: String, val tags: List<String>) {
    /** «FHD · HEVC», oppure [fallback] se il nome non dice nulla sulla qualità. */
    fun tagsText(fallback: String): String = tags.joinToString(" · ").ifEmpty { fallback }

    /** Per ordinare da SD a 4K; senza etichette di qualità sta in mezzo. */
    val quality: Int get() = tags.maxOfOrNull { QUALITY_ORDER.indexOf(it) }?.takeIf { it >= 0 } ?: 1

    /** Canale spostato in avanti di qualche ora: non è un'altra qualità. */
    val isShifted: Boolean get() = tags.any { it.startsWith("+") }

    companion object {
        private val tagMap = mapOf(
            "RAW" to "RAW",
            "4K" to "4K", "UHD" to "4K", "2160P" to "4K",
            "FHD" to "FHD", "FULLHD" to "FHD", "1080P" to "FHD", "1080" to "FHD",
            "HD" to "HD", "720P" to "HD",
            "SD" to "SD", "480P" to "SD", "576P" to "SD",
            "HEVC" to "HEVC", "H265" to "HEVC", "H.265" to "HEVC", "X265" to "HEVC",
            "HDR" to "HDR", "50FPS" to "50fps",
        )
        private val QUALITY_ORDER = listOf("SD", "HD", "FHD", "HEVC", "4K", "RAW")
        private val prefix = Regex("^\\s*[\\[|]?\\s*[A-Za-z]{2,3}\\s*[\\]|:]\\s*")
        private val fullHd = Regex("\\bfull[\\s\\-_]?hd\\b", RegexOption.IGNORE_CASE)
        private val ultraHd = Regex("\\bultra[\\s\\-_]?hd\\b", RegexOption.IGNORE_CASE)
        private val shifted = Regex("^\\+[1-9]\\d?H?$")
        private const val EDGE = "|[]()-•·"

        fun parse(raw: String): ChannelLabel {
            var text = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            text = prefix.replace(text, "")
            text = fullHd.replace(text, "FHD")
            text = ultraHd.replace(text, "UHD")
            val tags = mutableListOf<String>()
            val words = mutableListOf<String>()
            for (word in text.split(' ').filter { it.isNotEmpty() }) {
                val key = word.uppercase().trim { it in EDGE }
                val tag = tagMap[key]
                when {
                    tag != null -> if (tag !in tags) tags += tag
                    shifted.matches(key) -> {
                        val shift = "+" + key.filter { it.isDigit() } + " h"
                        if (shift !in tags) tags.add(0, shift)
                    }
                    key.isNotEmpty() -> words += word
                }
            }
            val name = words.joinToString(" ").trim { it in " |-•·" }
            return ChannelLabel(name.ifEmpty { raw }, tags)
        }

        /** Le altre versioni dello stesso canale (HD, FHD, 4K…), riconosciute dal nome pulito; [channel] compreso. */
        fun variants(channel: Channel, among: List<Channel>): List<Channel> {
            val name = parse(channel.name).name
            // Il nome pulito è fatto di parole del nome originale: una sola, la più lunga, scarta quasi tutto a costo zero.
            val anchor = name.split(' ').maxByOrNull { it.length }.orEmpty()
            val found = among.filter {
                it.id == channel.id ||
                    (it.name.contains(anchor, ignoreCase = true) && parse(it.name).name.equals(name, ignoreCase = true))
            }
            return found
                .filter { it.id == channel.id || !parse(it.name).isShifted }
                .sortedWith(compareBy({ parse(it.name).quality }, { it.number }, { it.id }))
        }
    }
}
