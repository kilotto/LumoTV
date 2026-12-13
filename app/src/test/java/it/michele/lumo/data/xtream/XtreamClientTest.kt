package it.michele.lumo.data.xtream

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Server HTTP finto in locale, con soli dati inventati. */
class XtreamClientTest {
    private val server = MockWebServer()
    private val client = XtreamClient(nowSeconds = { 1_000 })

    @Before fun start() = server.start()

    @After fun stop() = server.close()

    private fun credentials() =
        XtreamCredentials("http://${server.hostName}:${server.port}", "utente prova", "p&ss=1")

    private fun reply(body: String, code: Int = 200) =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private suspend inline fun <reified E : XtreamError> expect() {
        try {
            client.authenticate(credentials())
            fail("Attesa ${E::class.simpleName}")
        } catch (e: XtreamError) {
            assertTrue("Ricevuta ${e::class.simpleName}", e is E)
        }
    }

    @Test fun accessoRiuscitoConValoriMisti() = runTest {
        reply(
            """{"user_info":{"auth":1,"status":"Active","exp_date":"2000","max_connections":"1",
               "active_cons":0,"is_trial":"0"},"server_info":{"timezone":"Europe/Rome"}}""",
        )
        val info = client.authenticate(credentials())
        assertEquals(AccountInfo(2000, 1, 0, false, "Europe/Rome"), info)

        val url = server.takeRequest().url
        assertEquals("/player_api.php", url.encodedPath)
        assertEquals("utente prova", url.queryParameter("username"))
        assertEquals("p&ss=1", url.queryParameter("password"))
    }

    @Test fun senzaScadenza() = runTest {
        reply("""{"user_info":{"auth":"1","status":"Active","exp_date":null}}""")
        assertNull(client.authenticate(credentials()).expiresAt)
    }

    @Test fun credenzialiErrate() = runTest {
        reply("""{"user_info":{"auth":0}}""")
        expect<XtreamError.BadCredentials>()
        reply("", 401)
        expect<XtreamError.BadCredentials>()
    }

    @Test fun abbonamentoScaduto() = runTest {
        reply("""{"user_info":{"auth":1,"status":"Expired"}}""")
        expect<XtreamError.Expired>()
        reply("""{"user_info":{"auth":1,"status":"Active","exp_date":"999"}}""")
        expect<XtreamError.Expired>()
    }

    @Test fun accountBloccato() = runTest {
        reply("""{"user_info":{"auth":1,"status":"Banned"}}""")
        expect<XtreamError.Blocked>()
    }

    @Test fun risposteNonValide() = runTest {
        reply("<html>ciao</html>")
        expect<XtreamError.InvalidResponse>()
        reply("[]")
        expect<XtreamError.InvalidResponse>()
        reply("x".repeat(1_100_000))
        expect<XtreamError.InvalidResponse>()
        reply("", 404)
        expect<XtreamError.NotXtream>()
        reply("", 502)
        expect<XtreamError.Server>()
    }

    @Test fun serverSpento() = runTest {
        val credentials = credentials()
        server.close()
        try {
            client.authenticate(credentials)
            fail("Attesa Unreachable")
        } catch (e: XtreamError) {
            assertEquals(XtreamError.Unreachable, e)
            assertTrue(!e.toString().contains("p&ss"))
        }
    }
}
