package it.michele.lumo.player

import it.michele.lumo.data.xtream.ServerAddress
import it.michele.lumo.data.xtream.XtreamCredentials
import okhttp3.HttpUrl.Companion.toHttpUrl

enum class StreamFormat(val extension: String) { TS("ts"), HLS("m3u8") }

/** URL di un canale. Contiene le credenziali: non va mai scritto nei log. */
fun liveUrl(credentials: XtreamCredentials, channelId: Int, format: StreamFormat): String {
    val server = requireNotNull(ServerAddress.normalize(credentials.server))
    return server.toHttpUrl().newBuilder()
        .addPathSegment("live")
        .addPathSegment(credentials.username)
        .addPathSegment(credentials.password)
        .addPathSegment("$channelId.${format.extension}")
        .build()
        .toString()
}

/** URL di un film. Contiene le credenziali: non va mai scritto nei log. */
fun movieUrl(credentials: XtreamCredentials, movieId: Int, extension: String): String {
    val server = requireNotNull(ServerAddress.normalize(credentials.server))
    return server.toHttpUrl().newBuilder()
        .addPathSegment("movie")
        .addPathSegment(credentials.username)
        .addPathSegment(credentials.password)
        .addPathSegment("$movieId.$extension")
        .build()
        .toString()
}

/** URL di un episodio. Contiene le credenziali: non va mai scritto nei log. */
fun episodeUrl(credentials: XtreamCredentials, episodeId: String, extension: String): String {
    val server = requireNotNull(ServerAddress.normalize(credentials.server))
    return server.toHttpUrl().newBuilder()
        .addPathSegment("series")
        .addPathSegment(credentials.username)
        .addPathSegment(credentials.password)
        .addPathSegment("$episodeId.$extension")
        .build()
        .toString()
}

data class Attempt(val format: StreamFormat, val delayMillis: Long)

/**
 * Tentativi per aprire un canale: uno alla volta, pochi e con attesa, perché il server
 * può impiegare qualche secondo a liberare l'unica connessione.
 */
object RetryPolicy {
    private val attempts = listOf(
        Attempt(StreamFormat.TS, 0),
        Attempt(StreamFormat.TS, 1_500),
        Attempt(StreamFormat.HLS, 3_000),
        Attempt(StreamFormat.TS, 5_000),
    )

    /** [failures] = quante volte di fila è andata male. null quando è ora di arrendersi. */
    fun attempt(failures: Int): Attempt? = attempts.getOrNull(failures)

    /**
     * Come [attempt] ma per il Replay: [preferred] (l'ultimo formato che ha funzionato) due volte,
     * poi gli altri.
     */
    fun replayAttempt(failures: Int, preferred: ReplayFormat): Pair<ReplayFormat, Long>? {
        val others = ReplayFormat.entries - preferred
        val formats = listOf(preferred, preferred) + others
        return formats.getOrNull(failures)?.let { it to attempts[failures].delayMillis }
    }
}
