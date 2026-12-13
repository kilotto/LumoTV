package it.michele.lumo.data.xtream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerAddressTest {
    @Test fun aggiungeHttpSeManca() =
        assertEquals("http://tv.example:8080", ServerAddress.normalize("  tv.example:8080/ "))

    @Test fun conservaHttps() =
        assertEquals("https://tv.example", ServerAddress.normalize("HTTPS://tv.example"))

    @Test fun accettaUnLinkCompleto() = assertEquals(
        "http://tv.example:80/panel",
        ServerAddress.normalize("http://tv.example:80/panel/get.php?username=a&password=b"),
    )

    @Test fun rifiutaIndirizziNonValidi() {
        listOf("", "   ", "tv example", "ftp://tv.example", "http://", "utente@tv.example", "tv.example:abc")
            .forEach { assertNull(it, ServerAddress.normalize(it)) }
    }
}
