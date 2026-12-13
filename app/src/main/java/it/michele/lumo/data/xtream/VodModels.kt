package it.michele.lumo.data.xtream

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.InputStream

/** Ciò che film e serie hanno in comune: locandina, categoria, voto. */
interface Title {
    val id: Int
    val name: String
    val icon: String?
    val categoryId: String
    /** Da 0 a 10; 0 se il server non lo dice. */
    val rating: Double
    /** Quando è stato aggiunto (le serie: aggiornato), in secondi Unix. */
    val added: Long
    val tmdbId: Int?
}

data class Movie(
    override val id: Int,
    override val name: String,
    override val icon: String?,
    override val categoryId: String,
    override val rating: Double,
    /** Estensione del file (mp4, mkv…). */
    val ext: String,
    override val added: Long,
    override val tmdbId: Int? = null,
) : Title

data class MovieInfo(
    val poster: String? = null,
    val backdrop: String? = null,
    val plot: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val genre: String? = null,
    val releaseDate: String? = null,
    val durationSeconds: Long? = null,
    val rating: Double? = null,
    val ext: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    /** Codice YouTube del trailer, se il fornitore lo manda. */
    val trailer: String? = null,
)

object VodParser {
    fun movies(stream: InputStream): List<Movie> = jsonList(stream) { item ->
        val id = item.string("stream_id")?.toIntOrNull() ?: return@jsonList null
        Movie(
            id = id,
            name = item.string("name").withoutEmptyBrackets() ?: "Film $id",
            icon = item.string("stream_icon").webAddress(),
            categoryId = item.string("category_id") ?: "0",
            rating = item.string("rating")?.toDoubleOrNull() ?: 0.0,
            ext = extension(item.string("container_extension")) ?: "mp4",
            added = item.string("added")?.toLongOrNull() ?: 0,
            tmdbId = (item.string("tmdb") ?: item.string("tmdb_id"))?.toIntOrNull()?.takeIf { it > 0 },
        )
    }

    fun info(body: String): MovieInfo {
        val root = try {
            Json.parseToJsonElement(body) as? JsonObject
        } catch (e: RuntimeException) {
            null
        } ?: throw XtreamError.InvalidResponse
        // Alcuni server mandano "info": [] quando non sanno nulla del film.
        val info = root["info"] as? JsonObject ?: JsonObject(emptyMap())
        val file = root["movie_data"] as? JsonObject
        val video = info["video"] as? JsonObject
        return MovieInfo(
            poster = (info.string("movie_image") ?: info.string("cover_big")).webAddress(),
            backdrop = backdrop(info).webAddress(),
            plot = info.string("plot") ?: info.string("description"),
            cast = info.string("cast") ?: info.string("actors"),
            director = info.string("director"),
            genre = info.string("genre"),
            releaseDate = info.string("releasedate") ?: info.string("release_date"),
            durationSeconds = info.string("duration_secs")?.toLongOrNull()?.takeIf { it > 0 }
                ?: duration(info.string("duration")),
            rating = info.string("rating")?.toDoubleOrNull()?.takeIf { it > 0 },
            ext = extension(file?.string("container_extension")),
            width = video?.string("width")?.toIntOrNull(),
            height = video?.string("height")?.toIntOrNull(),
            trailer = Trailer.youtubeId(info.string("youtube_trailer")),
        )
    }

    /** "01:58:20", "01:58" o "118 min" in secondi. */
    fun duration(raw: String?): Long? {
        val text = raw?.trim().orEmpty()
        val parts = text.split(":").map { it.toLongOrNull() }
        val seconds = when {
            parts.size == 3 && parts.all { it != null } -> parts[0]!! * 3600 + parts[1]!! * 60 + parts[2]!!
            parts.size == 2 && parts.all { it != null } -> parts[0]!! * 3600 + parts[1]!! * 60
            else -> (text.takeWhile { it.isDigit() }.toLongOrNull() ?: 0) * 60
        }
        return seconds.takeIf { it > 0 }
    }

    internal fun backdrop(info: JsonObject): String? = when (val value = info["backdrop_path"]) {
        is JsonArray -> (value.firstOrNull() as? JsonPrimitive)?.contentOrNull
        is JsonPrimitive -> value.contentOrNull
        else -> null
    }

    /** L'estensione finisce nell'indirizzo del film: solo lettere e cifre. */
    internal fun extension(raw: String?): String? =
        raw?.lowercase()?.takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }

    private val emptyBrackets = Regex("\\s*(\\(\\s*\\)|\\[\\s*])")

    /** Alcuni nomi hanno parentesi vuote al posto dell'anno: "Titolo ()". Null se non resta nulla. */
    internal fun String?.withoutEmptyBrackets(): String? =
        this?.replace(emptyBrackets, "")?.trim()?.ifEmpty { null }

    internal fun String?.webAddress(): String? = this?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
}
