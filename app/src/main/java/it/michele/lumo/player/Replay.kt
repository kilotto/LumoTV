package it.michele.lumo.player

import it.michele.lumo.data.xtream.ServerAddress
import it.michele.lumo.data.xtream.XtreamCredentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Indirizzi di Replay: il formato dipende dal fornitore, si provano uno alla volta. */
enum class ReplayFormat { HLS, TS, PHP }

/**
 * URL del Replay da [start] (secondi Unix) per [minutes] minuti, con l'ora nel fuso del server.
 * Contiene le credenziali: non va mai scritto nei log.
 */
fun replayUrl(
    credentials: XtreamCredentials,
    channelId: Int,
    start: Long,
    minutes: Int,
    zone: TimeZone,
    format: ReplayFormat,
): String {
    val server = requireNotNull(ServerAddress.normalize(credentials.server))
    val time = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply { timeZone = zone }.format(Date(start * 1000))
    val url = server.toHttpUrl().newBuilder()
    if (format == ReplayFormat.PHP) {
        url.addPathSegments("streaming/timeshift.php")
            .addQueryParameter("username", credentials.username)
            .addQueryParameter("password", credentials.password)
            .addQueryParameter("stream", "$channelId")
            .addQueryParameter("start", time)
            .addQueryParameter("duration", "$minutes")
    } else {
        url.addPathSegment("timeshift")
            .addPathSegment(credentials.username)
            .addPathSegment(credentials.password)
            .addPathSegment("$minutes")
            .addPathSegment(time)
            .addPathSegment("$channelId.${if (format == ReplayFormat.TS) "ts" else "m3u8"}")
    }
    return url.build().toString()
}

/**
 * Posizioni nel Replay, in millisecondi dall'inizio del programma. Si riparte solo da minuti
 * interi, perché l'indirizzo dell'archivio non indica i secondi.
 */
object ReplaySeek {
    private const val MINUTE = 60_000L
    /** Tornando indietro da appena oltre un minuto si va a quello ancora prima. */
    private const val SLACK = 15_000L

    /** Fin dove si può andare: un minuto prima della fine, o della diretta se è ancora in onda. */
    fun limit(durationMillis: Long, sinceStartMillis: Long): Long =
        (minOf(durationMillis, sinceStartMillis) - MINUTE).coerceAtLeast(0)

    /** Nuova posizione dopo un salto avanti (+1) o indietro (-1). */
    fun target(from: Long, step: Int, limit: Long): Long {
        val raw = if (step > 0) from / MINUTE + 1 else (from - SLACK).coerceAtLeast(0) / MINUTE
        return raw.coerceAtMost(limit / MINUTE) * MINUTE
    }
}
