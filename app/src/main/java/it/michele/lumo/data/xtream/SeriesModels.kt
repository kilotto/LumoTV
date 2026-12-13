package it.michele.lumo.data.xtream

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.InputStream

data class Series(
    override val id: Int,
    override val name: String,
    override val icon: String?,
    override val categoryId: String,
    override val rating: Double,
    /** Ultimo aggiornamento: cambia anche quando escono episodi nuovi. */
    override val added: Long,
    override val tmdbId: Int? = null,
    val plot: String? = null,
    val genre: String? = null,
    val releaseDate: String? = null,
) : Title

data class Episode(
    /** Finisce nell'indirizzo del video: solo lettere e cifre. */
    val id: String,
    val season: Int,
    val number: Int,
    val name: String,
    /** Estensione del file (mp4, mkv…). */
    val ext: String,
    val plot: String? = null,
    val image: String? = null,
    val durationSeconds: Long? = null,
)

data class SeriesInfo(
    val poster: String? = null,
    val backdrop: String? = null,
    val plot: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val genre: String? = null,
    val releaseDate: String? = null,
    val rating: Double? = null,
    /** Tutti, in ordine di stagione e numero. */
    val episodes: List<Episode> = emptyList(),
    /** Codice YouTube del trailer, se il fornitore lo manda. */
    val trailer: String? = null,
) {
    val seasons: List<Int> get() = episodes.map { it.season }.distinct()
}

object SeriesParser {
    fun series(stream: InputStream): List<Series> = jsonList(stream) { item ->
        val id = item.string("series_id")?.toIntOrNull() ?: return@jsonList null
        Series(
            id = id,
            name = with(VodParser) { item.string("name").withoutEmptyBrackets() } ?: "Serie $id",
            icon = with(VodParser) { item.string("cover").webAddress() },
            categoryId = item.string("category_id") ?: "0",
            rating = item.string("rating")?.toDoubleOrNull() ?: 0.0,
            added = item.string("last_modified")?.toLongOrNull() ?: 0,
            tmdbId = (item.string("tmdb") ?: item.string("tmdb_id"))?.toIntOrNull()?.takeIf { it > 0 },
            plot = item.string("plot"),
            genre = item.string("genre"),
            releaseDate = item.string("releaseDate") ?: item.string("release_date"),
        )
    }

    fun info(body: String): SeriesInfo {
        val root = try {
            Json.parseToJsonElement(body) as? JsonObject
        } catch (e: RuntimeException) {
            null
        } ?: throw XtreamError.InvalidResponse
        // Alcuni server mandano "info": [] quando non sanno nulla della serie.
        val info = root["info"] as? JsonObject ?: JsonObject(emptyMap())
        return with(VodParser) {
            SeriesInfo(
                poster = info.string("cover").webAddress(),
                backdrop = backdrop(info).webAddress(),
                plot = info.string("plot"),
                cast = info.string("cast") ?: info.string("actors"),
                director = info.string("director"),
                genre = info.string("genre"),
                releaseDate = info.string("releaseDate") ?: info.string("releasedate") ?: info.string("release_date"),
                rating = info.string("rating")?.toDoubleOrNull()?.takeIf { it > 0 },
                episodes = episodes(root["episodes"]),
                trailer = Trailer.youtubeId(info.string("youtube_trailer")),
            )
        }
    }

    /** Gli episodi arrivano per stagione: {"1": [...]} oppure [[...], [...]]. */
    private fun episodes(value: JsonElement?): List<Episode> {
        val groups: List<Pair<Int?, JsonElement>> = when (value) {
            is JsonObject -> value.entries.map { it.key.toIntOrNull() to it.value }
            is JsonArray -> value.map { null to it }
            else -> emptyList()
        }
        return groups
            .flatMap { (season, list) ->
                (list as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { item -> episode(item, season) } }
            }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.season }, { it.number }))
    }

    private fun episode(item: JsonObject, seasonOfGroup: Int?): Episode? {
        val id = item.string("id")?.takeIf { id -> id.all(Char::isLetterOrDigit) } ?: return null
        val info = item["info"] as? JsonObject ?: JsonObject(emptyMap())
        val number = item.string("episode_num")?.toIntOrNull() ?: 0
        return with(VodParser) {
            Episode(
                id = id,
                season = seasonOfGroup ?: item.string("season")?.toIntOrNull() ?: 1,
                number = number,
                name = item.string("title") ?: "Episodio $number",
                ext = extension(item.string("container_extension")) ?: "mp4",
                plot = info.string("plot"),
                image = info.string("movie_image").webAddress(),
                durationSeconds = info.string("duration_secs")?.toLongOrNull()?.takeIf { it > 0 }
                    ?: duration(info.string("duration")),
            )
        }
    }
}
