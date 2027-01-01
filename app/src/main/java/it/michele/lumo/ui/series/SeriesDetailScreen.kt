package it.michele.lumo.ui.series

import androidx.activity.compose.BackHandler
import it.michele.lumo.ui.theme.ProgressTrack
import it.michele.lumo.ui.components.IconAction
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import it.michele.lumo.data.catalog.EpisodeTitles
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.library.Resume
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Episode
import it.michele.lumo.data.xtream.Series
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.Option
import it.michele.lumo.ui.components.OptionsMenu
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.R
import it.michele.lumo.ui.posters.FavoriteButton
import it.michele.lumo.ui.posters.WatchlistButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.key
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import it.michele.lumo.ui.movies.length
import it.michele.lumo.ui.posters.DetailBackdrop
import it.michele.lumo.ui.posters.Shelf
import it.michele.lumo.ui.posters.TrailerButton
import it.michele.lumo.ui.posters.timecode
import java.util.Locale
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.FlowRow
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.ui.library.SavedActions

/**
 * Scheda della serie: informazioni e pulsante per riprendere, le stagioni in riga, gli episodi e
 * sotto le altre versioni e le serie simili. Menu su un episodio permette di segnarlo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SeriesDetailScreen(
    detail: SeriesDetail,
    catalog: TitleCatalog<Series>,
    progress: Map<String, WatchProgress>,
    lastEpisode: String?,
    actions: SavedActions,
    onSeason: (Int) -> Unit,
    onPlay: (Episode, fromStart: Boolean, fromList: Boolean) -> Unit,
    onMarkWatched: (Episode, upToHere: Boolean) -> Unit,
    onMarkUnwatched: (Episode) -> Unit,
    onOpen: (Series) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    /** Il focus è arrivato sull'episodio chiesto in apertura. */
    onEpisodeShown: () -> Unit,
    /** Solo se la serie è tra i suggeriti: la toglie da lì. */
    onDismiss: (() -> Unit)?,
) {
    val series = detail.series
    val info = detail.info
    val options = { other: Series -> actions.options(Saved(SavedKind.SERIES, other.id)) }
    val mark = { other: Series -> actions.mark(Saved(SavedKind.SERIES, other.id)) }
    // Delle altre serie si sa solo se sono completate.
    val completed = { other: Series ->
        WatchProgress.WATCHED.takeIf { Saved(SavedKind.SERIES, other.id) in actions.library.watched }
    }
    val seasons = remember(info) { info?.seasons.orEmpty() }
    val season = detail.season ?: seasons.firstOrNull()
    val episodes = remember(info, season) { info?.episodes.orEmpty().filter { it.season == season } }

    // Dove rimettere il focus al ritorno dal player o da un'altra scheda.
    val returningRelated = remember { detail.focusedRelated }
    val returningEpisode = remember { detail.focusedEpisode }
    val onEpisode = remember { episodes.any { it.id == returningEpisode } }
    val resume = remember(info, progress, lastEpisode) {
        Resume.of(info?.episodes.orEmpty(), progress, lastEpisode)
    }
    // L'episodio su cui entrare nella riga: l'ultimo a fuoco, altrimenti quello da riprendere.
    var lastFocused by remember { mutableStateOf(returningEpisode) }
    val target = episodes.firstOrNull { it.id == detail.arrivingEpisode }
        ?: episodes.firstOrNull { it.id == lastFocused }
        ?: episodes.firstOrNull { it.id == resume?.episode?.id }
        ?: episodes.firstOrNull()
    val inVersions = detail.versions.any { it.id == returningRelated }
    val inSimilar = !inVersions && detail.similar.any { it.id == returningRelated }
    // Elementi della lista: intestazione, stagioni, episodi, versioni, simili.
    val list = rememberLazyListState(
        remember {
            when {
                inVersions -> 3
                inSimilar -> 3 + if (detail.versions.isEmpty()) 0 else 1
                else -> 0
            }
        },
    )

    val mainFocus = remember { FocusRequester() }
    val relatedFocus = remember { FocusRequester() }
    val episodeFocus = remember { FocusRequester() }
    val seasonFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val showTop = Modifier.onFocusChanged { if (it.hasFocus) scope.launch { list.animateScrollToItem(0) } }
    var menu by remember { mutableStateOf<Episode?>(null) }
    // Appena la scheda compare, Android dà il focus al primo elemento che trova, prima che questo
    // sappia disegnarlo: resterebbe invisibile. Lo riceve quindi un segnaposto, poi passa avanti.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        when {
            inVersions || inSimilar -> relatedFocus
            onEpisode -> episodeFocus
            else -> mainFocus
        }.requestFocus()
        settled = true
    }
    // Gli episodi arrivano dopo la scheda: solo allora si può andare su quello chiesto.
    LaunchedEffect(detail.arrivingEpisode) {
        if (detail.arrivingEpisode == null) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        episodeFocus.requestFocus()
        onEpisodeShown()
    }
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize()) {
        // La locandina di ripiego solo quando si sa che lo sfondo non c'è.
        val fallback = (info?.poster ?: series.icon).takeIf { info != null || detail.error != null }
        DetailBackdrop(info?.backdrop, fallback)
        Box(Modifier.size(1.dp).focusProperties { canFocus = !settled }.focusable())
        // In verticale si scorre solo per ciò che non si vede: di norma la TV porterebbe la riga a
        // fuoco più in alto, togliendo il titolo. Nelle righe orizzontali resta il comportamento solito.
        val horizontal = LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides OnlyIfHidden) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 24.dp)) {
            item(key = "header") {
                Header(
                    detail = detail,
                    catalog = catalog,
                    resume = resume,
                    actions = actions,
                    mainFocus = mainFocus,
                    onPlay = onPlay,
                    onRetry = onRetry,
                    onBack = onBack,
                    onDismiss = onDismiss,
                    // Tornando sui pulsanti si rivede anche il titolo.
                    onFocused = { scope.launch { list.animateScrollToItem(0) } },
                )
            }
            item(key = "seasons") {
                CompositionLocalProvider(LocalBringIntoViewSpec provides horizontal) {
                // La linea separa le azioni sulla serie dalla scelta degli episodi.
                if (seasons.isNotEmpty()) {
                    Box(
                        Modifier.padding(start = 48.dp, end = 48.dp, top = 12.dp).fillMaxWidth().height(1.dp)
                            .background(ProgressTrack),
                    )
                }
                if (seasons.size > 1) {
                    val selected = seasons.indexOf(season).coerceAtLeast(0)
                    LazyRow(
                        state = rememberLazyListState((selected - 2).coerceAtLeast(0)),
                        // Entrando nella riga si va sulla stagione a schermo, non su quella più vicina.
                        modifier = showTop.fillMaxWidth().padding(top = 6.dp).focusRestorer(seasonFocus).focusGroup(),
                        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(seasons, key = { it }) { number ->
                            val inSeason = info?.episodes.orEmpty().filter { it.season == number }
                            SeasonTab(
                                "Stagione $number" + if (inSeason.all { progress[it.id]?.finished == true }) "  ✓" else "",
                                selected = number == season,
                                onClick = { onSeason(number) },
                                modifier = (if (number == season) Modifier.focusRequester(seasonFocus) else Modifier)
                                    .onFocusChanged { if (it.isFocused) onSeason(number) },
                            )
                        }
                    }
                } else if (episodes.isNotEmpty()) {
                    Text(
                        "Episodi",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 48.dp, top = 12.dp),
                    )
                }
                }
            }
            item(key = "episodes") {
                CompositionLocalProvider(LocalBringIntoViewSpec provides horizontal) {
                if (target != null) {
                    Column {
                        // Ogni stagione ha la sua riga, che parte dall'episodio su cui entrare.
                        key(season) {
                            LazyRow(
                                state = rememberLazyListState((episodes.indexOf(target) - 1).coerceAtLeast(0)),
                                modifier = showTop.fillMaxWidth().focusRestorer(episodeFocus).focusGroup(),
                                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                itemsIndexed(episodes, key = { _, it -> it.id }) { index, episode ->
                                    EpisodeCard(
                                        series = series,
                                        episode = episode,
                                        fallbackImage = info?.poster ?: series.icon,
                                        progress = progress[episode.id],
                                        onClick = { onPlay(episode, false, true) },
                                        modifier = (if (episode.id == target.id) Modifier.focusRequester(episodeFocus) else Modifier)
                                            .onFocusChanged { if (it.isFocused) lastFocused = episode.id }
                                            // Agli estremi il focus non deve scappare in diagonale.
                                            .focusProperties {
                                                if (index == 0) left = FocusRequester.Cancel
                                                if (index == episodes.lastIndex) right = FocusRequester.Cancel
                                            }
                                            .onPreviewKeyEvent { event ->
                                                if (event.key != Key.Menu) return@onPreviewKeyEvent false
                                                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                                                    menu = episode
                                                }
                                                true
                                            },
                                    )
                                }
                            }
                        }
                        // Nel riquadro il titolo è tagliato: qui sta per intero, con la trama.
                        Column(
                            Modifier.padding(horizontal = 48.dp).height(56.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                "${target.number}. ${EpisodeTitles.clean(target.name, series.name, target.number)}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            target.plot?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                }
            }
            if (detail.versions.isNotEmpty()) {
                item(key = "versions") {
                    CompositionLocalProvider(LocalBringIntoViewSpec provides horizontal) {
                        Shelf("Altre versioni", detail.versions, returningRelated.takeIf { inVersions }, relatedFocus, onOpen, catalog::quality, options, mark, completed)
                    }
                }
            }
            if (detail.similar.isNotEmpty()) {
                item(key = "similar") {
                    CompositionLocalProvider(LocalBringIntoViewSpec provides horizontal) {
                        Shelf("Potrebbe piacerti anche", detail.similar, returningRelated.takeIf { inSimilar }, relatedFocus, onOpen, catalog::quality, options, mark, completed)
                    }
                }
            }
        }
        }
    }

    menu?.let { episode ->
        val watched = progress[episode.id]?.finished == true
        OptionsMenu(
            title = "E${episode.number} · ${EpisodeTitles.clean(episode.name, series.name, episode.number)}",
            options = listOfNotNull(
                Option("Riproduci dall'inizio") { onPlay(episode, true, true) },
                Option(if (watched) "Segna come non visto" else "Segna come visto") {
                    if (watched) onMarkUnwatched(episode) else onMarkWatched(episode, false)
                },
                if (watched) null else Option("Segna come visti fino a qui") { onMarkWatched(episode, true) },
            ),
            onChoose = { it.action() },
            onClose = { menu = null },
        )
    }
}

/** Scorre del minimo, e solo se l'elemento a fuoco non è tutto a schermo. */
@OptIn(ExperimentalFoundationApi::class)
private val OnlyIfHidden = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
        offset < 0 -> offset
        offset + size > containerSize -> minOf(offset, offset + size - containerSize)
        else -> 0f
    }
}

@Composable
private fun Header(
    detail: SeriesDetail,
    catalog: TitleCatalog<Series>,
    resume: Resume?,
    actions: SavedActions,
    mainFocus: FocusRequester,
    onPlay: (Episode, fromStart: Boolean, fromList: Boolean) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onDismiss: (() -> Unit)?,
    onFocused: () -> Unit,
) {
    val series = detail.series
    val info = detail.info
    val saved = Saved(SavedKind.SERIES, series.id)
    val (title, titleYear) = remember(series.name) { MovieTitles.split(series.name) }
    Column(
        Modifier.padding(horizontal = 48.dp).heightIn(min = 196.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 640.dp),
        )
        val rating = info?.rating ?: series.rating
        val seasons = info?.seasons?.size ?: 0
        val facts = listOfNotNull(
            (info?.releaseDate ?: series.releaseDate)?.let(MovieTitles::year) ?: titleYear,
            info?.genre ?: series.genre,
            when {
                seasons == 1 -> "1 stagione"
                seasons > 1 -> "$seasons stagioni"
                else -> null
            },
            rating.takeIf { it > 0 }?.let { "★ " + String.format(Locale.ITALY, "%.1f", it) },
            catalog.quality(series),
        )
        if (facts.isNotEmpty()) {
            Text(
                facts.joinToString("   ·   "),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                info != null -> {
                    (info.plot ?: series.plot)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (info.episodes.isEmpty()) Text("Nessun episodio disponibile.")
                    // Su una riga: sotto devono starci stagioni ed episodi.
                    val credits = listOfNotNull(info.director?.let { "Regia: $it" }, info.cast?.let { "Cast: $it" })
                    if (credits.isNotEmpty()) {
                        Text(
                            credits.joinToString("   ·   "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                detail.error != null -> Text(
                    "Episodi non disponibili. ${detail.error.title}: ${detail.error.hint}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        FlowRow(
            Modifier.padding(top = 8.dp).focusGroup().onFocusChanged { if (it.hasFocus) onFocused() },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Sempre lo stesso pulsante, cambia solo la scritta: il focus non si perde.
            LumoButton(
                text = when {
                    resume != null -> resumeLabel(resume)
                    info != null -> "Torna alle serie"
                    detail.error != null -> "Riprova"
                    else -> "Carico gli episodi…"
                },
                onClick = {
                    when {
                        resume != null -> onPlay(resume.episode, false, false)
                        info != null -> onBack()
                        detail.error != null -> onRetry()
                    }
                },
                modifier = Modifier.focusRequester(mainFocus),
                icon = R.drawable.ic_play.takeIf { resume != null },
            )
            if (resume?.kind == Resume.Kind.CONTINUE) {
                IconAction(R.drawable.ic_replay, "Dall'inizio", { onPlay(resume.episode, true, false) })
            }
            info?.trailer?.let { TrailerButton(it) }
            WatchlistButton(actions.inWatchlist(saved)) { actions.toggleWatchlist(saved) }
            FavoriteButton(actions.isFavorite(saved)) { actions.toggleFavorite(saved) }
            if (onDismiss != null) {
                IconAction(R.drawable.ic_hide, "Non mi interessa", {
                    // Il pulsante sparisce: il focus passa prima a quello principale.
                    mainFocus.requestFocus()
                    onDismiss()
                }, Modifier.padding(start = 24.dp))
            }
        }
    }
}

private fun resumeLabel(resume: Resume): String {
    val code = "S${resume.episode.season} E${resume.episode.number}"
    return when (resume.kind) {
        Resume.Kind.START -> "Guarda $code"
        Resume.Kind.CONTINUE -> "Riprendi $code da ${timecode(resume.startMillis)}"
        Resume.Kind.NEXT -> "Prossimo: $code"
        Resume.Kind.AGAIN -> "Rivedi da $code"
    }
}

/** Stagioni come schede: quella a schermo è sottolineata; con il focus diventa avorio. */
@Composable
private fun SeasonTab(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.height(32.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (selected) colors.onSurface else colors.onSurfaceVariant,
            focusedContainerColor = colors.primary,
            focusedContentColor = colors.onPrimary,
        ),
    ) {
        Column(
            Modifier.fillMaxHeight().width(IntrinsicSize.Max).padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Box(
                Modifier.padding(bottom = 3.dp).fillMaxWidth().height(3.dp)
                    .background(if (selected) LocalContentColor.current else Color.Transparent, RoundedCornerShape(2.dp)),
            )
        }
    }
}

/** Riquadro di un episodio: immagine, titolo, durata. Con il focus ha il bordo avorio, come nella Home. */
@Composable
private fun EpisodeCard(
    series: Series,
    episode: Episode,
    fallbackImage: String?,
    progress: WatchProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.width(196.dp).height(158.dp),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, colors.primary), shape = shape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = colors.surface,
            contentColor = colors.onSurface,
            focusedContainerColor = colors.surface,
            focusedContentColor = colors.onSurface,
        ),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(104.dp)) {
                // La locandina sta sotto: si vede se l'immagine dell'episodio manca o non si carica.
                listOfNotNull(fallbackImage, episode.image).forEach {
                    AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                if (progress?.resumable == true) {
                    ProgressLine(progress.fraction, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
                }
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "${episode.number}. ${EpisodeTitles.clean(episode.name, series.name, episode.number)}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val facts = listOfNotNull(
                    episode.durationSeconds?.let(::length),
                    "✓ Visto".takeIf { progress?.finished == true },
                )
                if (facts.isNotEmpty()) {
                    Text(
                        facts.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
