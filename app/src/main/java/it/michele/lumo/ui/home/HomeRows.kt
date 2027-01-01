package it.michele.lumo.ui.home

import it.michele.lumo.data.catalog.EpisodeTitles
import it.michele.lumo.data.catalog.LiveCatalog
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.catalog.Newness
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
    /** Il canale, film o serie del riquadro, per chiederne guida o immagine. */
    val source: Saved? = null,
    /** Film aggiunto da pochi giorni: linguetta «NUOVO». */
    val isNew: Boolean = false,
)

/** [wide]: riquadri orizzontali, per i canali. */
data class HomeRow(
    val id: String,
    val title: String,
    val cards: List<HomeCard>,
    val wide: Boolean = false,
    /** Riga senza riquadri: al loro posto un invito, non selezionabile. */
    val hint: String? = null,
)

/** Cosa succede scegliendo un riquadro. */
interface HomeOpen {
    fun channel(channel: Channel, inFavorites: Boolean)
    fun replay(channel: Channel, programme: Programme, fromMillis: Long)
    fun movie(movie: Movie)
    fun resumeMovie(movie: Movie, fromStart: Boolean = false)
    fun series(series: Series)
    fun resumeSeries(series: Series, episodeId: String, fromStart: Boolean = false)
    /** La scheda della serie, con il focus su quell'episodio. */
    fun seriesEpisode(series: Series, episodeId: String)
}

/** I riquadri di canali, film e serie: gli stessi nella Home e nella Ricerca. */
class HomeCards(
    private val movies: TitleCatalog<Movie>?,
    private val movieProgress: Map<Int, WatchProgress>,
    private val series: TitleCatalog<Series>?,
    private val actions: SavedActions,
    private val open: HomeOpen,
    /** Da quando un film è «nuovo» (secondi Unix). */
    private val newSince: Long = Long.MAX_VALUE,
) {
    fun channel(channel: Channel, inFavorites: Boolean) = HomeCard(
        key = "c${channel.id}",
        title = channel.name,
        image = channel.icon,
        logo = true,
        source = Saved(SavedKind.CHANNEL, channel.id),
        onClick = { open.channel(channel, inFavorites) },
        options = actions.options(Saved(SavedKind.CHANNEL, channel.id), SavedList.FAVORITES.takeIf { inFavorites }),
    )

    /** Nelle righe dei preferiti il cuore su ogni locandina sarebbe ridondante. */
    private fun mark(item: Saved, from: SavedList?) = actions.mark(item).takeIf { from != SavedList.FAVORITES }

    fun movie(
        movie: Movie,
        from: SavedList? = null,
        leaves: (Library) -> Boolean = { false },
    ) = HomeCard(
        key = "m${movie.id}",
        title = movie.name,
        image = movie.icon,
        source = Saved(SavedKind.MOVIE, movie.id),
        rating = movie.rating,
        quality = movies?.quality(movie),
        isNew = Newness.isNew(movie, newSince),
        progress = movieProgress[movie.id],
        mark = mark(Saved(SavedKind.MOVIE, movie.id), from),
        onClick = { open.movie(movie) },
        options = actions.options(Saved(SavedKind.MOVIE, movie.id), from, leaves),
    )

    fun series(item: Series, from: SavedList? = null) = HomeCard(
        key = "s${item.id}",
        title = item.name,
        image = item.icon,
        source = Saved(SavedKind.SERIES, item.id),
        rating = item.rating,
        quality = series?.quality(item),
        mark = mark(Saved(SavedKind.SERIES, item.id), from),
        onClick = { open.series(item) },
        options = actions.options(Saved(SavedKind.SERIES, item.id), from),
    )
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
    /** Rimuove da Continua a guardare e azzera il punto raggiunto. */
    remove: (Continuing) -> Unit,
    /** Film di "Suggeriti per te". */
    suggested: List<Int>,
    dismiss: (movieId: Int) -> Unit,
    /** Adesso, in secondi Unix. */
    now: Long,
    newSince: Long,
): List<HomeRow> {
    val library = actions.library

    val cards = HomeCards(movies, movieProgress, series, actions, open, newSince)

    fun continueCard(entry: Continuing): HomeCard? {
        val progress = WatchProgress(entry.positionMillis, entry.durationMillis).takeIf { it.resumable }
        val drop = Option("Rimuovi da Continua a guardare", removes = true) { remove(entry) }
        // Solo se c'è un punto da cui riprendere: altrimenti OK parte già dall'inizio.
        fun playOptions(resume: () -> Unit, restart: () -> Unit) = if (progress == null) {
            emptyList()
        } else {
            listOf(Option("Riproduci dall'ultimo punto", action = resume), Option("Riproduci dall'inizio", action = restart))
        }
        return when (entry) {
            is Continuing.Film -> movies?.title(entry.movieId)?.let { movie ->
                cards.movie(movie).copy(
                    key = entry.key,
                    subtitle = listOfNotNull("Film", MovieTitles.split(movie.name).second).joinToString(" · "),
                    progress = progress,
                    onClick = { open.resumeMovie(movie) },
                    // Segnarlo come visto lo toglie da qui.
                    options = playOptions({ open.resumeMovie(movie) }, { open.resumeMovie(movie, fromStart = true) }) + drop +
                        actions.options(Saved(SavedKind.MOVIE, movie.id)) { after ->
                            after.continuing.none { it.key == entry.key }
                        },
                )
            }
            is Continuing.Show -> series?.title(entry.seriesId)?.let { item ->
                val episode = "S${entry.season} E${entry.number}"
                cards.series(item).copy(
                    key = entry.key,
                    title = MovieTitles.split(item.name).first,
                    subtitle = if (entry.positionMillis > 0) {
                        "$episode · ${EpisodeTitles.clean(entry.name, item.name, entry.number)}"
                    } else {
                        "Prossimo: $episode"
                    },
                    progress = progress,
                    onClick = { open.resumeSeries(item, entry.episodeId) },
                    options = playOptions(
                        { open.resumeSeries(item, entry.episodeId) },
                        { open.resumeSeries(item, entry.episodeId, fromStart = true) },
                    ) + listOf(
                        Option("Vai alla scheda della serie") { open.seriesEpisode(item, entry.episodeId) },
                        drop,
                    ) + actions.options(Saved(SavedKind.SERIES, item.id)),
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
                    options = playOptions(
                        { open.replay(channel, entry.programme, entry.positionMillis) },
                        { open.replay(channel, entry.programme, 0) },
                    ) + drop,
                )
            }
        }
    }

    fun moviesIn(list: SavedList) = library.ids(list, SavedKind.MOVIE).mapNotNull { movies?.title(it) }
    fun seriesIn(list: SavedList) = library.ids(list, SavedKind.SERIES).mapNotNull { series?.title(it) }

    val notSuggested = library.notSuggested
    fun suggestedCard(movie: Movie): HomeCard {
        // Sceglierlo, segnarlo o scartarlo lo toglie dalla riga.
        val card = cards.movie(movie, leaves = { movie.id in it.notSuggested })
        return card.copy(options = card.options + Option("Non mi interessa", removes = true) { dismiss(movie.id) })
    }

    return listOf(
        HomeRow("continue", "Continua a guardare", library.continuing.mapNotNull(::continueCard)),
        HomeRow(
            "channels", "Canali preferiti",
            library.ids(SavedList.FAVORITES, SavedKind.CHANNEL).mapNotNull { live?.channel(it) }
                .map { cards.channel(it, true) },
            wide = true,
        ),
        HomeRow(
            "new-movies", "Nuovi film",
            movies?.titlesIn(TitleCatalog.RECENT_ID).orEmpty().asSequence()
                .filter { movieProgress[it.id]?.finished != true }
                .take(NEW_LIMIT)
                .map { movie ->
                    // I film visti escono dalle novità.
                    cards.movie(
                        movie,
                        leaves = { Saved(SavedKind.MOVIE, movie.id) in it.watched }
                    )
                }
                .toList(),
        ),
        HomeRow(
            "new-series", "Serie aggiornate",
            series?.titlesIn(TitleCatalog.RECENT_ID).orEmpty().take(NEW_LIMIT).map { cards.series(it) },
        ),
        HomeRow(
            "suggested", "Suggeriti per te",
            suggested.filter { it !in notSuggested }.mapNotNull { movies?.title(it) }.map(::suggestedCard),
        ),
        HomeRow("movies-watch", "Film da vedere", moviesIn(SavedList.WATCHLIST).map { cards.movie(it, SavedList.WATCHLIST) }),
        HomeRow("series-watch", "Serie da vedere", seriesIn(SavedList.WATCHLIST).map { cards.series(it, SavedList.WATCHLIST) }),
        // Film e Serie preferiti non stanno in Home: si trovano nelle rispettive sezioni e alimentano i Suggeriti.
    ).filter { it.cards.isNotEmpty() }
}

/**
 * L'ordine della Home: in alto «Adesso in TV», con i canali preferiti nell'ordine salvato;
 * poi Continua a guardare e il resto.
 */
fun scheduleRows(rows: List<HomeRow>): List<HomeRow> {
    // «Adesso in TV» ha solo i preferiti, nell'ordine in cui sono salvati (quello della lista TV).
    val channels = listOf("channels")
    val cards = rows.firstOrNull { it.id == "channels" }?.cards.orEmpty()
    // Un nome di riga fisso: il riquadro si ritrova anche quando nasce il primo preferito.
    val rest = rows.filter { it.id !in channels }
    // Senza canali la riga resta, con l'invito: così si capisce da dove nasce. Non da sola, durante i caricamenti.
    val now = when {
        cards.isNotEmpty() -> HomeRow("now", "Adesso in TV", cards, wide = true)
        rest.isNotEmpty() -> HomeRow("now", "Adesso in TV", emptyList(), wide = true, hint = NOW_HINT)
        else -> null
    }
    return listOfNotNull(now) + rest
}

const val NOW_HINT = "Aggiungi canali ai preferiti per vederli qui"

private const val NEW_LIMIT = 20
private const val SECONDS_PER_DAY = 86_400L
