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

data class Category(val id: String, val name: String)

data class Channel(
    val id: Int,
    val number: Int,
    val name: String,
    val icon: String?,
    val categoryId: String,
    /** Giorni di Replay disponibili; 0 se il canale non ha l'archivio. */
    val archiveDays: Int = 0,
) {
    val hasArchive: Boolean get() = archiveDays > 0
}

/**
 * Legge gli elenchi un elemento alla volta (possono essere molto grandi).
 * Un elemento malformato viene saltato senza far fallire tutta la lista.
 */
object LiveParser {
    fun categories(stream: InputStream): List<Category> = list(stream) { item ->
        val id = item.string("category_id") ?: return@list null
        Category(id, item.string("category_name") ?: "Senza nome")
    }

    fun channels(stream: InputStream): List<Channel> = list(stream) { item ->
        val id = item.string("stream_id")?.toIntOrNull() ?: return@list null
        Channel(
            id = id,
            number = item.string("num")?.toIntOrNull() ?: 0,
            name = item.string("name") ?: "Canale $id",
            icon = item.string("stream_icon")?.takeIf { it.startsWith("http", ignoreCase = true) },
            categoryId = item.string("category_id") ?: "0",
            archiveDays = if (item.string("tv_archive") in setOf("1", "true")) {
                // Alcuni server segnano l'archivio senza dire di quanti giorni.
                item.string("tv_archive_duration")?.toIntOrNull()?.takeIf { it > 0 } ?: 1
            } else {
                0
            },
        )
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun <T : Any> list(stream: InputStream, map: (JsonObject) -> T?): List<T> = try {
        Json.decodeToSequence(stream, JsonElement.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)
            .mapNotNull { (it as? JsonObject)?.let(map) }
            .toList()
    } catch (e: IOException) {
        throw e // errore di rete, lo gestisce il client
    } catch (e: RuntimeException) {
        throw XtreamError.InvalidResponse
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }
}
