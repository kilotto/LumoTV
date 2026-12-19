package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Movie
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewnessTest {
    private val day = 86_400L
    private val now = 100 * day

    private fun movie(added: Long) = Movie(1, "Film", null, "1", 0.0, "mp4", added)

    @Test fun nuovo_dopo_l_ultima_visita() {
        val since = Newness.since(now - 5 * day, 0, now - 1 * day, now)
        assertTrue(Newness.isNew(movie(now - 2 * day), since, now))
        assertFalse(Newness.isNew(movie(now - 6 * day), since, now))
        assertFalse(Newness.isNew(movie(0), since, now))
        // Una data nel futuro è un errore del server, non una novità.
        assertFalse(Newness.isNew(movie(now + day), since, now))
    }

    @Test fun segni_restano_fino_al_prossimo_arrivo() {
        val seen = now - day
        val base = now - 3 * day
        // Dopo la visita non è arrivato niente: valgono ancora i segni di prima.
        assertTrue(Newness.since(seen, base, seen - 100, now) == base)
        // È arrivato un film dopo la visita: restano solo i nuovi arrivi.
        assertTrue(Newness.since(seen, base, seen + 100, now) == seen)
    }

    @Test fun limiti_della_finestra() {
        // Assenza lunga: al massimo 14 giorni. Prima volta: 3 giorni.
        assertTrue(Newness.since(now - 60 * day, 0, now, now) == now - 14 * day)
        assertTrue(Newness.since(0, 0, now, now) == now - 3 * day)
    }
}
