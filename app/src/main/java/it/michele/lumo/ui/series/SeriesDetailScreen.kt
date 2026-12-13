package it.michele.lumo.ui.series

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.window.Dialog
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
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.TvRow
import it.michele.lumo.ui.movies.length
import it.michele.lumo.ui.posters.Credit
import it.michele.lumo.ui.posters.DetailBackdrop
import it.michele.lumo.ui.posters.DetailPoster
import it.michele.lumo.ui.posters.Shelf
import it.michele.lumo.ui.posters.timecode
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Scheda della serie: informazioni e pulsante per riprendere, le stagioni in riga, gli episodi e
 * sotto le altre versioni e le serie simili. Menu su un episodio permette di segnarlo.
 */
@Composable
fun SeriesDetailScreen(
    detail: SeriesDetail,
    catalog: TitleCatalog<Series>,
    progress: Map<String, WatchProgress>,
    lastEpisode: String?,
    onSeason: (Int) -> Unit,
    onPlay: (Episode, fromStart: Boolean, fromList: Boolean) -> Unit,
    onMarkWatched: (Episode, upToHere: Boolean) -> Unit,
    onMarkUnwatched: (Episode) -> Unit,
    onOpen: (Series) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val series = detail.series
    val info = detail.info
    val seasons = remember(info) { info?.seasons.orEmpty() }
    val season = detail.season ?: seasons.firstOrNull()
    val episodes = remember(info, season) { info?.episodes.orEmpty().filter { it.season == season } }

    // Dove rimettere il focus al ritorno dal player o da un'altra scheda.
    val returningRelated = remember { detail.focusedRelated }
    val returningEpisode = remember { detail.focusedEpisode }
    val episodeIndex = remember { episodes.indexOfFirst { it.id == returningEpisode } }
    val inVersions = detail.versions.any { it.id == returningRelated }
    val inSimilar = !inVersions && detail.similar.any { it.id == returningRelated }
    // Elementi della lista: intestazione, stagioni, episodi, versioni, simili.
    val list = rememberLazyListState(
        remember {
            val after = 2 + episodes.size
            when {
                inVersions -> after
                inSimilar -> after + if (detail.versions.isEmpty()) 0 else 1
                episodeIndex >= 0 -> 1 + episodeIndex
                else -> 0
            }
        },
    )

    val mainFocus = remember { FocusRequester() }
    val relatedFocus = remember { FocusRequester() }
    val episodeFocus = remember { FocusRequester() }
    val seasonFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf<Episode?>(null) }
    // Appena la scheda compare, Android dà il focus al primo elemento che trova, prima che questo
    // sappia disegnarlo: resterebbe invisibile. Lo riceve quindi un segnaposto, poi passa avanti.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        when {
            inVersions || inSimilar -> relatedFocus
            episodeIndex >= 0 -> episodeFocus
            else -> mainFocus
        }.requestFocus()
        settled = true
    }
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize()) {
        DetailBackdrop(info?.backdrop)
        Box(Modifier.size(1.dp).focusProperties { canFocus = !settled }.focusable())
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 32.dp)) {
            item(key = "header") {
                Header(
                    detail = detail,
                    catalog = catalog,
                    progress = progress,
                    lastEpisode = lastEpisode,
                    mainFocus = mainFocus,
                    onPlay = onPlay,
                    onRetry = onRetry,
                    onBack = onBack,
                    // Tornando sui pulsanti si rivede anche il titolo.
                    onFocused = { scope.launch { list.animateScrollToItem(0) } },
                )
            }
            item(key = "seasons") {
                if (seasons.size > 1) {
                    val selected = seasons.indexOf(season).coerceAtLeast(0)
                    LazyRow(
                        state = rememberLazyListState((selected - 2).coerceAtLeast(0)),
                        // Entrando nella riga si va sulla stagione a schermo, non su quella più vicina.
                        modifier = Modifier.fillMaxWidth().padding(top = 20.dp).focusRestorer(seasonFocus).focusGroup(),
                        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(seasons, key = { it }) { number ->
                            TvRow(
                                onClick = { onSeason(number) },
                                selected = number == season,
                                modifier = (if (number == season) Modifier.focusRequester(seasonFocus) else Modifier)
                                    .onFocusChanged { if (it.isFocused) onSeason(number) },
                            ) {
                                Text("Stagione $number")
                                val inSeason = info?.episodes.orEmpty().filter { it.season == number }
                                if (inSeason.all { progress[it.id]?.finished == true }) Text("✓")
                            }
                        }
                    }
                } else if (episodes.isNotEmpty()) {
                    Text(
                        "Episodi",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 48.dp, top = 20.dp),
                    )
                }
            }
            items(episodes, key = { "episode:${it.id}" }) { episode ->
                EpisodeRow(
                    series = series,
                    episode = episode,
                    fallbackImage = info?.poster ?: series.icon,
                    progress = progress[episode.id],
                    onClick = { onPlay(episode, false, true) },
                    modifier = (if (episode.id == returningEpisode) Modifier.focusRequester(episodeFocus) else Modifier)
                        .padding(horizontal = 40.dp, vertical = 2.dp)
                        .onPreviewKeyEvent { event ->
                            if (event.key != Key.Menu) return@onPreviewKeyEvent false
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) menu = episode
                            true
                        },
                )
            }
            if (detail.versions.isNotEmpty()) {
                item(key = "versions") {
                    Shelf("Altre versioni", detail.versions, returningRelated.takeIf { inVersions }, relatedFocus, onOpen, catalog::quality)
                }
            }
            if (detail.similar.isNotEmpty()) {
                item(key = "similar") {
                    Shelf("Potrebbe piacerti anche", detail.similar, returningRelated.takeIf { inSimilar }, relatedFocus, onOpen, catalog::quality)
                }
            }
        }
    }

    menu?.let { episode ->
        EpisodeMenu(
            title = "E${episode.number} · ${EpisodeTitles.clean(episode.name, series.name, episode.number)}",
            watched = progress[episode.id]?.finished == true,
            onPlayFromStart = { onPlay(episode, true, true) },
            onToggle = { watched -> if (watched) onMarkWatched(episode, false) else onMarkUnwatched(episode) },
            onWatchedUpToHere = { onMarkWatched(episode, true) },
            onClose = { menu = null },
        )
    }
}

@Composable
private fun Header(
    detail: SeriesDetail,
    catalog: TitleCatalog<Series>,
    progress: Map<String, WatchProgress>,
    lastEpisode: String?,
    mainFocus: FocusRequester,
    onPlay: (Episode, fromStart: Boolean, fromList: Boolean) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onFocused: () -> Unit,
) {
    val series = detail.series
    val info = detail.info
    val (title, titleYear) = remember(series.name) { MovieTitles.split(series.name) }
    val resume = remember(info, progress, lastEpisode) {
        Resume.of(info?.episodes.orEmpty(), progress, lastEpisode)
    }
    Row(Modifier.padding(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        DetailPoster(info?.poster ?: series.icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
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
                    facts.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.focusGroup().onFocusChanged { if (it.hasFocus) onFocused() },
                horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                )
                if (resume?.kind == Resume.Kind.CONTINUE) {
                    LumoButton("Dall'inizio", { onPlay(resume.episode, true, false) })
                }
            }
            val saved = resume?.let { progress[it.episode.id] }
            if (saved?.resumable == true) ProgressLine(saved.fraction, Modifier.width(240.dp))
            when {
                info != null -> {
                    (info.plot ?: series.plot)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 5, overflow = TextOverflow.Ellipsis)
                    }
                    if (info.episodes.isEmpty()) Text("Nessun episodio disponibile.")
                    info.director?.let { Credit("Regia", it) }
                    info.cast?.let { Credit("Cast", it) }
                }
                detail.error != null -> Text(
                    "Episodi non disponibili. ${detail.error.title}: ${detail.error.hint}",
                    style = MaterialTheme.typography.bodyMedium,
                )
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

@Composable
private fun EpisodeRow(
    series: Series,
    episode: Episode,
    fallbackImage: String?,
    progress: WatchProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvRow(onClick = onClick, modifier = modifier) {
        Box(
            Modifier.size(width = 128.dp, height = 72.dp).clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            val image = episode.image ?: fallbackImage
            if (image != null) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (progress?.resumable == true) {
                ProgressLine(progress.fraction, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
            }
        }
        Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
            // Il colore è quello della riga, che con il focus si inverte.
            if (facts.isNotEmpty()) {
                Text(facts.joinToString("  ·  "), Modifier.alpha(0.75f), style = MaterialTheme.typography.labelSmall)
            }
            episode.plot?.let {
                Text(
                    it,
                    Modifier.alpha(0.75f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Azioni su un episodio. Indietro o Menu chiudono e il focus torna sull'episodio. */
@Composable
private fun EpisodeMenu(
    title: String,
    watched: Boolean,
    onPlayFromStart: () -> Unit,
    onToggle: (watched: Boolean) -> Unit,
    onWatchedUpToHere: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    // La voce non deve cambiare scritta mentre il menu si chiude.
    val wasWatched = remember { watched }
    Dialog(onDismissRequest = onClose) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            focus.requestFocus()
        }
        Column(
            Modifier
                .width(360.dp)
                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                .onPreviewKeyEvent { event ->
                    if (event.key != Key.Menu) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) onClose()
                    true
                }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            fun choose(action: () -> Unit) {
                onClose()
                action()
            }
            TvRow(onClick = { choose(onPlayFromStart) }, modifier = Modifier.focusRequester(focus)) {
                Text("Riproduci dall'inizio")
            }
            TvRow(onClick = { choose { onToggle(!wasWatched) } }) {
                Text(if (wasWatched) "Segna come non visto" else "Segna come visto")
            }
            if (!wasWatched) {
                TvRow(onClick = { choose(onWatchedUpToHere) }) { Text("Segna come visti fino a qui") }
            }
        }
    }
}
