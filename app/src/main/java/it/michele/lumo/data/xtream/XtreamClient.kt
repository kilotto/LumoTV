package it.michele.lumo.data.xtream

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Client per le API Xtream Codes (player_api.php). Non scrive mai URL nei log. */
class XtreamClient(
    private val http: OkHttpClient = defaultHttp(),
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    /** Controlla le credenziali. Lancia [XtreamError] se qualcosa non va. */
    suspend fun authenticate(credentials: XtreamCredentials): AccountInfo =
        fetch(request(credentials, action = null)) { response ->
            val source = response.body.source()
            // La risposta di accesso è piccola: se è enorme non è quella che cerchiamo.
            if (source.request(MAX_AUTH_BYTES + 1)) throw XtreamError.InvalidResponse
            AccountParser.parse(source.buffer.readUtf8(), nowSeconds())
        }

    suspend fun liveCategories(credentials: XtreamCredentials): List<Category> =
        fetch(request(credentials, "get_live_categories")) {
            LiveParser.categories(it.body.byteStream())
        }

    suspend fun liveChannels(credentials: XtreamCredentials): List<Channel> =
        fetch(request(credentials, "get_live_streams")) {
            LiveParser.channels(it.body.byteStream())
        }

    suspend fun movieCategories(credentials: XtreamCredentials): List<Category> =
        fetch(request(credentials, "get_vod_categories")) {
            LiveParser.categories(it.body.byteStream())
        }

    suspend fun movies(credentials: XtreamCredentials): List<Movie> =
        fetch(request(credentials, "get_vod_streams")) {
            VodParser.movies(it.body.byteStream())
        }

    suspend fun movieInfo(credentials: XtreamCredentials, movieId: Int): MovieInfo =
        fetch(request(credentials, "get_vod_info", "vod_id" to "$movieId")) {
            VodParser.info(it.body.string())
        }

    suspend fun seriesCategories(credentials: XtreamCredentials): List<Category> =
        fetch(request(credentials, "get_series_categories")) {
            LiveParser.categories(it.body.byteStream())
        }

    suspend fun series(credentials: XtreamCredentials): List<Series> =
        fetch(request(credentials, "get_series")) {
            SeriesParser.series(it.body.byteStream())
        }

    suspend fun seriesInfo(credentials: XtreamCredentials, seriesId: Int): SeriesInfo =
        fetch(request(credentials, "get_series_info", "series_id" to "$seriesId")) {
            SeriesParser.info(it.body.string())
        }

    /** Programma in onda e successivi. */
    suspend fun shortEpg(credentials: XtreamCredentials, channelId: Int, limit: Int = 4): List<Programme> =
        fetch(request(credentials, "get_short_epg", "stream_id" to "$channelId", "limit" to "$limit")) {
            EpgParser.parse(it.body.string())
        }

    /** Guida completa del canale, compresi i giorni passati che il server conserva. */
    suspend fun fullEpg(credentials: XtreamCredentials, channelId: Int): List<Programme> =
        fetch(request(credentials, "get_simple_data_table", "stream_id" to "$channelId")) {
            EpgParser.parse(it.body.string())
        }

    private fun request(
        credentials: XtreamCredentials,
        action: String?,
        vararg extra: Pair<String, String>,
    ): Request {
        val server = ServerAddress.normalize(credentials.server) ?: throw XtreamError.InvalidAddress
        val url = "$server/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", credentials.username)
            .addQueryParameter("password", credentials.password)
            .apply { if (action != null) addQueryParameter("action", action) }
            .apply { extra.forEach { (name, value) -> addQueryParameter(name, value) } }
            .build()
        return Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
    }

    private suspend fun <T> fetch(
        request: Request,
        read: (Response) -> T,
    ): T = suspendCancellableCoroutine { continuation ->
        val call = http.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e.toXtreamError())
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        checkStatus(it)
                        read(it)
                    }
                }
                result.onSuccess { continuation.resume(it) }
                    .onFailure { e ->
                        continuation.resumeWithException(if (e is IOException) e.toXtreamError() else e)
                    }
            }
        })
    }

    private fun checkStatus(response: Response) {
        when (response.code) {
            in 200..299 -> Unit
            401, 403 -> throw XtreamError.BadCredentials
            404 -> throw XtreamError.NotXtream
            else -> throw XtreamError.Server(response.code)
        }
    }

    private fun IOException.toXtreamError(): XtreamError = when (this) {
        is UnknownHostException -> XtreamError.HostNotFound
        is SSLException -> XtreamError.Secure
        is InterruptedIOException -> XtreamError.Timeout
        else -> XtreamError.Unreachable
    }

    companion object {
        const val USER_AGENT = "Lumo/1.0"
        private const val MAX_AUTH_BYTES = 1_000_000L

        fun defaultHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()
    }
}
