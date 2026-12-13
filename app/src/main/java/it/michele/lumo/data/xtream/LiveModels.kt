package it.michele.lumo.data.xtream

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

object LiveParser {
    fun categories(stream: InputStream): List<Category> = jsonList(stream) { item ->
        val id = item.string("category_id") ?: return@jsonList null
        Category(id, item.string("category_name") ?: "Senza nome")
    }

    fun channels(stream: InputStream): List<Channel> = jsonList(stream) { item ->
        val id = item.string("stream_id")?.toIntOrNull() ?: return@jsonList null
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
}
