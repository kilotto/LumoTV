package it.michele.lumo.data.xtream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EpgParserTest {
    @Test fun legge_base64_e_salta_i_programmi_rotti() {
        val programmes = EpgParser.parse(
            """{"epg_listings":[
                {"title":"VGcgZGVsbGEgc2VyYQ==","description":"Tm90aXppZQ==",
                 "start_timestamp":"2000","stop_timestamp":"2600"},
                {"title":"Film di prova","start_timestamp":1000,"stop_timestamp":2000},
                {"title":"eA==","start_timestamp":"3000","stop_timestamp":"3000"},
                {"title":"eA=="}]}""",
        )
        assertEquals(
            listOf(
                Programme(1000, 2000, "Film di prova", ""),
                Programme(2000, 2600, "Tg della sera", "Notizie"),
            ),
            programmes,
        )
    }

    @Test fun unisce_i_doppioni_sfalsati() {
        val programmes = EpgParser.parse(
            """{"epg_listings":[
                {"title":"VGl0b2xv","start_timestamp":1000,"stop_timestamp":2000},
                {"title":"VGl0b2xv","start_timestamp":1100,"stop_timestamp":2100},
                {"title":"VGl0b2xv","start_timestamp":2100,"stop_timestamp":3000}]}""",
        )
        assertEquals(listOf(1000L to 2100L, 2100L to 3000L), programmes.map { it.start to it.stop })
    }

    @Test fun guida_vuota_e_risposta_non_valida() {
        assertTrue(EpgParser.parse("""{"epg_listings":[]}""").isEmpty())
        assertTrue(EpgParser.parse("[]").isEmpty())
        try {
            EpgParser.parse("<html>")
            fail("Attesa InvalidResponse")
        } catch (e: XtreamError) {
            assertEquals(XtreamError.InvalidResponse, e)
        }
    }

    @Test fun archivio_del_canale() {
        val channels = LiveParser.channels(
            """[{"stream_id":1,"tv_archive":1,"tv_archive_duration":"3"},
                {"stream_id":2,"tv_archive":"1"},
                {"stream_id":3,"tv_archive":0,"tv_archive_duration":"3"},
                {"stream_id":4}]""".byteInputStream(),
        )
        assertEquals(listOf(3, 1, 0, 0), channels.map { it.archiveDays })
    }
}
