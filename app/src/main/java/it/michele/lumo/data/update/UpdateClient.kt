package it.michele.lumo.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Legge `versione.json` e scarica l'APK verificandone l'hash. Nessun dato dell'utente viene inviato. */
class UpdateClient(
    private val manifestUrl: String = MANIFEST_URL,
    private val allowHttp: Boolean = false,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun latest(): UpdateInfo = withContext(Dispatchers.IO) {
        try {
            http.newCall(Request.Builder().url(manifestUrl).build()).execute().use { response ->
                if (!response.isSuccessful) throw UpdateError.Unreachable
                val text = response.body.string()
                if (text.length > MAX_MANIFEST_CHARS) throw UpdateError.InvalidFile
                UpdateInfo.parse(text, allowHttp) ?: throw UpdateError.InvalidFile
            }
        } catch (e: UpdateError) {
            throw e
        } catch (e: UnknownHostException) {
            throw UpdateError.Unreachable
        } catch (e: IOException) {
            throw UpdateError.Unreachable
        }
    }

    /**
     * Scarica in [target] (via un file temporaneo) e controlla lo SHA-256. Se l'hash non torna il file
     * viene cancellato. [onProgress] riceve byte scaricati e totale (0 se ignoto).
     */
    suspend fun download(info: UpdateInfo, target: File, onProgress: (Long, Long) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = target.parentFile ?: throw UpdateError.DownloadFailed
            dir.mkdirs()
            val temp = File(dir, target.name + ".part")
            temp.delete()
            try {
                if (info.size > 0 && dir.usableSpace < info.size * 2) throw UpdateError.NoSpace
                val digest = MessageDigest.getInstance("SHA-256")
                http.newCall(Request.Builder().url(info.url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw UpdateError.DownloadFailed
                    val total = response.body.contentLength().takeIf { it > 0 } ?: info.size
                    if (total > 0 && dir.usableSpace < total * 2) throw UpdateError.NoSpace
                    var done = 0L
                    var lastReport = 0L
                    response.body.byteStream().use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                digest.update(buffer, 0, n)
                                done += n
                                if (done - lastReport >= 256 * 1024) {
                                    lastReport = done
                                    onProgress(done, total)
                                }
                            }
                        }
                    }
                    onProgress(done, total)
                }
                if (toHex(digest.digest()) != info.sha256) throw UpdateError.InvalidFile
                target.delete()
                if (!temp.renameTo(target)) throw UpdateError.DownloadFailed
                target
            } catch (e: UpdateError) {
                temp.delete()
                throw e
            } catch (e: UnknownHostException) {
                temp.delete()
                throw UpdateError.DownloadFailed
            } catch (e: IOException) {
                temp.delete()
                // Disco pieno: l'unico errore di scrittura che ha un rimedio.
                throw if (e.message?.contains("ENOSPC") == true) UpdateError.NoSpace else UpdateError.DownloadFailed
            } catch (e: Throwable) {
                temp.delete()
                throw e
            }
        }

    companion object {
        /** Indirizzo stabile: GitHub serve il file dell'ultima release. */
        const val MANIFEST_URL = "https://github.com/kilotto/LumoTV/releases/latest/download/versione.json"
        private const val MAX_MANIFEST_CHARS = 64 * 1024

        fun toHex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    }
}
