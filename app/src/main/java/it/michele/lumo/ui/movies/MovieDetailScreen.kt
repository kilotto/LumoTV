package it.michele.lumo.ui.movies

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import it.michele.lumo.data.catalog.MovieCatalog
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.ui.components.LumoButton
import it.michele.lumo.ui.components.ProgressLine
import java.util.Locale
import kotlinx.coroutines.launch

/** Scheda del film: informazioni e Riproduci, sotto le altre versioni e i film simili. */
@Composable
fun MovieDetailScreen(
    detail: MovieDetail,
    catalog: MovieCatalog,
    progress: WatchProgress?,
    qualities: Map<Int, String>,
    onPlay: (fromStart: Boolean) -> Unit,
    onOpen: (Movie) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val movie = detail.movie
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
        val backdrop = info?.backdrop
        if (backdrop != null) {
            val background = MaterialTheme.colorScheme.background
            AsyncImage(backdrop, null, Modifier.fillMaxSize().alpha(0.35f), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to background, 1f to background.copy(alpha = 0.3f))))
        }
        Box(Modifier.size(1.dp).focusProperties { canFocus = !settled }.focusable())
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(vertical = 32.dp)) {
            Row(Modifier.padding(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Box(
                    Modifier.width(180.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    val poster = info?.poster ?: movie.icon
                    if (poster != null) AsyncImage(poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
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
                    Row(
                        Modifier.focusGroup().onFocusChanged {
                            // Tornando sui pulsanti si rivede anche il titolo.
                            if (it.hasFocus) scope.launch { scroll.animateScrollTo(0) }
                        },
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                Shelf("Altre versioni", detail.versions, returning.takeIf { inVersions }, relatedFocus, onOpen, qualityOf)
            }
            if (detail.similar.isNotEmpty()) {
                Shelf("Potrebbe piacerti anche", detail.similar, returning.takeUnless { inVersions }, relatedFocus, onOpen, qualityOf)
            }
        }
    }
}

@Composable
private fun Credit(label: String, value: String) {
    Text(
        "$label: $value",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Riga di locandine che scorre in orizzontale. [focusId] è il film su cui rimettere il focus. */
@Composable
private fun Shelf(
    title: String,
    movies: List<Movie>,
    focusId: Int?,
    focus: FocusRequester,
    onOpen: (Movie) -> Unit,
    quality: (Movie) -> String?,
) {
    val index = movies.indexOfFirst { it.id == focusId }
    val state = rememberLazyListState(index.coerceAtLeast(0))
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 48.dp))
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth().height(244.dp).focusGroup(),
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(movies, key = { it.id }) { movie ->
                Box(Modifier.width(120.dp)) {
                    PosterCard(
                        movie = movie,
                        progress = null,
                        quality = quality(movie),
                        onClick = { onOpen(movie) },
                        modifier = if (movie.id == focusId) Modifier.focusRequester(focus) else Modifier,
                        // Più grande e staccato: la locandina a fuoco si ingrandisce verso il titolo.
                        captionStyle = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                        captionGap = 14.dp,
                    )
                }
            }
        }
    }
}

/** "1 h 58 min". */
private fun length(seconds: Long): String {
    val minutes = seconds / 60
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

/** "1:02:03" o "02:03". */
internal fun timecode(millis: Long): String {
    val seconds = millis / 1000
    val minutes = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$minutes" else minutes
}
