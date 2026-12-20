package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Channel
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelLabelTest {
    private fun channel(id: Int, name: String, number: Int = id, category: String = "1") =
        Channel(id, number, name, null, category)

    @Test
    fun `nome pulito ed etichette`() {
        assertEquals(ChannelLabel("RAI 1", listOf("FHD")), ChannelLabel.parse("IT | RAI 1 FHD"))
        assertEquals(ChannelLabel("Sky Uno", listOf("FHD")), ChannelLabel.parse("Sky Uno Full HD"))
        assertEquals(ChannelLabel("Sky Uno", listOf("HEVC")), ChannelLabel.parse("Sky Uno HEVC"))
        assertEquals(ChannelLabel("Canale 5", emptyList()), ChannelLabel.parse("Canale 5"))
    }

    @Test
    fun `solo etichette lascia il nome originale`() {
        assertEquals("HD", ChannelLabel.parse("HD").name)
    }

    @Test
    fun `le versioni dello stesso canale da SD a FHD, senza i canali spostati`() {
        val all = listOf(
            channel(3, "Sky Uno SD", 30), channel(1, "Sky Uno HD", 10), channel(2, "Sky Uno FHD", 20),
            channel(4, "Sky Due HD", 40), channel(5, "Sky Uno +2 HD", 50),
        )
        assertEquals(listOf(3, 1, 2), ChannelLabel.variants(all[1], all).map { it.id })
    }

    @Test
    fun `canali nascosti escono dagli elenchi ma restano raggiungibili`() {
        val channels = listOf(channel(1, "Uno"), channel(2, "Due"))
        val catalog = LiveCatalog.build(listOf(Category("1", "Generali")), channels, hiddenIds = setOf(2))
        assertEquals(listOf(1), catalog.channels(LiveCatalog.ALL_ID).map { it.id })
        assertEquals(listOf(2), catalog.hidden.map { it.id })
        assertEquals("Due", catalog.channel(2)?.name)
    }

    @Test
    fun `adulti nascosti o visibili`() {
        val channels = listOf(channel(1, "Uno"), channel(2, "Notte XXX"))
        val categories = listOf(Category("1", "Generali"))
        assertEquals(1, LiveCatalog.build(categories, channels).channels(LiveCatalog.ALL_ID).size)
        assertEquals(2, LiveCatalog.build(categories, channels, hideAdult = false).channels(LiveCatalog.ALL_ID).size)
    }

    @Test
    fun `categorie nascoste escono dagli elenchi ma i canali restano raggiungibili`() {
        val channels = listOf(channel(1, "Uno", 1, "1"), channel(2, "Due", 2, "2"))
        val categories = listOf(Category("1", "Generali"), Category("2", "Sport"))
        val catalog = LiveCatalog.build(categories, channels, hiddenCategoryIds = setOf("2"))
        assertEquals(listOf(1), catalog.channels(LiveCatalog.ALL_ID).map { it.id })
        assertEquals(listOf("Sport"), catalog.hiddenCategories.map { it.name })
        assertEquals(listOf("Generali"), catalog.categories.drop(2).map { it.name })
        assertEquals("Due", catalog.channel(2)?.name)
    }
}
