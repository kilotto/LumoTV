package it.michele.lumo.ui.posters

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import it.michele.lumo.R
import it.michele.lumo.ui.components.IconAction
import it.michele.lumo.data.library.SavedList
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Title
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import it.michele.lumo.ui.components.Option
import it.michele.lumo.ui.components.OptionsMenu
import it.michele.lumo.ui.components.onMenuKey

/** Pezzi comuni alle schede di film e serie. */

/**
 * Immagine di sfondo a tutto schermo, scurita a sinistra e in basso dove stanno le scritte. Se il
 * fornitore non la manda c'è la locandina a destra, che sfuma nel fondo.
 */
@Composable
fun BoxScope.DetailBackdrop(address: String?, poster: String?) {
    val background = MaterialTheme.colorScheme.background
    if (address != null) {
        AsyncImage(address, null, Modifier.fillMaxSize().alpha(0.55f), contentScale = ContentScale.Crop)
        Box(
            Modifier.fillMaxSize()
                .background(Brush.horizontalGradient(0.2f to background, 1f to background.copy(alpha = 0.25f))),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 0.85f to background)))
    } else if (poster != null) {
        Box(Modifier.align(Alignment.CenterEnd).width(360.dp).fillMaxHeight()) {
            AsyncImage(poster, null, Modifier.fillMaxSize().alpha(0.55f), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to background, 0.7f to Color.Transparent)))
        }
    }
}

@Composable
fun Credit(label: String, value: String) {
    Text(
        "$label: $value",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/* Le azioni secondarie delle schede: tonde, col nome che compare a fuoco. L'icona dice lo stato. */

@Composable
fun FavoriteButton(favorite: Boolean, onClick: () -> Unit) {
    val icon = if (favorite) R.drawable.ic_heart else R.drawable.ic_heart_outline
    IconAction(icon, if (favorite) "Preferito" else "Preferiti", onClick)
}

@Composable
fun WatchlistButton(inWatchlist: Boolean, onClick: () -> Unit) {
    IconAction(if (inWatchlist) R.drawable.ic_bookmark else R.drawable.ic_bookmark_outline, "Da vedere", onClick)
}

/** Solo nella scheda dei film: le serie si segnano episodio per episodio. */
@Composable
fun WatchedButton(watched: Boolean, onClick: () -> Unit) {
    if (watched) {
        IconAction(R.drawable.ic_eye_check, "Visto", onClick)
    } else {
        IconAction(R.drawable.ic_eye, "Segna come visto", onClick)
    }
}

/** Riga di locandine che scorre in orizzontale. [focusId] è il titolo su cui rimettere il focus. */
@Composable
fun <T : Title> Shelf(
    title: String,
    titles: List<T>,
    focusId: Int?,
    focus: FocusRequester,
    onOpen: (T) -> Unit,
    quality: (T) -> String?,
    /** Voci del tasto Menu su una locandina. */
    options: (T) -> List<Option>,
    mark: (T) -> SavedList?,
    /** La spunta di visto (o la barra di dove si è arrivati), come nella griglia. */
    progress: (T) -> WatchProgress?,
) {
    var menu by remember { mutableStateOf<Pair<T, List<Option>>?>(null) }
    menu?.let { (item, shown) ->
        OptionsMenu(item.name, shown, onChoose = { it.action() }, onClose = { menu = null })
    }
    val index = titles.indexOfFirst { it.id == focusId }
    val state = rememberLazyListState(index.coerceAtLeast(0))
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 48.dp))
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth().height(244.dp).focusGroup(),
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(titles, key = { it.id }) { item ->
                Box(Modifier.width(120.dp)) {
                    PosterCard(
                        item = item,
                        progress = progress(item),
                        quality = quality(item),
                        mark = mark(item),
                        onClick = { onOpen(item) },
                        modifier = (if (item.id == focusId) Modifier.focusRequester(focus) else Modifier)
                            .onMenuKey { menu = item to options(item) },
                        // Più grande e staccato: la locandina a fuoco si ingrandisce verso il titolo.
                        captionStyle = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                        captionGap = 14.dp,
                    )
                }
            }
        }
    }
}

/** "1:02:03" o "02:03". */
internal fun timecode(millis: Long): String {
    val seconds = millis / 1000
    val minutes = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$minutes" else minutes
}
