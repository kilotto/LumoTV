package it.michele.lumo.data.xtream

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeToSequence
import java.io.IOException
import java.io.InputStream

/**
 * Legge gli elenchi un elemento alla volta (possono essere molto grandi).
 * Un elemento malformato viene saltato senza far fallire tutta la lista.
 */
@OptIn(ExperimentalSerializationApi::class)
internal fun <T : Any> jsonList(stream: InputStream, map: (JsonObject) -> T?): List<T> = try {
    Json.decodeToSequence(stream, JsonElement.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)
        .mapNotNull { (it as? JsonObject)?.let(map) }
        .toList()
} catch (e: IOException) {
    throw e // errore di rete, lo gestisce il client
} catch (e: RuntimeException) {
    throw XtreamError.InvalidResponse
}

/** Numeri e testi arrivano mescolati: qui sono sempre testo, null se vuoto. */
internal fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }
