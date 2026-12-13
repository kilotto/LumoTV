package it.michele.lumo.ui.home

import it.michele.lumo.data.catalog.EpisodeTitles
import it.michele.lumo.data.catalog.LiveCatalog
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.library.Continuing
import it.michele.lumo.data.library.Library
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.ui.components.Option
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.ui.library.SavedActions

/** Un riquadro della Home. */
data class HomeCard(
    val key: String,
    val title: String,
    val image: String?,
    val onClick: () -> Unit,
    /** Voci del tasto Menu. */
    val options: List<Option>,
    val subtitle: String? = null,
    val rating: Double = 0.0,
    val quality: String? = null,
    val progress: WatchProgress? = null,
    val mark: SavedList? = null,
    /** L'immagine è un logo di canale. */
    val logo: Boolean = false,
)

/** [wide]: riquadri orizzontali, per i canali. */
data class HomeRow(val id: String, val title: String, val cards: List<HomeCard>, val wide: Boolean = false)

/** Cosa succede scegliendo un riquadro. */
interface HomeOpen {
    fun channel(channel: Channel, inFavorites: Boolean)
    fun replay(channel: Channel, programme: Programme, fromMillis: Long)
    fun movie(movie: Movie)
    fun resumeMovie(movie: Movie)
    fun series(series: Series)
    fun resumeSeries(series: Series, episodeId: String)
}

/**
 * Le righe della Home. Ciò che non è (ancora) nel catalogo non si mostra: titoli spariti dal server,
 * contenuti per adulti, Replay usciti dall'archivio. Le righe vuote non compaiono.
 */
fun homeRows(
    live: LiveCatalog?,
    movies: TitleCatalog<Movie>?,
    movieProgress: Map<Int, WatchProgress>,
    series: TitleCatalog<Series>?,
    actions: SavedActions,
    open: HomeOpen,
    remove: (key: String) -> Unit,
    /** Adesso, in secondi Unix. */
    now: Long,
): List<HomeRow> {
    val library = actions.library

    fun channelCard(channel: Channel, inFavorites: Boolean) = HomeCard(
        key = "c${channel.id}",
        title = channel.name,
        image = channel.icon,
        logo = true,
        onClick = { open.channel(channel, inFavorites) },
        options = actions.options(Saved(SavedKind.CHANNEL, channel.id), SavedList.FAVORITES.takeIf { inFavorites }),
    )

    /** Nelle righe dei preferiti il cuore su ogni locandina sarebbe ridondante. */
    fun mark(item: Saved, from: SavedList?) = actions.mark(item).takeIf { from != SavedList.FAVORITES }

    fun movieCard(movie: Movie, from: SavedList? = null, leaves: (Library) -> Boolean = { false }) = HomeCard(
        key = "m${movie.id}",
        title = movie.name,
        image = movie.icon,
        rating = movie.rating,
        quality = movies?.quality(movie),
        progress = movieProgress[movie.id],
        mark = mark(Saved(SavedKind.MOVIE, movie.id), from),
        onClick = { open.movie(movie) },
        options = actions.options(Saved(SavedKind.MOVIE, movie.id), from, leaves),
    )

    fun seriesCard(item: Series, from: SavedList? = null) = HomeCard(
        key = "s${item.id}",
        title = item.name,
        image = item.icon,
        rating = item.rating,
        quality = series?.quality(item),
        mark = mark(Saved(SavedKind.SERIES, item.id), from),
        onClick = { open.series(item) },
        options = actions.options(Saved(SavedKind.SERIES, item.id), from),
    )

    fun continueCard(entry: Continuing): HomeCard? {
        val progress = WatchProgress(entry.positionMillis, entry.durationMillis).takeIf { it.resumable }
        val drop = Option("Togli da Continua a guardare", removes = true) { remove(entry.key) }
        return when (entry) {
            is Continuing.Film -> movies?.title(entry.movieId)?.let { movie ->
                movieCard(movie).copy(
                    key = entry.key,
                    subtitle = "Film",
                    progress = progress,
                    onClick = { open.resumeMovie(movie) },
                    // Segnarlo come visto lo toglie da qui.
                    options = listOf(drop) + actions.options(Saved(SavedKind.MOVIE, movie.id)) { after ->
                        after.continuing.none { it.key == entry.key }
                    },
                )
            }
            is Continuing.Show -> series?.title(entry.seriesId)?.let { item ->
                val episode = "S${entry.season} E${entry.number}"
                seriesCard(item).copy(
                    key = entry.key,
                    title = MovieTitles.split(item.name).first,
                    subtitle = if (entry.positionMillis > 0) {
                        "$episode · ${EpisodeTitles.clean(entry.name, item.name, entry.number)}"
                    } else {
                        "Prossimo: $episode"
                    },
                    progress = progress,
                    onClick = { open.resumeSeries(item, entry.episodeId) },
                    options = listOf(drop) + actions.options(Saved(SavedKind.SERIES, item.id)),
                )
            }
            is Continuing.Replay -> {
                val channel = live?.channel(entry.channelId) ?: return null
                if (now - entry.programme.start > channel.archiveDays * SECONDS_PER_DAY) return null
                HomeCard(
                    key = entry.key,
                    title = entry.programme.title,
                    subtitle = "${clockTime(entry.programme.start)} · ${channel.name}",
                    image = channel.icon,
                    logo = true,
                    progress = progress,
                    onClick = { open.replay(channel, entry.programme, entry.positionMillis) },
                    options = listOf(drop),
                )
            }
        }
    }

    fun moviesIn(list: SavedList) = library.ids(list, SavedKind.MOVIE).mapNotNull { movies?.title(it) }
    fun seriesIn(list: SavedList) = library.ids(list, SavedKind.SERIES).mapNotNull { series?.title(it) }

    return listOf(
        HomeRow("continue", "Continua a guardare", library.continuing.mapNotNull(::continueCard)),
        HomeRow(
            "recent", "Canali recenti",
            library.recentChannels.mapNotNull { live?.channel(it) }.map { channelCard(it, false) },
            wide = true,
        ),
        HomeRow(
            "channels", "Canali preferiti",
            library.ids(SavedList.FAVORITES, SavedKind.CHANNEL).mapNotNull { live?.channel(it) }
                .map { channelCard(it, true) },
            wide = true,
        ),
        HomeRow(
            "new-movies", "Nuovi film",
            movies?.titlesIn(TitleCatalog.RECENT_ID).orEmpty().asSequence()
                .filter { movieProgress[it.id]?.finished != true }
                .take(NEW_LIMIT)
                .map { movie ->
                    // I film visti escono dalle novità.
                    movieCard(movie, leaves = { Saved(SavedKind.MOVIE, movie.id) in it.watched })
                }
                .toList(),
        ),
        HomeRow(
            "new-series", "Serie aggiornate",
            series?.titlesIn(TitleCatalog.RECENT_ID).orEmpty().take(NEW_LIMIT).map { seriesCard(it) },
        ),
        HomeRow("movies-watch", "Film da vedere", moviesIn(SavedList.WATCHLIST).map { movieCard(it, SavedList.WATCHLIST) }),
        HomeRow("series-watch", "Serie da vedere", seriesIn(SavedList.WATCHLIST).map { seriesCard(it, SavedList.WATCHLIST) }),
        HomeRow("movies-favorite", "Film preferiti", moviesIn(SavedList.FAVORITES).map { movieCard(it, SavedList.FAVORITES) }),
        HomeRow("series-favorite", "Serie preferite", seriesIn(SavedList.FAVORITES).map { seriesCard(it, SavedList.FAVORITES) }),
    ).filter { it.cards.isNotEmpty() }
}

private const val NEW_LIMIT = 20
private const val SECONDS_PER_DAY = 86_400L
