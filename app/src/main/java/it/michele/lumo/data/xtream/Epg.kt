package it.michele.lumo.data.xtream

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okio.ByteString.Companion.decodeBase64

/** Un programma della guida TV. [start] e [stop] sono in secondi Unix. */
data class Programme(val start: Long, val stop: Long, val title: String, val description: String) {
    fun isNow(now: Long): Boolean = now in start until stop
    val durationSeconds: Long get() = stop - start
}

object EpgParser {
    /** Legge `epg_listings`; i programmi senza orari validi vengono saltati. */
    fun parse(body: String): List<Programme> {
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull()
            ?: throw XtreamError.InvalidResponse
        // Senza guida alcuni server rispondono con un elenco vuoto invece dell'oggetto.
        if (root is JsonArray && root.isEmpty()) return emptyList()
        val listings = (root as? JsonObject)?.get("epg_listings") as? JsonArray
            ?: throw XtreamError.InvalidResponse
        return listings.mapNotNull { (it as? JsonObject)?.let(::programme) }
            .sortedBy { it.start }
            .distinctBy { it.start }
            .fold(mutableListOf(), ::merge)
    }

    /**
     * Alcune guide ripetono lo stesso programma con orari sfalsati di pochi minuti: le due righe
     * diventano una, dal primo inizio all'ultima fine.
     */
    private fun merge(kept: MutableList<Programme>, next: Programme): MutableList<Programme> {
        val last = kept.lastOrNull()
        if (last != null && next.start < last.stop && next.title.equals(last.title, ignoreCase = true)) {
            kept[kept.lastIndex] = last.copy(stop = maxOf(last.stop, next.stop))
        } else {
            kept.add(next)
        }
        return kept
    }

    private fun programme(item: JsonObject): Programme? {
        val start = item.string("start_timestamp")?.toLongOrNull() ?: return null
        val stop = item.string("stop_timestamp")?.toLongOrNull() ?: return null
        if (start <= 0 || stop <= start) return null
        return Programme(
            start = start,
            stop = stop,
            title = item.string("title")?.let(::text)?.ifEmpty { null } ?: "Senza titolo",
            description = item.string("description")?.let(::text).orEmpty(),
        )
    }

    /** I testi arrivano in base64; se non lo sono si tengono come sono. */
    private fun text(raw: String): String {
        val decoded = raw.decodeBase64()?.utf8()
        return (if (decoded == null || '\uFFFD' in decoded) raw else decoded).trim()
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }
}
