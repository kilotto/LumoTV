package it.michele.lumo.data.xtream

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleNameTest {
    @Test
    fun `le parentesi vuote spariscono, il resto resta`() {
        val body = """[
            {"stream_id": 1, "name": "Titolo Inventato ()"},
            {"stream_id": 2, "name": "Titolo [ ] Due (2020) FHD"},
            {"stream_id": 3, "name": "()"}
        ]"""
        val names = VodParser.movies(body.byteInputStream()).map { it.name }
        assertEquals(listOf("Titolo Inventato", "Titolo Due (2020) FHD", "Film 3"), names)
    }
}
