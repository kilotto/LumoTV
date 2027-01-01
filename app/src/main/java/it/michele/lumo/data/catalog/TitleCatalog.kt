package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Title

/**
 * Categorie e titoli (film o serie) da mostrare. Le prime categorie sono gli aggiunti di recente, i
 * suggeriti (calcolati a parte, vedi Recommendations) e i più votati, poi Da vedere e Preferiti (vedi la libreria), i visti (o completate) e tutti.
 * I titoli in altissima qualità nascosti escono da categorie, ricerca, versioni e simili, ma restano
 * raggiungibili per numero ([title]): Preferiti e altri elenchi dell'utente si vedono sempre.
 * Costruirlo e cercare versioni e simili richiede tempo con cataloghi grandi: mai sul thread principale.
 */
class TitleCatalog<T : Title> private constructor(
    val categories: List<Category>,
    /** Dal più recente. */
    private val all: List<T>,
    /** Quelli da proporre. */
    private val listed: List<T>,
) {
    private val byId = all.associateBy { it.id }
    private val byCategory = listed.groupBy { it.categoryId }
    /**
     * Titolo per i confronti, calcolato solo per chi serve: pulirli tutti (decine di migliaia) era un terzo
     * della costruzione, e all'avvio servono solo i più recenti.
     */
    private val titles = java.util.concurrent.ConcurrentHashMap<Int, String>()
    private fun titleOf(item: T): String = titles.getOrPut(item.id) { MovieTitles.clean(item.name) }
    private val byTitle by lazy { listed.groupBy { titleOf(it) } }
    private val collections by lazy { all.associate { it.id to MovieTitles.collection(it.name) } }
    private val categoryNames = categories.associate { it.id to it.name }

    /** Una sola versione per titolo. */
    private val recent = listed.asSequence()
        .distinctBy { titleOf(it).ifEmpty { it.name } }
        .take(RECENT_LIMIT)
        .toList()

    /**
     * Voto da 7 in su, una sola versione per titolo. Il fornitore mette il voto vero solo su alcune versioni
     * dello stesso film e un riempitivo (10, o 0) sulle altre: contano i voti tra 0 e 10 esclusi, il più basso
     * del gruppo (stesso codice TMDB, o stesso titolo e anno) decide, e si mostra la versione migliore tra
     * quelle con un voto vero. Senza voti veri il titolo non entra. Dal voto più alto, a parità il più recente.
     */
    private val topRated by lazy {
        listed.filterNot { GERMAN_PREFIX.containsMatchIn(it.name) }
            .groupBy { it.tmdbId?.let { id -> "tmdb:$id" } ?: "${titleOf(it)}|${MovieTitles.year(it.name)}" }
            .values
            .mapNotNull { group ->
                val real = group.filter { it.rating > 0.0 && it.rating < FILLER_RATING }
                if (real.isEmpty() || real.minOf { it.rating } < TOP_RATED_MIN) return@mapNotNull null
                // maxByOrNull tiene il primo a parità, cioè il più recente.
                real.maxByOrNull { QUALITY_ORDER.indexOf(quality(it)) }
            }
            .distinctBy { titleOf(it).ifEmpty { it.name } }
            .sortedByDescending { it.rating }
    }

    fun titlesIn(categoryId: String): List<T> = when (categoryId) {
        RECENT_ID -> recent
        TOP_RATED_ID -> topRated
        ALL_ID -> listed
        else -> byCategory[categoryId].orEmpty()
    }

    fun title(id: Int): T? = byId[id]

    /** Prepara in anticipo ciò che altrimenti si calcola alla prima richiesta: da chiamare fuori dal thread principale. */
    fun warmUp() {
        topRated
        byTitle
    }

    val isEmpty: Boolean get() = all.isEmpty()

    fun categoryName(movie: T): String = categoryNames[movie.categoryId].orEmpty()

    /** Lo stesso titolo in altre qualità o categorie. */
    fun versions(movie: T): List<T> {
        val title = MovieTitles.clean(movie.name)
        if (title.length < 2) return emptyList()
        val year = MovieTitles.year(movie.name)
        return byTitle[title].orEmpty()
            .distinctBy { it.id }
            .filter { other ->
                when {
                    other.id == movie.id -> false
                    // Con il codice TMDB non ci sono dubbi.
                    movie.tmdbId != null && other.tmdbId != null -> movie.tmdbId == other.tmdbId
                    // Senza, gli anni devono coincidere (o mancare in entrambi).
                    else -> year == MovieTitles.year(other.name)
                }
            }
            .sortedByDescending { QUALITY_ORDER.indexOf(quality(it)) }
    }

    /** Qualità dal titolo o dal nome della categoria; null se non dichiarata. */
    fun quality(movie: T): String? =
        MovieTitles.quality(movie.name) ?: MovieTitles.quality(categoryName(movie))

    /** Prima i seguiti e la stessa saga, poi la stessa categoria, con i voti alti davanti. */
    fun similar(movie: T, isWatched: (Int) -> Boolean, limit: Int = 15, skip: (Int) -> Boolean = { false }): List<T> {
        val excluded = versions(movie).map { it.id }.toSet() + movie.id
        val saga = MovieTitles.collection(movie.name)
        val scored = listed.mapNotNull { other ->
            if (other.id in excluded || skip(other.id)) return@mapNotNull null
            var score = if (other.categoryId == movie.categoryId) 3.0 else 0.0
            if (saga.length >= 3) {
                val key = collections.getValue(other.id)
                if (key == saga || (key.length >= 3 && (key.startsWith("$saga ") || saga.startsWith("$key ")))) {
                    score += 10
                }
            }
            if (score == 0.0) return@mapNotNull null
            score += minOf(other.rating, 10.0) / 5
            if (isWatched(other.id)) score -= 2.5
            other to score
        }
        // [listed] è già dal più recente: a parità di punti resta quell'ordine.
        return scored.sortedByDescending { it.second }
            .asSequence()
            .map { it.first }
            .filter { titleOf(it) != byId[movie.id]?.let(::titleOf) }
            .filter { movie.tmdbId == null || it.tmdbId != movie.tmdbId }
            .distinctBy { titleOf(it) }
            // Lo stesso film con due titoli diversi (italiano e originale) ha lo stesso codice TMDB.
            .distinctBy { it.tmdbId ?: -it.id }
            .take(limit)
            .toList()
    }

    companion object {
        const val RECENT_ID = "lumo.recent"
        const val ALL_ID = "lumo.all"
        const val FAVORITES_ID = "lumo.favorites"
        const val WATCHLIST_ID = "lumo.watchlist"
        const val WATCHED_ID = "lumo.watched"
        const val TOP_RATED_ID = "lumo.toprated"
        const val SUGGESTED_ID = "lumo.suggested"
        private const val TOP_RATED_MIN = 7.0
        /** Prefisso del fornitore per i titoli tedeschi («DE | Titolo»): non interessano nei più votati. */
        private val GERMAN_PREFIX = Regex("^\\s*DE\\s*[|:\\-–]", RegexOption.IGNORE_CASE)
        /** Il 10 del fornitore, quando non conosce il voto, non è un voto. */
        private const val FILLER_RATING = 10.0
        private const val RECENT_LIMIT = 300
        private val QUALITY_ORDER = listOf(null, "SD", "HD", "FHD", "4K")

        fun <T : Title> build(
            categories: List<Category>,
            titles: List<T>,
            recentName: String,
            allName: String,
            watchedName: String = "Visti",
            hideAdult: Boolean = true,
            hideSuperHigh: Boolean = false,
            topRatedName: String = "I più votati",
        ): TitleCatalog<T> {
            val hidden = if (hideAdult) {
                categories.filter { ADULT.containsMatchIn(it.name) }.map { it.id }.toSet()
            } else {
                emptySet()
            }
            val visible = titles
                .filter { it.categoryId !in hidden && !(hideAdult && ADULT.containsMatchIn(it.name)) }
                // Lo stesso film può comparire in più categorie con lo stesso numero.
                .distinctBy { it.id }
                .sortedByDescending { it.added }
            val superHigh = if (hideSuperHigh) {
                categories.filter { SuperHighQuality.matches(it.name) }.map { it.id }.toSet()
            } else {
                emptySet()
            }
            val listed = if (hideSuperHigh) {
                visible.filter { it.categoryId !in superHigh && !SuperHighQuality.matches(it.name) }
            } else {
                visible
            }
            val used = listed.map { it.categoryId }.toSet()
            return TitleCatalog(
                categories = listOf(
                    Category(RECENT_ID, recentName),
                    Category(SUGGESTED_ID, "Suggeriti per te"),
                    Category(TOP_RATED_ID, topRatedName),
                    Category(WATCHLIST_ID, "Da vedere"),
                    Category(FAVORITES_ID, "Preferiti"),
                    Category(WATCHED_ID, watchedName),
                    Category(ALL_ID, allName),
                ) +
                    categories.filter { it.id in used },
                all = visible,
                listed = listed,
            )
        }
    }
}
