package it.michele.lumo.data.xtream

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgramSummaryTest {
    @Test fun i_nomi_uno_per_riga_diventano_il_cast() {
        val s = ProgramSummary.of("Anna Inventata\r\nBruno Finto\r\nCarla Prova\r\nDario Esempio...")
        assertEquals("", s.text)
        assertEquals("Con Anna Inventata, Bruno Finto, Carla Prova, Dario Esempio...", s.cast)
    }

    @Test fun la_trama_dopo_i_nomi_resta_separata() {
        val s = ProgramSummary.of("Anna Inventata\nBruno Finto\nCarla Prova\n\nElisa parte da sola.")
        assertEquals("Elisa parte da sola.", s.text)
        assertEquals(3, s.people.size)
    }

    @Test fun il_testo_normale_non_si_tocca() {
        for (text in listOf("Una sola frase.", "Prima riga del testo,\nseconda riga.\nTerza riga.", "Film Drammatico\nItalia 2025", "Dramma\nItalia\nCinema", "")) {
            assertEquals(ProgramSummary(text, emptyList()), ProgramSummary.of(text))
        }
    }

    @Test fun toglie_firma_e_date_di_disponibilita() {
        val s = ProgramSummary.of("Una storia inventata.\nItalia: 23/11/2026 al 07/12/2026.\n- EPG by esempio.test")
        assertEquals("Una storia inventata.", s.text)
    }
}
