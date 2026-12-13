package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Channel

/** Nomi di categorie e titoli per adulti. */
internal val ADULT = Regex("xxx|adult|porn|18\\s*\\+|\\+\\s*18", RegexOption.IGNORE_CASE)

/** Categorie e canali da mostrare. Le prime due sono sempre "Preferiti" e "Tutti i canali". */
class LiveCatalog private constructor(
    val categories: List<Category>,
    private val all: List<Channel>,
) {
    private val byCategory = all.groupBy { it.categoryId }

    fun channels(categoryId: String): List<Channel> =
        if (categoryId == ALL_ID) all else byCategory[categoryId].orEmpty()

    private val byId by lazy { all.associateBy { it.id } }

    /** null se il canale non c'è più o è nascosto. */
    fun channel(id: Int): Channel? = byId[id]

    val isEmpty: Boolean get() = all.isEmpty()

    companion object {
        const val ALL_ID = "lumo.all"
        const val FAVORITES_ID = "lumo.favorites"

        fun build(categories: List<Category>, channels: List<Channel>, hideAdult: Boolean = true): LiveCatalog {
            val hidden = if (hideAdult) {
                categories.filter { ADULT.containsMatchIn(it.name) }.map { it.id }.toSet()
            } else {
                emptySet()
            }
            val visible = channels
                .filter { it.categoryId !in hidden && !(hideAdult && ADULT.containsMatchIn(it.name)) }
                // Lo stesso canale può comparire in più categorie con lo stesso numero.
                .distinctBy { it.id }
            val used = visible.map { it.categoryId }.toSet()
            return LiveCatalog(
                categories = listOf(Category(FAVORITES_ID, "Preferiti"), Category(ALL_ID, "Tutti i canali")) +
                    categories.filter { it.id in used },
                all = visible,
            )
        }
    }
}
