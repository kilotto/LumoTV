package it.michele.lumo.ui.live

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.michele.lumo.data.DeviceSettings
import it.michele.lumo.data.catalog.ChannelLabel
import it.michele.lumo.data.catalog.Guide
import it.michele.lumo.data.catalog.GuideGrid
import it.michele.lumo.data.catalog.LiveCatalog
import it.michele.lumo.data.isOnline
import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.data.xtream.CatalogCache
import it.michele.lumo.data.xtream.XtreamClient
import it.michele.lumo.data.xtream.XtreamCredentials
import it.michele.lumo.data.xtream.XtreamError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Valore di [LiveState.playing] quando il canale in visione non è nella categoria che si sfoglia. */
const val NOT_LISTED = -1

data class LiveState(
    val catalog: LiveCatalog? = null,
    val error: XtreamError? = null,
    val categoryId: String = LiveCatalog.ALL_ID,
    /** Ultimo canale scelto: la lista si riapre lì, senza avviarlo. */
    val lastChannelId: Int? = null,
    /** Valorizzato mentre si guarda: indice nella categoria scelta. */
    val playing: Int? = null,
    /** Il canale in visione: resta anche se si sfoglia un'altra categoria ([playing] vale allora [NOT_LISTED]). */
    val watching: Channel? = null,
    /** Con [playing] valorizzato: false = anteprima accanto alla lista, true = schermo intero. */
    val fullscreen: Boolean = false,
    /** Guida TV aperta, da sola o sopra il player. */
    val guide: GuideState? = null,
    val replay: ReplayState? = null,
    /** Programma in onda e successivi dei canali già visitati. */
    val epg: Map<Int, List<Programme>> = emptyMap(),
    /** Numeri dei canali preferiti, dal più recente. */
    val favorites: List<Int> = emptyList(),
    /** Impostazione del dispositivo. */
    val hideSuperHigh: Boolean = false,
    val hideAdult: Boolean = true,
    /** Canali nascosti dall'utente. */
    val hidden: Set<Int> = emptySet(),
    val hiddenCategories: Set<String> = emptySet(),
) {
    val channels: List<Channel>
        get() = when {
            catalog == null -> emptyList()
            categoryId == LiveCatalog.FAVORITES_ID -> favorites.mapNotNull(catalog::channel)
            else -> catalog.channels(categoryId)
        }
}

/** [programmes] è null mentre si carica; [focus] è l'inizio del programma scelto. */
/**
 * La guida a griglia: i canali sono quelli della categoria al momento dell'apertura. Il focus è la riga
 * [row] all'ora [cursor]; [window] è l'inizio del tempo a schermo (vedi [GuideGrid]).
 */
data class GuideState(
    val channels: List<Channel>,
    val row: Int,
    val cursor: Long,
    val window: Long,
    /** Le righe arrivate; quelle che mancano sono ancora da caricare. */
    val rows: Map<Int, GuideRow> = emptyMap(),
) {
    val channel: Channel get() = channels[row]
}

sealed interface GuideRow {
    data class Loaded(val programmes: List<Programme>) : GuideRow
    data class Failed(val error: XtreamError) : GuideRow
}

/** [startMillis] è il punto da cui ripartire, dall'inizio del programma. */
data class ReplayState(val channel: Channel, val programme: Programme, val startMillis: Long = 0)

class LiveViewModel(application: Application) : AndroidViewModel(application) {
    private val client = XtreamClient(cache = CatalogCache(application))
    private val preferences = application.getSharedPreferences("live", Context.MODE_PRIVATE)
    private val settings = DeviceSettings(application)
    private var credentials: XtreamCredentials? = null
    private var job: Job? = null
    private var rebuildJob: Job? = null
    /** Guide complete già scaricate, con l'ora: riaprendo la griglia non si richiedono. */
    private val guideCache = mutableMapOf<Int, Pair<Long, List<Programme>>>()
    /** La guida chiede una cosa alla volta, come il catalogo. */
    private val epgLock = Mutex()
    private val epgFetched = mutableMapOf<Int, Long>()

    /** Ciò che ha mandato il server: serve a rifare il catalogo quando cambia un'impostazione. */
    private var source: Pair<List<Category>, List<Channel>>? = null

    private val _state = MutableStateFlow(
        LiveState(hideSuperHigh = settings.hideSuperHigh, hideAdult = settings.hideAdult, hidden = settings.hiddenChannels,
            hiddenCategories = settings.hiddenCategories,
        ),
    )
    val state: StateFlow<LiveState> = _state.asStateFlow()

    /** Scarica il catalogo una volta per account. Restituisce lo scaricamento, per chi vuole aspettarlo. */
    fun load(account: XtreamCredentials): Job? {
        if (account == credentials) return job
        credentials = account
        epgFetched.clear()
        guideCache.clear()
        _state.value = LiveState(
            categoryId = preferences.getString(KEY_CATEGORY, null) ?: LiveCatalog.ALL_ID,
            lastChannelId = preferences.getInt(KEY_CHANNEL, -1).takeIf { it >= 0 },
            favorites = _state.value.favorites,
            hideSuperHigh = _state.value.hideSuperHigh,
            hideAdult = _state.value.hideAdult,
            hidden = _state.value.hidden,
            hiddenCategories = _state.value.hiddenCategories,
        )
        reload()
        return job
    }

    /**
     * Con i Preferiti a schermo l'elenco cambia sotto il player: il canale in anteprima resta quello,
     * e se è lui a essere tolto l'anteprima si chiude.
     */
    fun setFavorites(ids: List<Int>) = _state.update { state ->
        val next = state.copy(favorites = ids)
        val watched = state.playing?.let { state.channels.getOrNull(it)?.id } ?: return@update next
        val index = next.channels.indexOfFirst { it.id == watched }
        if (index >= 0) next.copy(playing = index) else next.copy(playing = null, fullscreen = false, guide = null)
    }

    /** Dalla Home: il canale a schermo intero, nell'elenco dei preferiti o in quello di tutti. */
    fun watchFromHome(channelId: Int, inFavorites: Boolean) {
        closeGuide()
        selectCategory(if (inFavorites) LiveCatalog.FAVORITES_ID else LiveCatalog.ALL_ID)
        val index = _state.value.channels.indexOfFirst { it.id == channelId }
        if (index < 0) return
        _state.update { it.copy(replay = null) }
        play(index)
        setFullscreen(true)
    }

    /** Dalla Home: un Replay lasciato a metà. */
    fun resumeReplay(channel: Channel, programme: Programme, startMillis: Long) {
        closeGuide()
        _state.update {
            it.copy(
                replay = ReplayState(channel, programme, startMillis),
                playing = null,
                fullscreen = false,
                lastChannelId = channel.id,
            )
        }
    }

    /** La guida dei canali si richiede di nuovo. */
    fun forgetGuide() {
        epgFetched.clear()
        guideCache.clear()
        _state.update { it.copy(epg = emptyMap()) }
    }

    /** [force]: si riscarica dal server anche se la copia salvata è recente. */
    fun reload(force: Boolean = false) {
        val account = credentials ?: return
        job?.cancel()
        source = null
        _state.update { it.copy(catalog = null, error = null, playing = null, fullscreen = false, guide = null, replay = null) }
        job = viewModelScope.launch {
            try {
                if (!getApplication<Application>().isOnline() && !client.hasCached(account, "live")) throw XtreamError.NoNetwork
                // Una richiesta alla volta: alcuni server non ne gradiscono due insieme.
                val categories = client.liveCategories(account, force)
                source = categories to client.liveChannels(account, force)
                buildCatalog()
            } catch (e: XtreamError) {
                _state.update { it.copy(error = e) }
            }
        }
    }

    /** Con 10-20mila canali costa quasi un secondo: mai sul thread dell'interfaccia. */
    @Suppress("UNCHECKED_CAST")
    private suspend fun buildCatalog() {
        val (categories, channels) = source ?: return
        while (true) {
            val filter = _state.value.let { listOf(it.hideSuperHigh, it.hideAdult, it.hidden, it.hiddenCategories) }
            val catalog = withContext(Dispatchers.Default) {
                LiveCatalog.build(
                    categories, channels,
                    hideAdult = filter[1] as Boolean, hideSuperHigh = filter[0] as Boolean,
                    hiddenIds = filter[2] as Set<Int>,
                    hiddenCategoryIds = filter[3] as Set<String>,
                )
            }
            // Impostazione cambiata nel frattempo: si rifà con quella nuova.
            if (filter != _state.value.let { listOf(it.hideSuperHigh, it.hideAdult, it.hidden, it.hiddenCategories) }) continue
            _state.update { state ->
                val known = catalog.categories.any { it.id == state.categoryId }
                state.copy(catalog = catalog, categoryId = if (known) state.categoryId else LiveCatalog.ALL_ID)
            }
            return
        }
    }

    fun setHideSuperHigh(hide: Boolean) = refilter { settings.hideSuperHigh = hide; it.copy(hideSuperHigh = hide) }

    fun setHideAdult(hide: Boolean) = refilter { settings.hideAdult = hide; it.copy(hideAdult = hide) }

    /** Nasconde un canale dagli elenchi (resta nei preferiti). */
    fun hideChannel(id: Int) = refilter {
        val next = it.hidden + id
        settings.hiddenChannels = next
        it.copy(hidden = next)
    }

    fun showChannel(id: Int) = refilter {
        val next = it.hidden - id
        settings.hiddenChannels = next
        it.copy(hidden = next)
    }

    /** Nasconde una categoria dagli elenchi (i suoi canali preferiti restano). */
    fun hideCategory(id: String) = refilter {
        val next = it.hiddenCategories + id
        settings.hiddenCategories = next
        it.copy(hiddenCategories = next)
    }

    fun showCategory(id: String) = refilter {
        val next = it.hiddenCategories - id
        settings.hiddenCategories = next
        it.copy(hiddenCategories = next)
    }

    fun showAllCategories() = refilter { settings.hiddenCategories = emptySet(); it.copy(hiddenCategories = emptySet()) }

    fun showAllChannels() = refilter { settings.hiddenChannels = emptySet(); it.copy(hidden = emptySet()) }

    /** Cambia un filtro e rifà il catalogo; durante lo scaricamento lo farà alla fine con il filtro nuovo. */
    private fun refilter(change: (LiveState) -> LiveState) {
        backToList()
        _state.update(change)
        if (_state.value.catalog != null) {
            rebuildJob?.cancel()
            rebuildJob = viewModelScope.launch { buildCatalog() }
        }
    }

    /** Le versioni dello stesso canale (HD, FHD…) tra quelle in elenco. Costa: lontano dal thread dell'interfaccia. */
    suspend fun variantsOf(channel: Channel): List<Channel> = withContext(Dispatchers.Default) {
        val catalog = _state.value.catalog ?: return@withContext emptyList()
        ChannelLabel.variants(channel, catalog.channels(LiveCatalog.ALL_ID))
    }

    /** Passa a un'altra versione del canale in onda; se non è nella categoria a schermo si va su Tutti i canali. */
    fun switchTo(channelId: Int) {
        var index = _state.value.channels.indexOfFirst { it.id == channelId }
        if (index < 0) {
            selectCategory(LiveCatalog.ALL_ID)
            index = _state.value.channels.indexOfFirst { it.id == channelId }
        }
        if (index >= 0) play(index)
    }

    fun selectCategory(id: String) = _state.update { it.copy(categoryId = id) }

    /** Dall'anteprima: sfoglia un'altra categoria senza fermare il video. */
    fun selectCategoryWhilePlaying(id: String) = _state.update { state ->
        val next = state.copy(categoryId = id)
        val watched = state.watching
        if (state.playing == null || watched == null) return@update next
        val index = next.channels.indexOfFirst { it.id == watched.id }
        next.copy(playing = if (index >= 0) index else NOT_LISTED)
    }

    fun play(index: Int) {
        val channel = _state.value.channels.getOrNull(index) ?: return
        preferences.edit()
            .putInt(KEY_CHANNEL, channel.id)
            .putString(KEY_CATEGORY, _state.value.categoryId)
            .apply()
        _state.update { it.copy(playing = index, watching = channel, lastChannelId = channel.id) }
    }

    /** Canale successivo (+1) o precedente (-1), ricominciando dal capo opposto. */
    fun zap(step: Int) {
        val current = _state.value.playing ?: return
        val size = _state.value.channels.size
        if (size > 0) play(Math.floorMod(current + step, size))
    }

    fun stopPlaying() = _state.update { it.copy(playing = null, fullscreen = false, guide = null) }

    fun setFullscreen(fullscreen: Boolean) = _state.update { it.copy(fullscreen = fullscreen) }

    /** Dopo il tasto Home o lo standby si torna alla lista canali. */
    fun backToList() {
        _state.update { it.copy(playing = null, fullscreen = false, guide = null, replay = null) }
    }

    /** Programma in onda del canale a fuoco. Se non arriva, semplicemente non si mostra. */
    suspend fun loadNowNext(channelId: Int) {
        val account = credentials ?: return
        val now = System.currentTimeMillis() / 1000
        val age = now - (epgFetched[channelId] ?: 0)
        val known = _state.value.epg[channelId]
        if (age < EPG_RETRY_SECONDS) return
        if (age < EPG_FRESH_SECONDS && known != null && Guide.now(known, now) != null) return
        val programmes = epgLock.withLock {
            try {
                client.shortEpg(account, channelId)
            } catch (e: XtreamError) {
                emptyList()
            }
        }
        epgFetched[channelId] = now
        _state.update { it.copy(epg = it.epg + (channelId to programmes)) }
    }

    fun openGuide(index: Int) {
        val channels = _state.value.channels
        val channel = channels.getOrNull(index) ?: return
        val now = System.currentTimeMillis() / 1000
        val rows = channels.mapNotNull { item -> cachedGuide(item.id, now)?.let { item.id to GuideRow.Loaded(it) } }
        _state.update {
            it.copy(
                guide = GuideState(channels, index, now, GuideGrid.window(now, null), rows.toMap()),
                lastChannelId = channel.id,
            )
        }
    }

    /**
     * La guida aperta dalla barra della Home: sulla categoria e sul canale visti per ultimi; se la
     * categoria è vuota (Preferiti senza canali), su tutti.
     */
    fun openGuideFromHome() {
        if (_state.value.channels.isEmpty()) selectCategory(LiveCatalog.ALL_ID)
        val state = _state.value
        openGuide(state.channels.indexOfFirst { it.id == state.lastChannelId }.coerceAtLeast(0))
    }

    /**
     * Dalla guida senza video: un'altra categoria, dalla prima riga e allo stesso orario. Una categoria
     * senza canali (Preferiti vuoti) non si apre.
     */
    fun selectGuideCategory(id: String) {
        val guide = _state.value.guide ?: return
        val before = _state.value.categoryId
        if (id == before) return
        selectCategory(id)
        val channels = _state.value.channels
        if (channels.isEmpty()) {
            selectCategory(before)
            return
        }
        val now = System.currentTimeMillis() / 1000
        val rows = channels.mapNotNull { item -> cachedGuide(item.id, now)?.let { item.id to GuideRow.Loaded(it) } }
        _state.update { it.copy(guide = guide.copy(channels = channels, row = 0, rows = rows.toMap())) }
    }

    private fun cachedGuide(channelId: Int, now: Long): List<Programme>? =
        guideCache[channelId]?.takeIf { now - it.first < EPG_FRESH_SECONDS }?.second

    /** La guida di una riga a schermo. Una richiesta alla volta, come per il resto. */
    suspend fun loadGuideRow(channelId: Int) {
        val account = credentials ?: return
        if (_state.value.guide?.rows?.containsKey(channelId) != false) return
        val row = try {
            if (!getApplication<Application>().isOnline()) throw XtreamError.NoNetwork
            val programmes = epgLock.withLock {
                // Alcuni server non hanno la tabella completa: si ripiega su quella breve.
                val full = try {
                    client.fullEpg(account, channelId)
                } catch (e: XtreamError.InvalidResponse) {
                    emptyList()
                }
                full.ifEmpty { client.shortEpg(account, channelId, limit = 50) }
            }
            guideCache[channelId] = System.currentTimeMillis() / 1000 to programmes
            GuideRow.Loaded(programmes)
        } catch (e: XtreamError) {
            GuideRow.Failed(e)
        }
        _state.update { it.copy(guide = it.guide?.let { guide -> guide.copy(rows = guide.rows + (channelId to row)) }) }
    }

    fun retryGuideRow(channelId: Int) =
        _state.update { it.copy(guide = it.guide?.let { guide -> guide.copy(rows = guide.rows - channelId) }) }

    fun moveGuide(row: Int, cursor: Long, window: Long) =
        _state.update { it.copy(guide = it.guide?.copy(row = row, cursor = cursor, window = window)) }

    fun closeGuide() {
        _state.update { it.copy(guide = null) }
    }

    /** "Guarda in diretta" dalla guida. */
    fun watchGuideChannel() {
        val channel = _state.value.guide?.channel ?: return
        val index = _state.value.channels.indexOfFirst { it.id == channel.id }
        closeGuide()
        if (index >= 0) {
            play(index)
            setFullscreen(true)
        }
    }

    /** La diretta si ferma e parte il Replay; alla fine si torna alla guida. */
    fun startReplay(programme: Programme) {
        val channel = _state.value.guide?.channel ?: return
        startReplay(channel, programme)
    }

    /** Dal player: il programma in onda dall'inizio. */
    fun startReplay(channel: Channel, programme: Programme) {
        _state.update { it.copy(replay = ReplayState(channel, programme), playing = null, fullscreen = false) }
    }

    fun stopReplay() = _state.update { it.copy(replay = null) }

    /** Dopo la fine di un Replay: la puntata successiva della stessa trasmissione, se c'è. */
    suspend fun nextReplay(replay: ReplayState): Programme? {
        val account = credentials ?: return null
        val now = System.currentTimeMillis() / 1000
        val programmes = cachedGuide(replay.channel.id, now) ?: try {
            if (!getApplication<Application>().isOnline()) return null
            val loaded = epgLock.withLock {
                val full = try {
                    client.fullEpg(account, replay.channel.id)
                } catch (e: XtreamError.InvalidResponse) {
                    emptyList()
                }
                full.ifEmpty { client.shortEpg(account, replay.channel.id, limit = 50) }
            }
            guideCache[replay.channel.id] = now to loaded
            loaded
        } catch (e: XtreamError) {
            return null
        }
        return Guide.nextOfSameShow(replay.channel, programmes, replay.programme, now)
    }

    /** Il Replay passa al programma successivo (lo stesso canale). */
    fun continueReplay(programme: Programme) =
        _state.update { state -> state.replay?.let { state.copy(replay = ReplayState(it.channel, programme)) } ?: state }

    private companion object {
        const val KEY_CATEGORY = "category"
        const val KEY_CHANNEL = "channel"
        const val EPG_RETRY_SECONDS = 300L
        const val EPG_FRESH_SECONDS = 1_800L
    }
}
