package it.michele.lumo.player

import it.michele.lumo.data.xtream.XtreamCredentials
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReplayTest {
    private val credentials = XtreamCredentials("esempio.invalid:8080", "utente", "se greto/1")

    // 15 gennaio 2026, 20:30 UTC (21:30 a Roma).
    private val start = 1_768_509_000L

    private fun url(format: ReplayFormat) =
        replayUrl(credentials, 42, start, 90, TimeZone.getTimeZone("Europe/Rome"), format)

    @Test fun indirizzi_con_ora_del_server() {
        assertEquals(
            "http://esempio.invalid:8080/timeshift/utente/se%20greto%2F1/90/2026-01-15:21-30/42.ts",
            url(ReplayFormat.TS),
        )
        assertEquals(
            "http://esempio.invalid:8080/timeshift/utente/se%20greto%2F1/90/2026-01-15:21-30/42.m3u8",
            url(ReplayFormat.HLS),
        )
        assert(url(ReplayFormat.PHP).startsWith("http://esempio.invalid:8080/streaming/timeshift.php?"))
        assert("stream=42" in url(ReplayFormat.PHP) && "duration=90" in url(ReplayFormat.PHP))
    }

    @Test fun tentativi_dal_formato_che_ha_funzionato() {
        val formats = (0..3).map { RetryPolicy.replayAttempt(it, ReplayFormat.HLS)?.first }
        assertEquals(listOf(ReplayFormat.HLS, ReplayFormat.HLS, ReplayFormat.TS, ReplayFormat.PHP), formats)
        assertNull(RetryPolicy.replayAttempt(4, ReplayFormat.TS))
    }

    @Test fun salti_di_un_minuto() {
        val limit = 3_600_000L
        assertEquals(120_000L, ReplaySeek.target(100_000, 1, limit))
        assertEquals(180_000L, ReplaySeek.target(120_000, 1, limit))
        assertEquals(60_000L, ReplaySeek.target(120_000, -1, limit))
        assertEquals(60_000L, ReplaySeek.target(130_000, -1, limit))
        assertEquals(120_000L, ReplaySeek.target(150_000, -1, limit))
        assertEquals(0L, ReplaySeek.target(10_000, -1, limit))
        assertEquals(limit, ReplaySeek.target(limit, 1, limit))
        // Programma ancora in onda: non si va oltre la diretta.
        assertEquals(240_000L, ReplaySeek.limit(limit, 300_000))
        assertEquals(limit - 60_000, ReplaySeek.limit(limit, 2 * limit))
    }
}
