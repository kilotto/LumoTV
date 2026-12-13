package it.michele.lumo.player

import it.michele.lumo.data.xtream.XtreamCredentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveStreamsTest {
    @Test fun componeLUrlProteggendoICaratteriSpeciali() = assertEquals(
        "http://tv.example:8080/live/utente%20a/p%2Fw%3F/7.ts",
        liveUrl(XtreamCredentials("tv.example:8080", "utente a", "p/w?"), 7, StreamFormat.TS),
    )

    @Test fun iTentativiSonoLimitatiEDistanziati() {
        val attempts = generateSequence(0) { it + 1 }.map(RetryPolicy::attempt).takeWhile { it != null }.toList()
        assertEquals(4, attempts.size)
        assertEquals(0L, attempts.first()!!.delayMillis)
        assert(attempts.drop(1).all { it!!.delayMillis >= 1_000 })
        assertNull(RetryPolicy.attempt(4))
    }
}
