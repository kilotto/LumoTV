package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.LiveParser
import it.michele.lumo.data.xtream.XtreamError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class LiveCatalogTest {
    private val categories = LiveParser.categories(
        """[{"category_id":"1","category_name":"Notizie"},{"category_id":2,"category_name":"XXX Adulti"},
           {"category_id":"3","category_name":"Vuota"},"rotto"]""".byteInputStream(),
    )
    private val channels = LiveParser.channels(
        """[{"stream_id":"10","num":"1","name":"Uno","stream_icon":"http://img.example/a.png","category_id":"1"},
           {"stream_id":11,"num":2,"name":"Due","stream_icon":"","category_id":2},
           {"stream_id":12,"name":"Film 18+","category_id":"1"},
           {"name":"senza id"}, 5, null]""".byteInputStream(),
    )

    @Test fun nascondeAdultiECategorieVuote() {
        val catalog = LiveCatalog.build(categories, channels)
        assertEquals(listOf("Preferiti", "Tutti i canali", "Notizie"), catalog.categories.map { it.name })
        assertEquals(listOf(10), catalog.channels(LiveCatalog.ALL_ID).map { it.id })
        assertEquals(listOf(10), catalog.channels("1").map { it.id })
    }

    @Test fun senzaFiltroMostraTutto() =
        assertEquals(3, LiveCatalog.build(categories, channels, hideAdult = false).channels(LiveCatalog.ALL_ID).size)

    @Test fun altissimaQualitaFuoriDagliElenchiMaNonDaiPreferiti() {
        val categories = listOf(Category("1", "Sport"), Category("2", "Cinema 4K"))
        val channels = listOf(
            Channel(1, 1, "Uno HD", null, "1"),
            Channel(2, 2, "Uno RAW", null, "1"),
            Channel(3, 3, "Film", null, "2"),
        )
        val catalog = LiveCatalog.build(categories, channels, hideSuperHigh = true)
        assertEquals(listOf("Preferiti", "Tutti i canali", "Sport"), catalog.categories.map { it.name })
        assertEquals(listOf(1), catalog.channels(LiveCatalog.ALL_ID).map { it.id })
        assertFalse(catalog.isListed(2))
        // I preferiti si cercano per numero: restano.
        assertEquals("Uno RAW", catalog.channel(2)?.name)
        assertEquals(3, LiveCatalog.build(categories, channels).channels(LiveCatalog.ALL_ID).size)
    }

    @Test fun rifiutaUnaRispostaCheNonELista() {
        listOf("<html>", "{\"a\":1}", "[{").forEach {
            assertThrows(it, XtreamError.InvalidResponse::class.java) { LiveParser.channels(it.byteInputStream()) }
        }
    }
}
