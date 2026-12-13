package it.michele.lumo.data.xtream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrailerTest {
    @Test
    fun `codice da solo o dentro un indirizzo`() {
        val id = "abcDEF_12-3"
        listOf(
            id,
            " $id ",
            "https://www.youtube.com/watch?v=$id",
            "https://www.youtube.com/watch?feature=x&v=$id&t=2",
            "https://youtu.be/$id?si=x",
            "https://www.youtube.com/embed/$id",
        ).forEach { assertEquals(it, id, Trailer.youtubeId(it)) }
    }

    @Test
    fun `valori vuoti o estranei si scartano`() {
        listOf(null, "", "0", "N/A", "https://example.com/video/123456", "due parole", "a".repeat(40))
            .forEach { assertNull(it, Trailer.youtubeId(it)) }
    }

    @Test
    fun `il trailer si legge dalle schede di film e serie`() {
        val body = """{"info":{"youtube_trailer":"abcDEF_12-3"}}"""
        assertEquals("abcDEF_12-3", VodParser.info(body).trailer)
        assertEquals("abcDEF_12-3", SeriesParser.info(body).trailer)
    }
}
