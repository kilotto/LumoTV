package it.michele.lumo.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import it.michele.lumo.data.library.SubtitleChoice
import it.michele.lumo.data.library.SubtitleTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Una traccia audio o di sottotitoli che si può scegliere. */
data class TrackOption(
    val label: String,
    val selected: Boolean,
    internal val group: Int,
    internal val track: Int,
    internal val identity: SubtitleTrack,
)

data class TrackChoices(val audio: List<TrackOption> = emptyList(), val subtitles: List<TrackOption> = emptyList())

/**
 * Player di film ed episodi. A differenza della diretta ci si può spostare nel file; dopo un errore si
 * riapre dal punto raggiunto.
 */
@OptIn(UnstableApi::class)
class VideoPlayer(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<PlaybackState>(PlaybackState.Loading)
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _speed = MutableStateFlow(1f)
    /** Velocità di riproduzione: vale solo per il video aperto. */
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _seekTarget = MutableStateFlow<Long?>(null)
    /** Posizione scelta con i salti, non ancora applicata. */
    val seekTarget: StateFlow<Long?> = _seekTarget.asStateFlow()

    private val _tracks = MutableStateFlow(TrackChoices())
    val tracks: StateFlow<TrackChoices> = _tracks.asStateFlow()

    private val _subtitles = MutableStateFlow<List<CharSequence>>(emptyList())
    /** Le righe di testo dei sottotitoli da mostrare ora. Quelli a immagine li disegna la PlayerView. */
    val subtitles: StateFlow<List<CharSequence>> = _subtitles.asStateFlow()

    /** Per il log: il numero del film o dell'episodio. */
    private var videoId = ""
    private var episode = false
    private var url = ""
    /** Da dove (ri)aprire il file. */
    private var resumeMillis = 0L
    private var knownDuration = 0L
    private var opened = false
    private var failures = 0
    private var openJob: Job? = null
    private var stallJob: Job? = null
    private var stableJob: Job? = null
    private var seekJob: Job? = null

    /** La scelta dei sottotitoli in corso; vale anche per l'episodio dopo. null = mai scelto. */
    var subtitleChoice: SubtitleChoice? = null
        private set
    /** La traccia scelta va ancora cercata nel file che si sta aprendo. */
    private var subtitlesPending = false

    val player: ExoPlayer = newExoPlayer(context)

    init {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage("it")
            .build()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> onReady()
                    Player.STATE_BUFFERING -> watchStall()
                    Player.STATE_ENDED -> onEnded()
                    Player.STATE_IDLE -> Unit
                }
            }

            override fun onCues(cueGroup: CueGroup) {
                _subtitles.value = cueGroup.cues.mapNotNull { it.text }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (tracks.isEmpty) return
                val choices = choices(tracks)
                _tracks.value = choices
                if (subtitlesPending) restoreSubtitles(choices.subtitles)
            }

            override fun onPlayerError(error: PlaybackException) = onFailure(error)
        })
    }

    /** [durationMillis] è quella dichiarata dal server, finché il file non dice la sua. */
    fun play(
        id: String,
        isEpisode: Boolean,
        address: String,
        startMillis: Long,
        durationMillis: Long,
        settleMillis: Long = 0,
        /** Quella salvata per questo video; null = resta la scelta in corso. */
        subtitles: SubtitleChoice? = null,
    ) {
        videoId = id
        episode = isEpisode
        url = address
        resumeMillis = startMillis
        knownDuration = durationMillis
        failures = 0
        _paused.value = false
        setSpeed(1f)
        _tracks.value = TrackChoices()
        subtitleChoice = subtitles ?: subtitleChoice
        prepareSubtitles()
        open(settleMillis)
    }

    fun retry() {
        failures = 0
        open()
    }

    /** Punto raggiunto, anche mentre si sta riaprendo il file. */
    fun positionMillis(): Long = if (opened) player.currentPosition.coerceAtLeast(0) else resumeMillis

    /** 0 se ancora non si conosce. */
    fun durationMillis(): Long =
        player.duration.takeIf { opened && it != C.TIME_UNSET && it > 0 } ?: knownDuration

    fun setPaused(paused: Boolean) {
        _paused.value = paused
        player.playWhenReady = !paused
    }

    fun setSpeed(speed: Float) {
        _speed.value = speed
        player.setPlaybackSpeed(speed)
    }

    /** Salto avanti o indietro. Più pressioni si sommano e il file si sposta una volta sola. */
    fun seek(deltaMillis: Long) {
        if (_state.value is PlaybackState.Failed || !opened) return
        val duration = durationMillis()
        var target = ((_seekTarget.value ?: positionMillis()) + deltaMillis).coerceAtLeast(0)
        if (duration > 0) target = target.coerceAtMost((duration - END_STOP_MILLIS).coerceAtLeast(0))
        _seekTarget.value = target
        seekJob?.cancel()
        seekJob = scope.launch {
            delay(SEEK_SETTLE_MILLIS)
            player.seekTo(target)
            _seekTarget.value = null
        }
    }

    fun selectAudio(option: TrackOption) = select(C.TRACK_TYPE_AUDIO, option)

    /** null = sottotitoli spenti. */
    fun selectSubtitles(option: TrackOption?) {
        // In un file senza sottotitoli non c'è niente da scegliere, né da ricordare.
        if (_tracks.value.subtitles.isEmpty()) return
        subtitleChoice = if (option == null) {
            SubtitleChoice.Off
        } else {
            SubtitleChoice.On(option.identity, _tracks.value.subtitles.indexOfFirst {
                it.group == option.group && it.track == option.track
            })
        }
        subtitlesPending = false
        select(C.TRACK_TYPE_TEXT, option)
    }

    /** Prima di aprire un file: spenti si sa già, la traccia accesa si cerca quando il file la dichiara. */
    private fun prepareSubtitles() {
        val choice = subtitleChoice
        subtitlesPending = choice is SubtitleChoice.On
        if (choice == null) return
        // La traccia del file di prima non vale per questo.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, choice == SubtitleChoice.Off)
            .build()
    }

    private fun restoreSubtitles(available: List<TrackOption>) {
        subtitlesPending = false
        val choice = subtitleChoice as? SubtitleChoice.On ?: return
        val index = choice.pick(available.map { it.identity }) ?: return
        select(C.TRACK_TYPE_TEXT, available[index])
    }

    private fun select(type: Int, option: TrackOption?) {
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(type)
            .setTrackTypeDisabled(type, option == null)
        val group = option?.let { player.currentTracks.groups.getOrNull(it.group) }
        if (option != null && group != null) {
            builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.track))
        }
        player.trackSelectionParameters = builder.build()
    }

    private fun choices(tracks: Tracks): TrackChoices {
        fun options(type: Int): List<TrackOption> {
            var number = 0
            return tracks.groups.withIndex().filter { it.value.type == type }.flatMap { (groupIndex, group) ->
                (0 until group.length).filter { group.isTrackSupported(it) }.map { index ->
                    val format = group.getTrackFormat(index)
                    val forced = format.selectionFlags and C.SELECTION_FLAG_FORCED != 0
                    TrackOption(
                        label = TrackLabels.label(
                            format.language,
                            format.label,
                            if (type == C.TRACK_TYPE_AUDIO) format.channelCount else 0,
                            forced,
                            ++number,
                        ),
                        selected = group.isTrackSelected(index),
                        group = groupIndex,
                        track = index,
                        identity = SubtitleTrack(format.language, format.label, forced),
                    )
                }
            }
        }
        return TrackChoices(options(C.TRACK_TYPE_AUDIO), options(C.TRACK_TYPE_TEXT))
    }

    fun release() {
        seekJob?.cancel()
        cancelJobs()
        player.release()
    }

    private fun open(extraDelay: Long = 0) {
        val wait = MOVIE_DELAYS.getOrNull(failures) ?: return
        cancelJobs()
        stop()
        _state.value = PlaybackState.Loading
        openJob = scope.launch {
            delay(wait + extraDelay)
            player.setMediaItem(MediaItem.fromUri(url), resumeMillis)
            opened = true
            player.prepare()
            player.playWhenReady = !_paused.value
        }
    }

    private fun stop() {
        seekJob?.cancel()
        _seekTarget.value = null
        opened = false
        _subtitles.value = emptyList()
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
        // La durata vera serve anche dopo aver fermato il file (film finito o errore).
        knownDuration = durationMillis()
        _state.value = PlaybackState.Playing
        stableJob?.cancel()
        stableJob = scope.launch {
            delay(STABLE_MILLIS)
            failures = 0
        }
    }

    private fun watchStall() {
        _state.value = PlaybackState.Loading
        stableJob?.cancel()
        stallJob?.cancel()
        stallJob = scope.launch {
            delay(STALL_MILLIS)
            onFailure(null)
        }
    }

    private fun onEnded() {
        val duration = durationMillis()
        val position = positionMillis()
        if (duration <= 0 || position >= duration * 0.95) {
            cancelJobs()
            knownDuration = duration
            resumeMillis = maxOf(position, duration)
            _state.value = PlaybackState.Finished
            stop()
        } else {
            onFailure(null)
        }
    }

    private fun onFailure(error: PlaybackException?) {
        val status = (error?.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        // Solo codici di errore: mai URL, che contengono le credenziali.
        Log.i("Lumo", "${if (episode) "episodio" else "film"} $videoId tentativo ${failures + 1}: errore ${error?.errorCodeName ?: "flusso fermo o chiuso"} http=$status")
        // Il punto raggiunto va letto prima di fermare il player.
        resumeMillis = _seekTarget.value ?: positionMillis()
        failures++
        if (failures < MOVIE_DELAYS.size) {
            open()
        } else {
            cancelJobs()
            _state.value = describe(error, status)
            stop()
        }
    }

    private fun describe(error: PlaybackException?, status: Int?): PlaybackState.Failed = when {
        status == 404 -> PlaybackState.Failed(
            if (episode) "Episodio non disponibile" else "Film non disponibile",
            "Il server non ha il file (errore 404). Prova un'altra versione dalla scheda.",
        )
        status != null -> PlaybackState.Failed(
            "Il server ha rifiutato il video ($status)",
            "L'abbonamento consente un solo dispositivo alla volta: chiudi gli altri e riprova.",
        )
        error?.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error?.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> PlaybackState.Failed(
            "Connessione interrotta",
            "Controlla la rete della Fire TV e riprova.",
        )
        error != null && error.errorCode >= PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
            PlaybackState.Failed("Formato non riproducibile", "Prova un'altra versione dalla scheda.")
        else -> PlaybackState.Failed("Il video non risponde", "Riprova tra poco.")
    }

    private companion object {
        val MOVIE_DELAYS = listOf(0L, 1_500L, 3_000L, 5_000L)
        const val STALL_MILLIS = 25_000L
        const val STABLE_MILLIS = 10_000L
        const val SEEK_SETTLE_MILLIS = 700L
        const val END_STOP_MILLIS = 10_000L
    }
}
