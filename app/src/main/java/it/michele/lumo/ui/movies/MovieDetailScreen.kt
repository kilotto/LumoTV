package it.michele.lumo.ui.movies

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.data.catalog.TitleCatalog
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.posters.Credit
import it.michele.lumo.ui.posters.DetailBackdrop
import it.michele.lumo.ui.posters.DetailPoster
import it.michele.lumo.ui.posters.Shelf
import it.michele.lumo.ui.posters.TrailerButton
import it.michele.lumo.ui.posters.timecode
import java.util.Locale
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.FlowRow
import it.michele.lumo.data.library.Saved
import it.michele.lumo.data.library.SavedKind
import it.michele.lumo.ui.library.SavedActions

/** Scheda del film: informazioni e Riproduci, sotto le altre versioni e i film simili. */
@Composable
fun MovieDetailScreen(
    detail: MovieDetail,
    catalog: TitleCatalog<Movie>,
    progress: WatchProgress?,
    qualities: Map<Int, String>,
    /** Il punto raggiunto negli altri film delle righe in fondo. */
    progressOf: (Movie) -> WatchProgress?,
    actions: SavedActions,
    onPlay: (fromStart: Boolean) -> Unit,
    onOpen: (Movie) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val movie = detail.movie
    val saved = Saved(SavedKind.MOVIE, movie.id)
    val options = { other: Movie -> actions.options(Saved(SavedKind.MOVIE, other.id)) }
    val mark = { other: Movie -> actions.mark(Saved(SavedKind.MOVIE, other.id)) }
    val info = detail.info
    val (title, titleYear) = remember(movie.name) { MovieTitles.split(movie.name) }
    val playFocus = remember { FocusRequester() }
    val relatedFocus = remember { FocusRequester() }
    val qualityOf = { other: Movie -> qualities[other.id] ?: catalog.quality(other) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val returning = remember { detail.focusedRelated }
    // La riga in cui si trova il film scelto prima: versioni, altrimenti simili.
    val inVersions = detail.versions.any { it.id == returning }
    val hasRelated = inVersions || detail.similar.any { it.id == returning }
    // Appena la scheda compare, Android dà il focus al primo elemento che trova, prima che questo
    // sappia disegnarlo: resterebbe invisibile. Lo riceve quindi un segnaposto, poi passa al pulsante.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(hasRelated) {
        withFrameNanos { }
        withFrameNanos { }
        if (hasRelated) relatedFocus.requestFocus() else playFocus.requestFocus()
        settled = true
    }
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize()) {
        DetailBackdrop(info?.backdrop)
        Box(Modifier.size(1.dp).focusProperties { canFocus = !settled }.focusable())
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(vertical = 32.dp)) {
            Row(Modifier.padding(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                DetailPoster(info?.poster ?: movie.icon)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium)
                    val rating = info?.rating ?: movie.rating
                    val facts = listOfNotNull(
                        info?.releaseDate?.let(MovieTitles::year) ?: titleYear,
                        info?.durationSeconds?.let(::length),
                        info?.genre,
                        rating.takeIf { it > 0 }?.let { "★ " + String.format(Locale.ITALY, "%.1f", it) },
                        MovieTitles.quality(info?.width, info?.height) ?: catalog.quality(movie),
                    )
                    if (facts.isNotEmpty()) {
                        Text(
                            facts.joinToString("  ·  "),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(
                        Modifier.focusGroup().onFocusChanged {
                            // Tornando sui pulsanti si rivede anche il titolo.
                            if (it.hasFocus) scope.launch { scroll.animateScrollTo(0) }
                        },
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (progress?.resumable == true) {
                            LumoButton(
                                "Riprendi da ${timecode(progress.positionMillis)}",
                                { onPlay(false) },
                                Modifier.focusRequester(playFocus),
                            )
                            LumoButton("Dall'inizio", { onPlay(true) })
                        } else {
                            LumoButton("Riproduci", { onPlay(true) }, Modifier.focusRequester(playFocus))
                        }
                        info?.trailer?.let { TrailerButton(it) }
                        LumoButton(if (actions.isFavorite(saved)) "♥ Preferito" else "♡ Preferiti", { actions.toggleFavorite(saved) })
                        LumoButton(if (actions.inWatchlist(saved)) "✓ Da vedere" else "+ Da vedere", { actions.toggleWatchlist(saved) })
                        if (detail.error != null) {
                            LumoButton("Ricarica dettagli", {
                                // Il pulsante sparisce: il focus passa prima a Riproduci.
                                playFocus.requestFocus()
                                onRetry()
                            })
                        }
                    }
                    if (progress?.resumable == true) ProgressLine(progress.fraction, Modifier.width(240.dp))
                    when {
                        info != null -> {
                            info.plot?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
                            }
                            info.director?.let { Credit("Regia", it) }
                            info.cast?.let { Credit("Cast", it) }
                        }
                        detail.error != null -> Text(
                            "Dettagli non disponibili. ${detail.error.title}: ${detail.error.hint}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        else -> Text("Carico i dettagli…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (detail.versions.isNotEmpty()) {
                Shelf("Altre versioni", detail.versions, returning.takeIf { inVersions }, relatedFocus, onOpen, qualityOf, options, mark, progressOf)
            }
            if (detail.similar.isNotEmpty()) {
                Shelf("Potrebbe piacerti anche", detail.similar, returning.takeUnless { inVersions }, relatedFocus, onOpen, qualityOf, options, mark, progressOf)
            }
        }
    }
}

/** "1 h 58 min". */
internal fun length(seconds: Long): String {
    val minutes = seconds / 60
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}
