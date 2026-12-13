package it.michele.lumo.data.xtream

import it.michele.lumo.data.catalog.EpisodeTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Solo titoli inventati. */
class SeriesParserTest {
    @Test fun elenco() {
        val series = SeriesParser.series(
            """[{"series_id":"4","name":"Il Faro","cover":"http://img.invalid/a.jpg","rating":"7","last_modified":"90",
               "category_id":2},{"name":"senza numero"}]""".byteInputStream(),
        )
        assertEquals(listOf(4), series.map { it.id })
        assertEquals(90L, series[0].added)
        assertEquals("2", series[0].categoryId)
    }

    @Test fun episodiPerStagioneInOrdine() {
        val info = SeriesParser.info(
            """{"info":{"plot":"Trama"},"episodes":{
               "2":[{"id":"21","episode_num":1,"title":"C","container_extension":"mkv","info":{"duration":"00:40:00"}}],
               "1":[{"id":"12","episode_num":"2","title":"B"},{"id":"11","episode_num":"1","title":"A","info":[]},
                    {"id":"../x","episode_num":3},{"title":"senza numero"}]}}""",
        )
        assertEquals(listOf("11", "12", "21"), info.episodes.map { it.id })
        assertEquals(listOf(1, 2), info.seasons)
        assertEquals("mkv", info.episodes[2].ext)
        assertEquals("mp4", info.episodes[0].ext)
        assertEquals(2400L, info.episodes[2].durationSeconds)
    }

    @Test fun stagioniComeElenco() {
        val info = SeriesParser.info("""{"info":[],"episodes":[[{"id":5,"season":3,"episode_num":1}]]}""")
        assertEquals(listOf(3), info.seasons)
        assertNull(info.plot)
        assertEquals(emptyList<Episode>(), SeriesParser.info("""{"info":{},"episodes":[]}""").episodes)
    }

    @Test fun titoliDegliEpisodi() {
        assertEquals("La partenza", EpisodeTitles.clean("IT | Il Faro (2001) - S01E03 - La partenza", "Il Faro (2001)", 3))
        assertEquals("Episodio 3", EpisodeTitles.clean("Il Faro - S01 E03", "Il Faro", 3))
        assertEquals("Episodio 2", EpisodeTitles.clean("Il Faro S1E2 FHD", "Il Faro", 2))
        assertEquals("La partenza", EpisodeTitles.clean("Il Faro - La partenza", "Il Faro", 1))
        assertEquals("La partenza", EpisodeTitles.clean("La partenza", "Il Faro", 1))
    }
}
