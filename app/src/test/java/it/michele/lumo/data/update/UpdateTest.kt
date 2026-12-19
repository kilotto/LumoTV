package it.michele.lumo.data.update

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class UpdateTest {
    @get:Rule val tmp = TemporaryFolder()

    private val hash = "a".repeat(64)
    private fun json(url: String = "https://esempio.invalid/lumo.apk", sha: String = hash) =
        """{"versionCode":3,"versionName":"1.1","url":"$url","sha256":"$sha","size":10,"notes":["Uno"," ","Due"]}"""

    private fun withDate(published: Long) = json().replace("\"size\"", "\"published\":$published,\"size\"")

    @Test fun obbligatorioDopoSetteGiorni() {
        val day = 86_400L
        val now = 1_800_000_000L
        assertFalse(UpdateInfo.parse(withDate(now - 6 * day))!!.isMandatory(now))
        assertFalse(UpdateInfo.parse(withDate(now - 7 * day))!!.isMandatory(now))
        assertTrue(UpdateInfo.parse(withDate(now - 7 * day - 1))!!.isMandatory(now))
    }

    @Test fun senzaDataNonEObbligatorio() {
        assertFalse(UpdateInfo.parse(json())!!.isMandatory(Long.MAX_VALUE / 2))
        // Orologio del dispositivo indietro: nessun blocco.
        assertFalse(UpdateInfo.parse(withDate(2_000_000_000L))!!.isMandatory(1_000_000_000L))
    }

    @Test fun parseValido() {
        val info = UpdateInfo.parse(json())!!
        assertEquals(3, info.versionCode)
        assertEquals("1.1", info.versionName)
        assertEquals(listOf("Uno", "Due"), info.notes)
        assertTrue(info.isNewerThan(2))
        assertFalse(info.isNewerThan(3))
    }

    @Test fun parseRifiutaFileNonValidi() {
        assertNull(UpdateInfo.parse("non json"))
        assertNull(UpdateInfo.parse("""{"versionCode":3}"""))
        assertNull(UpdateInfo.parse(json(sha = "abc")))
        assertNull(UpdateInfo.parse(json(url = "http://esempio.invalid/lumo.apk")))
        assertNotNull(UpdateInfo.parse(json(url = "http://esempio.invalid/lumo.apk"), allowHttp = true))
    }

    private fun serve(body: ByteArray, manifestFor: (String, String) -> String): Triple<MockWebServer, UpdateClient, String> {
        val sha = UpdateClient.toHex(MessageDigest.getInstance("SHA-256").digest(body))
        val server = MockWebServer()
        server.start()
        server.enqueue(MockResponse.Builder().body(manifestFor(server.url("/lumo.apk").toString(), sha)).build())
        server.enqueue(MockResponse.Builder().body(Buffer().write(body)).build())
        return Triple(server, UpdateClient(server.url("/versione.json").toString(), allowHttp = true), sha)
    }

    @Test fun scaricaEVerificaHash() = runTest {
        val body = ByteArray(300_000) { it.toByte() }
        val (server, client, _) = serve(body) { url, sha -> json(url, sha) }
        server.use {
            val info = client.latest()
            val target = File(tmp.root, "update/lumo.apk")
            val out = client.download(info, target) { _, _ -> }
            assertTrue(out.readBytes().contentEquals(body))
            assertFalse(File(tmp.root, "update/lumo.apk.part").exists())
        }
    }

    @Test fun hashSbagliatoScartaIlFile() = runTest {
        val body = ByteArray(1000) { 1 }
        val (server, client, _) = serve(body) { url, _ -> json(url, hash) }
        server.use {
            val info = client.latest()
            val target = File(tmp.root, "update/lumo.apk")
            try {
                client.download(info, target) { _, _ -> }
                error("doveva fallire")
            } catch (e: UpdateError) {
                assertEquals(UpdateError.InvalidFile, e)
            }
            assertFalse(target.exists())
            assertFalse(File(tmp.root, "update/lumo.apk.part").exists())
        }
    }
}
