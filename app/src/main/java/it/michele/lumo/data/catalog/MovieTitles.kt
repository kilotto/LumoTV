package it.michele.lumo.data.catalog

/** Lettura dei titoli come li scrive il fornitore ("IT | Film (2021) 4K"). Come nella versione Apple. */
object MovieTitles {
    private val qualityWords = setOf(
        "4k", "uhd", "2160p", "fhd", "1080p", "hd", "720p", "sd", "480p", "hevc", "h265", "x265",
        "hdr", "hdr10", "dv", "dolby", "vision", "multi", "ita", "eng", "sub", "subita", "atmos", "remux",
    )
    private val noise = qualityWords + setOf("h264", "x264", "raw", "3d", "full", "2160")
    private val brackets = Regex("\\([^)]*\\)|\\[[^\\]]*]")
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val yearPattern = Regex("(19|20)\\d\\d")
    private val bracketedYear = Regex("[(\\[]\\s*((19|20)\\d\\d)\\s*[)\\]]")
    private val trailingYear = Regex("\\s[-–]\\s*((19|20)\\d\\d)\\s*$")

    private val emptyBrackets = Regex("\\(\\s*\\)|\\[\\s*]")

    /** Titolo per i confronti: minuscolo, senza qualità, lingua, parentesi, prefissi e anno. */
    fun clean(name: String): String {
        var text = name.lowercase()
        if ('(' in text || '[' in text) text = withoutBrackets(text)
        text = text.substringAfter('|')
        // Stesso risultato di split(separators), ma senza una regex per ogni titolo: con decine di migliaia
        // di titoli, su una Fire TV, era la parte più lenta della costruzione del catalogo.
        val result = StringBuilder(text.length)
        var start = -1
        var i = 0
        while (i <= text.length) {
            val cp = if (i < text.length) text.codePointAt(i) else -1
            val word = cp >= 0 && isWordChar(cp)
            if (word && start < 0) start = i
            if (!word && start >= 0) {
                val token = text.substring(start, i)
                if (token !in qualityWords && token.toIntOrNull() !in 1900..2100) {
                    if (result.isNotEmpty()) result.append(' ')
                    result.append(token)
                }
                start = -1
            }
            i += if (cp >= 0) Character.charCount(cp) else 1
        }
        return result.toString()
    }

    /** Come [separators], al contrario: lettera o numero Unicode (\p{L}, \p{N}). */
    internal fun isWordChar(codePoint: Int): Boolean = when (Character.getType(codePoint).toByte()) {
        Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER,
        Character.MODIFIER_LETTER, Character.OTHER_LETTER,
        Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER,
        -> true
        else -> false
    }

    /** Come replace(brackets, " "): toglie (…) e […] chiusi; una parentesi senza chiusura resta. */
    private fun withoutBrackets(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val close = when (c) {
                '(' -> ')'
                '[' -> ']'
                else -> null
            }
            val end = if (close != null) text.indexOf(close, i + 1) else -1
            if (end >= 0) {
                out.append(' ')
                i = end + 1
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    fun year(name: String): String? = yearPattern.find(name)?.value

    /** La parte prima dei due punti, senza numeri finali: serve a riconoscere i seguiti. */
    fun collection(name: String): String {
        var title = name.lowercase()
        for (separator in listOf(":", " - ", " – ")) title = title.substringBefore(separator)
        val words = clean(title).split(' ').toMutableList()
        val sequel = setOf("part", "parte", "chapter", "capitolo", "ii", "iii", "iv", "v", "vi")
        while (words.isNotEmpty() && (words.last().toIntOrNull() != null || words.last() in sequel)) {
            words.removeAt(words.lastIndex)
        }
        return words.joinToString(" ")
    }

    /** Titolo da mostrare nella scheda, con l'anno a parte. */
    fun split(raw: String): Pair<String, String?> {
        // Alcuni titoli hanno parentesi vuote al posto dell'anno.
        var text = raw.replace(emptyBrackets, " ")
        val match = bracketedYear.find(text) ?: trailingYear.find(text)
        if (match != null) text = text.removeRange(match.range)
        val words = text.split(' ').filter { it.isNotEmpty() }.toMutableList()
        while (words.isNotEmpty() && words.last().trim('[', ']', '(', ')', '|', '-', '–').lowercase() in noise) {
            words.removeAt(words.lastIndex)
        }
        val title = words.joinToString(" ").trim(' ', '-', '–', '|')
        return title.ifEmpty { raw } to match?.groupValues?.get(1)
    }

    /** Qualità dichiarata in un testo (titolo o categoria). */
    fun quality(text: String): String? {
        val words = text.lowercase().split(separators).toSet()
        return when {
            words.any { it in setOf("4k", "uhd", "2160p", "2160") } -> "4K"
            words.any { it in setOf("fhd", "1080p", "1080") } -> "FHD"
            words.any { it in setOf("hd", "720p") } -> "HD"
            words.any { it in setOf("sd", "480p", "576p") } -> "SD"
            else -> null
        }
    }

    /** Qualità dalla risoluzione vera del file. */
    fun quality(width: Int?, height: Int?): String? {
        val w = width ?: 0
        val h = height ?: 0
        return when {
            w <= 0 && h <= 0 -> null
            h >= 2000 || w >= 3500 -> "4K"
            h >= 1000 || w >= 1800 -> "FHD"
            h >= 700 || w >= 1200 -> "HD"
            else -> "SD"
        }
    }
}

/** I fornitori scrivono spesso "Serie - S01E03 - Titolo": nella lista basta il titolo dell'episodio. */
object EpisodeTitles {
    private val marker = Regex("\\b[sS]\\d{1,2}\\s*[xXeE.]?\\s*[eE]\\d{1,4}\\b")
    private val edges = charArrayOf(' ', '-', '–', '—', '|', ':', '.', '_')

    fun clean(raw: String, seriesName: String, number: Int): String {
        val match = marker.find(raw)
        val text = if (match != null) {
            raw.substring(match.range.last + 1)
        } else {
            val series = MovieTitles.split(seriesName).first
            if (raw.startsWith(series, ignoreCase = true)) raw.substring(series.length) else raw
        }
        // Restano a volte solo le sigle di qualità e lingua.
        val title = text.trim(*edges)
        return if (MovieTitles.clean(title).isEmpty()) "Episodio $number" else title
    }
}
