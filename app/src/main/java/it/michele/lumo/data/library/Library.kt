package it.michele.lumo.data.library

import it.michele.lumo.data.xtream.Programme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

enum class SavedKind(val code: String) { CHANNEL("c"), MOVIE("m"), SERIES("s") }

/** Un canale, un film o una serie messo da parte. */
data class Saved(val kind: SavedKind, val id: Int) {
    val key: String get() = kind.code + id

    companion object {
        fun of(key: String): Saved? {
            val kind = SavedKind.entries.firstOrNull { key.startsWith(it.code) } ?: return null
            return key.drop(kind.code.length).toIntOrNull()?.let { Saved(kind, it) }
        }
    }
}

/** Gli elenchi di titoli: i primi due si riempiono a mano, [WATCHED] anche guardando. */
enum class SavedList { FAVORITES, WATCHLIST, WATCHED }

/** Una voce di "Continua a guardare". Una sola per film, per serie e per programma. */
sealed interface Continuing {
    val key: String
    val positionMillis: Long
    val durationMillis: Long

    data class Film(val movieId: Int, override val positionMillis: Long, override val durationMillis: Long) : Continuing {
        override val key get() = "m$movieId"
    }

    /** L'episodio da cui ripartire: quello a metà, oppure il prossimo (posizione 0). */
    data class Show(
        val seriesId: Int,
        val episodeId: String,
        val season: Int,
        val number: Int,
        val name: String,
        override val positionMillis: Long,
        override val durationMillis: Long,
    ) : Continuing {
        override val key get() = "s$seriesId"
    }

    data class Replay(
        val channelId: Int,
        val programme: Programme,
        override val positionMillis: Long,
    ) : Continuing {
        override val durationMillis: Long get() = programme.durationSeconds * 1000
        override val key get() = "r$channelId:${programme.start}"
    }
}

/**
 * Ciò che l'utente ha messo da parte o sta guardando. Tutti gli elenchi vanno dal più recente.
 * Ogni modifica restituisce una copia.
 */
data class Library(
    val favorites: List<Saved> = emptyList(),
    val watchlist: List<Saved> = emptyList(),
    val recentChannels: List<Int> = emptyList(),
    val continuing: List<Continuing> = emptyList(),
    /** Film visti e serie completate. */
    val watched: List<Saved> = emptyList(),
    /** Film e serie suggeriti che non interessano. */
    val dismissed: List<Saved> = emptyList(),
) {
    /** Film da non suggerire: già scelti, già visti o scartati. */
    val notSuggested: Set<Int> get() = notSuggested(SavedKind.MOVIE)

    /** Lo stesso per un tipo: film o serie. */
    fun notSuggested(kind: SavedKind): Set<Int> = (favorites + watchlist + watched + dismissed)
        .filter { it.kind == kind }
        .mapTo(HashSet()) { it.id }

    fun dismiss(item: Saved): Library = if (item in dismissed) this else copy(dismissed = listOf(item) + dismissed)

    fun list(which: SavedList): List<Saved> = when (which) {
        SavedList.FAVORITES -> favorites
        SavedList.WATCHLIST -> watchlist
        SavedList.WATCHED -> watched
    }

    /** Numeri di un tipo in un elenco. */
    fun ids(which: SavedList, kind: SavedKind): List<Int> = list(which).filter { it.kind == kind }.map { it.id }

    fun toggleFavorite(item: Saved): Library =
        if (item in favorites) {
            copy(favorites = favorites - item)
        } else {
            // Se è piaciuto, non è più "da vedere".
            copy(favorites = listOf(item) + favorites, watchlist = watchlist - item)
        }

    fun toggleWatchlist(item: Saved): Library =
        copy(watchlist = if (item in watchlist) watchlist - item else listOf(item) + watchlist)

    /**
     * Mette [item] al posto di [target] nei preferiti: gli altri scorrono. Serve a riordinare a mano.
     */
    fun moveFavorite(item: Saved, target: Saved): Library {
        val from = favorites.indexOf(item)
        val to = favorites.indexOf(target)
        if (from < 0 || to < 0 || from == to) return this
        return copy(favorites = favorites.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Film segnato a mano, oppure serie completata. */
    fun setWatched(item: Saved, isWatched: Boolean): Library = when {
        !isWatched -> copy(watched = watched - item).without(item.key)
        else -> without(item.key).copy(
            watchlist = watchlist - item,
            // Già tra i visti: resta al suo posto.
            watched = if (item in watched) watched else listOf(item) + watched,
        )
    }

    /** Film e serie preferiti non ancora finiti passano da «Preferiti» a «Da vedere». */
    fun moveUnwatchedFavoritesToWatchlist(): Library {
        val moving = favorites.filter { it.kind != SavedKind.CHANNEL && it !in watched }
        if (moving.isEmpty()) return this
        return copy(favorites = favorites - moving.toSet(), watchlist = moving + (watchlist - moving.toSet()))
    }

    /** Quanti preferiti sposterebbe [moveUnwatchedFavoritesToWatchlist]. */
    val unwatchedFavorites: Int get() = favorites.count { it.kind != SavedKind.CHANNEL && it !in watched }

    /** Via recenti, «Continua a guardare» e visti: preferiti e «Da vedere» restano. */
    fun clearHistory(): Library = copy(recentChannels = emptyList(), continuing = emptyList(), watched = emptyList())

    fun channelWatched(channelId: Int): Library =
        copy(recentChannels = (listOf(channelId) + recentChannels).distinct().take(RECENT_CHANNELS))

    fun movieWatched(movieId: Int, positionMillis: Long, durationMillis: Long): Library {
        val progress = WatchProgress(positionMillis, durationMillis)
        return when {
            progress.finished -> Saved(SavedKind.MOVIE, movieId).let { movie ->
                without(movie.key).copy(watchlist = watchlist - movie, watched = listOf(movie) + (watched - movie))
            }
            progress.resumable -> first(Continuing.Film(movieId, positionMillis, durationMillis))
            else -> this
        }
    }

    /** [resume] è ciò che la scheda proporrebbe adesso; [duration] quella dell'episodio, se nota. */
    fun seriesWatched(seriesId: Int, resume: Resume?, duration: Long = 0): Library = when (resume?.kind) {
        Resume.Kind.CONTINUE, Resume.Kind.NEXT -> with(resume.episode) {
            first(Continuing.Show(seriesId, id, season, number, name, resume.startMillis, duration))
        }
        // Vista tutta.
        Resume.Kind.AGAIN -> without("s$seriesId").copy(watchlist = watchlist - Saved(SavedKind.SERIES, seriesId))
        Resume.Kind.START, null -> without("s$seriesId")
    }

    fun replayWatched(channelId: Int, programme: Programme, positionMillis: Long, finished: Boolean): Library {
        val entry = Continuing.Replay(channelId, programme, positionMillis)
        val progress = WatchProgress(positionMillis, entry.durationMillis)
        return when {
            finished || progress.finished -> without(entry.key)
            progress.resumable -> first(entry)
            else -> this
        }
    }

    fun without(key: String): Library = copy(continuing = continuing.filterNot { it.key == key })

    private fun first(entry: Continuing): Library =
        copy(continuing = (listOf(entry) + without(entry.key).continuing).take(CONTINUING))

    fun encode(): String = buildJsonObject {
        put("favorites", buildJsonArray { favorites.forEach { add(it.key) } })
        put("watchlist", buildJsonArray { watchlist.forEach { add(it.key) } })
        put("watched", buildJsonArray { watched.forEach { add(it.key) } })
        put("dismissed", buildJsonArray { dismissed.forEach { add(it.key) } })
        put("recent", buildJsonArray { recentChannels.forEach { add(it) } })
        put("continuing", buildJsonArray { continuing.forEach { add(encode(it)) } })
    }.toString()

    private fun encode(entry: Continuing): JsonObject = buildJsonObject {
        put("position", entry.positionMillis)
        put("duration", entry.durationMillis)
        when (entry) {
            is Continuing.Film -> put("movie", entry.movieId)
            is Continuing.Show -> {
                put("series", entry.seriesId)
                put("episode", entry.episodeId)
                put("season", entry.season)
                put("number", entry.number)
                put("name", entry.name)
            }
            is Continuing.Replay -> {
                put("channel", entry.channelId)
                put("start", entry.programme.start)
                put("stop", entry.programme.stop)
                put("title", entry.programme.title)
                put("description", entry.programme.description)
            }
        }
    }

    companion object {
        private const val RECENT_CHANNELS = 20
        private const val CONTINUING = 30

        /** Dati illeggibili = libreria vuota; le voci rovinate si saltano. */
        fun decode(text: String): Library {
            val root = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrNull() ?: return Library()
            fun texts(key: String) = (root[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            return Library(
                favorites = texts("favorites").mapNotNull(Saved::of),
                watchlist = texts("watchlist").mapNotNull(Saved::of),
                watched = texts("watched").mapNotNull(Saved::of),
                dismissed = texts("dismissed").mapNotNull(Saved::of),
                recentChannels = texts("recent").mapNotNull { it.toIntOrNull() },
                continuing = (root["continuing"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonObject)?.let(::entry) },
            )
        }

        private fun entry(item: JsonObject): Continuing? {
            fun text(key: String) = (item[key] as? JsonPrimitive)?.contentOrNull
            fun number(key: String) = text(key)?.toLongOrNull()
            val position = number("position") ?: return null
            val duration = number("duration") ?: 0
            number("movie")?.let { return Continuing.Film(it.toInt(), position, duration) }
            number("series")?.let {
                return Continuing.Show(
                    it.toInt(),
                    text("episode") ?: return null,
                    number("season")?.toInt() ?: 1,
                    number("number")?.toInt() ?: 0,
                    text("name").orEmpty(),
                    position,
                    duration,
                )
            }
            val channel = number("channel") ?: return null
            val programme = Programme(
                start = number("start") ?: return null,
                stop = number("stop") ?: return null,
                title = text("title").orEmpty(),
                description = text("description").orEmpty(),
            )
            return Continuing.Replay(channel.toInt(), programme, position)
        }
    }
}
