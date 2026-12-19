package it.michele.lumo.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleRowsTest {
    private fun card(key: String) = HomeCard(key = key, title = key, image = null, onClick = {}, options = emptyList())

    private fun row(id: String, vararg keys: String) = HomeRow(id, id, keys.map(::card))

    private fun keys(rows: List<HomeRow>) = rows.first().cards.map { it.key }

    @Test
    fun `recenti e poi i preferiti che mancano`() {
        val result = scheduleRows(
            listOf(row("continue", "m1"), row("recent", "c3", "c1"), row("channels", "c1", "c2"), row("new-movies", "m2")),
        )
        assertEquals(listOf("now", "continue", "new-movies"), result.map { it.id })
        assertEquals("Adesso in TV", result.first().title)
        assertEquals(listOf("c3", "c1", "c2"), keys(result))
    }

    @Test
    fun `senza recenti solo i preferiti`() {
        val result = scheduleRows(listOf(row("recent"), row("channels", "c1", "c2")))
        assertEquals(listOf("c1", "c2"), keys(result))
    }

    @Test
    fun `senza canali l'ordine resta`() {
        val result = scheduleRows(listOf(row("continue", "m1"), row("new-movies", "m2")))
        assertEquals(listOf("now", "continue", "new-movies"), result.map { it.id })
    }

    @Test
    fun `senza canali compare l'invito, ma non da solo`() {
        val result = scheduleRows(listOf(row("continue", "m1")))
        assertEquals(listOf("now", "continue"), result.map { it.id })
        assertEquals(NOW_HINT, result.first().hint)
        assertEquals(emptyList<HomeRow>(), scheduleRows(emptyList()))
    }
}
