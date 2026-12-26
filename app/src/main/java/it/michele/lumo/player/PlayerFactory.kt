package it.michele.lumo.player

import android.content.Context
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import it.michele.lumo.data.xtream.XtreamClient
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import androidx.media3.common.util.Log as MediaLog

/**
 * Il player di Media3 come serve a Lumo, per diretta, Replay e film. Ne deve esistere uno solo alla
 * volta: l'abbonamento consente una connessione.
 */
@OptIn(UnstableApi::class)
internal fun newExoPlayer(context: Context): ExoPlayer {
    // I messaggi di errore di Media3 riportano l'URL, che contiene la password.
    MediaLog.setLogLevel(MediaLog.LOG_LEVEL_OFF)
    val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    // Sui decoder vecchi (Fire TV Stick Lite, Fire OS 7) ridividere il TS in fotogrammi pianta il
    // video dopo pochi fotogrammi, con l'audio che continua: lì l'opzione resta spenta.
    var tsFlags = DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
    if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
        tsFlags = tsFlags or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
    }
    val extractors = DefaultExtractorsFactory().setTsExtractorFlags(tsFlags)
    // Media3 da solo ripeterebbe subito le richieste fallite: qui ritenta soltanto Lumo, con le attese.
    val noRetries = object : DefaultLoadErrorHandlingPolicy(0) {
        override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo) = C.TIME_UNSET
    }
    val sources = DefaultMediaSourceFactory(context, extractors)
        .setDataSourceFactory(OkHttpDataSource.Factory(http).setUserAgent(XtreamClient.USER_AGENT))
        .setLoadErrorHandlingPolicy(noRetries)
    // Prima i decoder della Fire TV; FFmpeg solo per ciò che non sanno fare.
    val renderers = DefaultRenderersFactory(context)
        .setEnableDecoderFallback(true)
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
    return ExoPlayer.Builder(context, renderers)
        .setMediaSourceFactory(sources)
        .build()
}
