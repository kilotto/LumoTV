package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Channel

/** Nomi di categorie e titoli per adulti. */
internal object ADULT {
    private val words = WordScan(listOf("xxx", "adult", "porn"))
    private val regex = Regex("xxx|adult|porn|18\\s*\\+|\\+\\s*18", RegexOption.IGNORE_CASE)

    /**
     * Stesso risultato di `regex.containsMatchIn(text)`, ma la regex serve solo se c'è un indizio:
     * su decine di migliaia di titoli (Fire TV) la regex per ogni nome era un terzo della costruzione del catalogo.
     */
    fun containsMatchIn(text: CharSequence): Boolean {
        if (words.containsAny(text)) return true
        return '+' in text && regex.containsMatchIn(text)
    }
}

/**
 * Categorie e canali da mostrare. Le prime due sono sempre "Preferiti" e "Tutti i canali".
 * I canali in altissima qualità nascosti escono dagli elenchi ma restano raggiungibili per numero
 * ([channel]): i preferiti si vedono sempre.
 */
class LiveCatalog private constructor(
    val categories: List<Category>,
    private val all: List<Channel>,
    /** Quelli degli elenchi e della ricerca. */
    private val listed: List<Channel>,
    /** Canali nascosti dall'utente: restano nei preferiti, non in elenchi, guida e ricerca. */
    val hidden: List<Channel> = emptyList(),
    /** Categorie nascoste dall'utente (i loro canali restano nei preferiti). */
    val hiddenCategories: List<Category> = emptyList(),
) {
    private val byCategory = listed.groupBy { it.categoryId }

    fun channels(categoryId: String): List<Channel> =
        if (categoryId == ALL_ID) listed else byCategory[categoryId].orEmpty()

    private val byId by lazy { all.associateBy { it.id } }

    private val listedIds by lazy { listed.mapTo(HashSet()) { it.id } }

    fun isListed(id: Int): Boolean = id in listedIds

    /** null se il canale non c'è più o è per adulti. */
    fun channel(id: Int): Channel? = byId[id]

    val isEmpty: Boolean get() = all.isEmpty()

    companion object {
        const val ALL_ID = "lumo.all"
        const val FAVORITES_ID = "lumo.favorites"

        fun build(
            categories: List<Category>,
            channels: List<Channel>,
            hideAdult: Boolean = true,
            hideSuperHigh: Boolean = false,
            hiddenIds: Set<Int> = emptySet(),
            hiddenCategoryIds: Set<String> = emptySet(),
        ): LiveCatalog {
            val hidden = if (hideAdult) {
                categories.filter { ADULT.containsMatchIn(it.name) }.map { it.id }.toSet()
            } else {
                emptySet()
            }
            val visible = channels
                .filter { it.categoryId !in hidden && !(hideAdult && ADULT.containsMatchIn(it.name)) }
                // Lo stesso canale può comparire in più categorie con lo stesso numero.
                .distinctBy { it.id }
            val superHigh = if (hideSuperHigh) {
                categories.filter { SuperHighQuality.matches(it.name) }.map { it.id }.toSet()
            } else {
                emptySet()
            }
            val shown = if (hideSuperHigh) {
                visible.filter { it.categoryId !in superHigh && !SuperHighQuality.matches(it.name) }
            } else {
                visible
            }
            val listed = if (hiddenIds.isEmpty() && hiddenCategoryIds.isEmpty()) {
                shown
            } else {
                shown.filter { it.id !in hiddenIds && it.categoryId !in hiddenCategoryIds }
            }
            val used = listed.map { it.categoryId }.toSet()
            return LiveCatalog(
                categories = listOf(Category(FAVORITES_ID, "Preferiti"), Category(ALL_ID, "Tutti i canali")) +
                    categories.filter { it.id in used },
                all = visible,
                listed = listed,
                hiddenCategories = categories.filter { it.id in hiddenCategoryIds },
                hidden = if (hiddenIds.isEmpty()) emptyList() else visible.filter { it.id in hiddenIds },
            )
        }
    }
}
