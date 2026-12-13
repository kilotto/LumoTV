package it.michele.lumo.data.xtream

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object ServerAddress {
    /**
     * Porta l'indirizzo scritto dall'utente alla forma `http(s)://host[:porta][/percorso]`.
     * Senza schema usa HTTP. Accetta anche un link completo a player_api.php o get.php.
     * Restituisce null se non è un indirizzo valido.
     */
    fun normalize(raw: String): String? {
        var s = raw.trim()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        val scheme = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://").find(s)?.groupValues?.get(1)?.lowercase()
        s = when (scheme) {
            null -> "http://$s"
            "http", "https" -> scheme + s.substring(scheme.length)
            else -> return null
        }
        s = s.substringBefore('?').substringBefore('#')
        for (endpoint in listOf("/player_api.php", "/get.php", "/xmltv.php")) {
            val at = s.indexOf(endpoint, ignoreCase = true)
            if (at >= 0) s = s.substring(0, at)
        }
        s = s.trimEnd('/')
        val url = s.toHttpUrlOrNull() ?: return null
        // "utente@host" non è un indirizzo di server.
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        return s
    }
}
