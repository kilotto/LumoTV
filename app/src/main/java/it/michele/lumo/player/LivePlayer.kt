package it.michele.lumo.player

import android.content.Context
import android.content.pm.ApplicationInfo
import it.michele.lumo.data.DeviceSettings
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import it.michele.lumo.data.xtream.XtreamCredentials
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.TimeZone

sealed interface PlaybackState {
    data object Loading : PlaybackState
    data object Playing : PlaybackState
    /** Il programma del Replay è arrivato alla fine. */
    data object Finished : PlaybackState
    data class Failed(val title: String, val hint: String) : PlaybackState
}

/** Programma da rivedere. [start] e [stop] in secondi Unix, [zone] è il fuso del server. */
data class ReplayRequest(
    val channelId: Int,
    val start: Long,
    val stop: Long,
    val zone: TimeZone,
    /** Punto da cui partire, in millisecondi dall'inizio del programma. */
    val from: Long = 0,
) {
    val durationMillis: Long get() = (stop - start) * 1000
}

/**
 * L'unico player dell'app, per la diretta e per il Replay. Apre un solo stream alla volta: prima
 * di aprirne un altro ferma quello in corso. [release] libera la connessione.
 */
@OptIn(UnstableApi::class)
class LivePlayer(
    context: Context,
    private val credentials: XtreamCredentials,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<PlaybackState>(PlaybackState.Loading)
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _info = MutableStateFlow("")
    /** Codec del video e dell'audio in riproduzione. */
    val info: StateFlow<String> = _info.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    /** Valorizzato se al flusso manca il video o l'audio. */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _speed = MutableStateFlow(1f)
    /** Velocità di riproduzione, solo nel Replay. */
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _seekTarget = MutableStateFlow<Long?>(null)
    /** Posizione scelta con i salti del Replay, non ancora applicata. */
    val seekTarget: StateFlow<Long?> = _seekTarget.asStateFlow()

    private val preferences = context.getSharedPreferences("replay", Context.MODE_PRIVATE)
    private val liveStallMillis = DeviceSettings(context).liveTimeoutSeconds * 1000L
    private var replay: ReplayRequest? = null
    /** Nel Replay, da che punto del programma parte lo stream aperto. */
    private var baseMillis = 0L
    private var replayFormat = ReplayFormat.HLS
    private var seekJob: Job? = null
    private var channelId: Int? = null
    private var failures = 0
    private var openJob: Job? = null
    private var stallJob: Job? = null
    private var stableJob: Job? = null
    /** Solo in Lumo Dev: conta i fotogrammi per capire i blocchi del video. */
    private val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private var framesJob: Job? = null

    val player: ExoPlayer

    init {
        player = newExoPlayer(context)
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> onReady()
                    Player.STATE_BUFFERING -> watchStall()
                    // Una diretta non finisce: il server ha chiuso la connessione.
                    Player.STATE_ENDED -> {
                        diagnostic("fine del flusso")
                        onEnded()
                    }
                    Player.STATE_IDLE -> Unit
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                _info.value = describe(tracks)
                _notice.value = StreamInfo.missing(
                    hasVideo = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO },
                    hasAudio = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO },
                )
                if (!tracks.isEmpty) diagnostic("tracce ${formats(tracks)}")
            }

            override fun onRenderedFirstFrame() = diagnostic("primo fotogramma")

            override fun onPlayerError(error: PlaybackException) = onFailure(error)
        })
    }

    /** [settleMillis] evita di aprire uno stream per ogni canale mentre si fa zapping. */
    fun play(id: Int, settleMillis: Long = 0) {
        replay = null
        setSpeed(1f)
        channelId = id
        failures = 0
        _paused.value = false
        open(settleMillis)
    }

    fun playReplay(request: ReplayRequest, settleMillis: Long = 0) {
        replay = request
        setSpeed(1f)
        channelId = request.channelId
        // L'archivio si apre solo da minuti interi.
        val limit = ReplaySeek.limit(request.durationMillis, System.currentTimeMillis() - request.start * 1000)
        baseMillis = request.from.coerceIn(0, limit) / 60_000 * 60_000
        failures = 0
        _paused.value = false
        open(settleMillis)
    }

    /** Riprova ciò che si stava guardando; il Replay riparte da dove era arrivato. */
    fun retry() {
        failures = 0
        open()
    }

    /** Nel Replay, millisecondi trascorsi dall'inizio del programma. */
    fun positionMillis(): Long = baseMillis + player.currentPosition.coerceAtLeast(0)

    fun setPaused(paused: Boolean) {
        _paused.value = paused
        player.playWhenReady = !paused
    }

    fun setSpeed(speed: Float) {
        _speed.value = speed
        player.setPlaybackSpeed(speed)
    }

    /**
     * Salto indietro (-1) o avanti (+1) di un minuto nel Replay, riaprendo l'archivio da lì: il
     * server non permette di spostarsi dentro lo stream. Più pressioni si sommano e l'archivio si
     * riapre una volta sola.
     */
    fun seek(step: Int) {
        val request = replay ?: return
        if (_state.value is PlaybackState.Failed) return
        val sinceStart = System.currentTimeMillis() - request.start * 1000
        _seekTarget.value = ReplaySeek.target(
            _seekTarget.value ?: positionMillis(), step, ReplaySeek.limit(request.durationMillis, sinceStart),
        )
        seekJob?.cancel()
        seekJob = scope.launch {
            delay(SEEK_SETTLE_MILLIS)
            baseMillis = _seekTarget.value ?: return@launch
            failures = 0
            open()
            _seekTarget.value = null
        }
    }

    fun release() {
        seekJob?.cancel()
        cancelJobs()
        framesJob?.cancel()
        player.release()
    }

    private fun open(extraDelay: Long = 0) {
        val id = channelId ?: return
        cancelJobs()
        stop()
        _info.value = ""
        _notice.value = null
        val (url, isHls, wait) = source(id) ?: return
        _state.value = PlaybackState.Loading
        openJob = scope.launch {
            delay(wait + extraDelay)
            val item = MediaItem.Builder().setUri(url)
            if (isHls) item.setMimeType(MimeTypes.APPLICATION_M3U8)
            player.setMediaItem(item.build())
            player.prepare()
            player.playWhenReady = !_paused.value
        }
        watchFrames()
    }

    /**
     * Ogni 5 secondi, i contatori del decoder video dall'apertura dello stream. "entrati" fermo:
     * il decoder non riceve dati; "entrati" che sale con "mostrati" fermo: non produce fotogrammi
     * o il player li scarta ("saltati", "persi").
     */
    private fun watchFrames() {
        if (!debuggable) return
        framesJob?.cancel()
        framesJob = scope.launch {
            while (isActive) {
                delay(FRAMES_MILLIS)
                val counters = player.videoDecoderCounters ?: continue
                counters.ensureUpdated()
                diagnostic(
                    "fotogrammi entrati=${counters.queuedInputBufferCount} " +
                        "mostrati=${counters.renderedOutputBufferCount} " +
                        "saltati=${counters.skippedOutputBufferCount} persi=${counters.droppedBufferCount} " +
                        "posizione=${player.currentPosition}ms buffer=${player.totalBufferedDuration}ms " +
                        "stato=${player.playbackState} video=${player.videoFormat?.sampleMimeType}",
                )
            }
        }
    }

    private data class Source(val url: String, val hls: Boolean, val delayMillis: Long)

    /** Lo stream del prossimo tentativo; null quando è ora di arrendersi. */
    private fun source(id: Int): Source? {
        val request = replay ?: return RetryPolicy.attempt(failures)?.let {
            Source(liveUrl(credentials, id, it.format), it.format == StreamFormat.HLS, it.delayMillis)
        }
        val (format, wait) = RetryPolicy.replayAttempt(failures, preferredFormat()) ?: return null
        replayFormat = format
        val url = replayUrl(
            credentials, id,
            start = request.start + baseMillis / 1000,
            // In TS il server consegna un minuto in meno di quanto chiesto.
            minutes = ((request.durationMillis - baseMillis + 59_999) / 60_000).toInt().coerceAtLeast(1) +
                if (format == ReplayFormat.HLS) 0 else 1,
            zone = request.zone,
            format = format,
        )
        return Source(url, format == ReplayFormat.HLS, wait)
    }

    private fun preferredFormat(): ReplayFormat =
        ReplayFormat.entries.firstOrNull { it.name == preferences.getString(KEY_FORMAT, null) } ?: ReplayFormat.HLS

    private fun onEnded() {
        val request = replay
        if (request != null && positionMillis() >= request.durationMillis - END_MARGIN_MILLIS) {
            cancelJobs()
            _state.value = PlaybackState.Finished
            stop()
        } else {
            onFailure(null)
        }
    }

    private fun stop() {
        player.stop()
        player.clearMediaItems()
    }

    private fun cancelJobs() {
        openJob?.cancel()
        stallJob?.cancel()
        stableJob?.cancel()
    }

    private fun onReady() {
        stallJob?.cancel()
        _state.value = PlaybackState.Playing
        // I tentativi si azzerano solo se il canale regge: altrimenti si riproverebbe all'infinito.
        stableJob?.cancel()
        if (replay != null) diagnostic("pronto, durata ${player.duration / 1000}s")
        stableJob = scope.launch {
            delay(STABLE_MILLIS)
            failures = 0
            if (replay != null) preferences.edit().putString(KEY_FORMAT, replayFormat.name).apply()
        }
    }

    private fun watchStall() {
        _state.value = PlaybackState.Loading
        stableJob?.cancel()
        stallJob?.cancel()
        stallJob = scope.launch {
            delay(if (replay == null) liveStallMillis else STALL_MILLIS)
            onFailure(null)
        }
    }

    private fun onFailure(error: PlaybackException?) {
        val status = (error?.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        diagnostic("errore ${error?.errorCodeName ?: "flusso fermo o chiuso"} http=$status")
        // Il Replay riparte dal minuto a cui era arrivato; va letto prima di fermare il player.
        // I pochi secondi in più servono quando lo stream finisce appena prima del minuto tondo.
        if (replay != null) baseMillis = (positionMillis() + 5_000) / 60_000 * 60_000
        failures++
        val canRetry = if (replay == null) {
            RetryPolicy.attempt(failures) != null
        } else {
            RetryPolicy.replayAttempt(failures, preferredFormat()) != null
        }
        if (canRetry) {
            open()
        } else {
            cancelJobs()
            _state.value = describe(error)
            stop()
        }
    }

    /** Solo codec e codici di errore: mai URL, che contengono le credenziali. */
    private fun diagnostic(message: String) {
        val kind = if (replay == null) "" else " replay $replayFormat a ${positionMillis() / 1000}s"
        Log.i("Lumo", "canale $channelId$kind tentativo ${failures + 1}: $message")
    }

    private fun formats(tracks: Tracks): String = tracks.groups.joinToString("; ") { group ->
        val format = group.getTrackFormat(0)
        "${format.sampleMimeType} ${format.codecs.orEmpty()} ${format.width}x${format.height} " +
            "ch=${format.channelCount} supportata=${group.isTrackSupported(0)} scelta=${group.isSelected}"
    }

    private fun describe(tracks: Tracks): String {
        if (tracks.isEmpty) return ""
        val video = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            .map { it.getTrackFormat(0) }
            .firstOrNull()
        val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.map {
            val format = it.getTrackFormat(0)
            StreamInfo.Audio(format.sampleMimeType, format.channelCount, it.isTrackSupported(0))
        }
        return listOfNotNull(
            video?.let { StreamInfo.video(it.sampleMimeType, it.width, it.height) },
            StreamInfo.audio(audio),
        ).joinToString("  ·  ")
    }

    private fun describe(error: PlaybackException?): PlaybackState.Failed {
        val status = (error?.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        if (replay != null && error?.errorCode !in NETWORK_ERRORS) {
            return PlaybackState.Failed(
                "Replay non disponibile",
                "Il server non ha restituito l'archivio" + (status?.let { " (errore $it)" } ?: "") +
                    ". Prova un programma più recente o un altro canale.",
            )
        }
        return when {
            status == 404 -> PlaybackState.Failed(
                "Canale non disponibile",
                "Il server non lo sta trasmettendo (errore 404). Prova un'altra versione dello stesso canale.",
            )
            status != null -> PlaybackState.Failed(
                "Il server ha rifiutato il canale ($status)",
                "L'abbonamento consente un solo dispositivo alla volta: chiudi gli altri e riprova.",
            )
            error?.errorCode in NETWORK_ERRORS -> PlaybackState.Failed(
                "Connessione interrotta",
                "Controlla la rete della Fire TV e riprova.",
            )
            error != null && error.errorCode >= PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                PlaybackState.Failed("Formato non riproducibile", "Prova un altro canale.")
            else -> PlaybackState.Failed("Il canale non risponde", "Riprova tra poco o scegline un altro.")
        }
    }

    private companion object {
        const val FRAMES_MILLIS = 5_000L
        const val STALL_MILLIS = 15_000L
        const val STABLE_MILLIS = 10_000L
        const val SEEK_SETTLE_MILLIS = 900L
        const val END_MARGIN_MILLIS = 90_000L
        const val KEY_FORMAT = "format"
        val NETWORK_ERRORS = setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        )
    }
}
