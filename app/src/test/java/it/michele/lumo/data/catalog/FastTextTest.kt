package it.michele.lumo.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.Normalizer

/** Le versioni veloci di clean e SuperHighQuality devono dare gli stessi risultati di quelle a regex. */
class FastTextTest {
    private val brackets = Regex("\\([^)]*\\)|\\[[^\\]]*]")
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val qualityWords = setOf(
        "4k", "uhd", "2160p", "fhd", "1080p", "hd", "720p", "sd", "480p", "hevc", "h265", "x265",
        "hdr", "hdr10", "dv", "dolby", "vision", "multi", "ita", "eng", "sub", "subita", "atmos", "remux",
    )
    private val markers = setOf("4K", "UHD", "2160", "2160P", "RAW", "REMUX")

    private fun oldClean(name: String): String {
        var text = name.lowercase()
        if ('(' in text || '[' in text) text = text.replace(brackets, " ")
        text = text.substringAfter('|')
        return text.split(separators)
            .filter { it.isNotEmpty() && it !in qualityWords && it.toIntOrNull() !in 1900..2100 }
            .joinToString(" ")
    }

    private fun oldSuper(text: String) =
        Normalizer.normalize(text, Normalizer.Form.NFKC).uppercase().split(separators).any { it in markers }

    private val samples = listOf(
        "", " ", "Film", "IT| Il Padrino (1972) [ITA] FHD", "Avatar 2 - La via dell'acqua (2022) 4K", "A (B) C [D] E",
        "Aperta ( parentesi", "Chiusa ) soltanto", "[x] [y", "Città è bella — ñandú 日本語", "Ω-2: Ⅳ ½ ² film",
        "Movie 1999 2001 2100 1900 1899", "HDR10 | DV | Dolby Vision", "ᴿᴬᵂ edition", "REMUX 2160p x265", "Film 4K",
        "𝟒𝐊 fullwidth ＵＨＤ", "emoji 😀 test 👍 4k", "a|b|c (x)|d", "((nested)) [[brackets]]", "tab\tand\nnewline 720p",
        "Ñoño İstanbul ǅ", "x"
    )

    @Test fun cleanMatchesRegexVersion() {
        samples.forEach { assertEquals("clean(\"$it\")", oldClean(it), MovieTitles.clean(it)) }
    }

    @Test fun superHighMatchesRegexVersion() {
        samples.forEach { assertEquals("super(\"$it\")", oldSuper(it), SuperHighQuality.matches(it)) }
    }
}

class FastAdultTest {
    private val regex = Regex("xxx|adult|porn|18\\s*\\+|\\+\\s*18", RegexOption.IGNORE_CASE)
    private val samples = listOf(
        "", "Film", "XXX Movie", "Xxx", "Adults only", "ADULT", "Porn Star", "PORNO", "18+", "18 +", "+18", "+ 18", "18  +",
        "Film 18", "Film +", "2018+ nuovo", "Top 18+ Canali", "adul", "xx", "Capo+18anni", "pòrn", "Il 18 + 3",
    )

    @org.junit.Test fun adultMatchesRegexVersion() {
        samples.forEach { org.junit.Assert.assertEquals("adult(\"$it\")", regex.containsMatchIn(it), ADULT.containsMatchIn(it)) }
    }
}

class WordScanTest {
    private val words = listOf("4K", "UHD", "2160", "RAW", "REMUX")
    private val scan = WordScan(words)

    @org.junit.Test fun matchesContainsIgnoreCase() {
        listOf("", "x", "Film 4k", "UHD", "uhd", "Uhd!", "ra", "RAw", "film REMUX x", "21", "2160p", "xx4", "4", "K4", "remu", "ReMuX", "TRAW", "no marker")
            .forEach { text ->
                org.junit.Assert.assertEquals("scan(\"$text\")", words.any { text.contains(it, ignoreCase = true) }, scan.containsAny(text))
            }
    }
}
