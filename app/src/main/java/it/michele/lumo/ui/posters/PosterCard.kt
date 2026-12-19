package it.michele.lumo.ui.posters

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.staticCompositionLocalOf
import it.michele.lumo.data.catalog.Newness
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Path
import it.michele.lumo.data.library.SavedList
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import it.michele.lumo.data.library.WatchProgress
import it.michele.lumo.data.xtream.Title
import it.michele.lumo.ui.components.ProgressLine
import java.util.Locale

/** Da quando un film è «nuovo» (secondi Unix); 0 = nessun segno. Lo fornisce la sezione Film. */
val LocalNewSince = staticCompositionLocalOf { Long.MAX_VALUE }

/** Locandina con titolo. */
@Composable
fun PosterCard(
    item: Title,
    progress: WatchProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** "4K", "FHD", "HD" o "SD"; null se non si sa. */
    quality: String? = null,
    captionStyle: TextStyle = MaterialTheme.typography.labelSmall,
    captionGap: Dp = 8.dp,
    /** Cuore se è tra i preferiti, segnalibro se è da vedere. */
    mark: SavedList? = null,
) {
    PosterTile(
        isNew = Newness.isNew(item, LocalNewSince.current),
        name = item.name,
        image = item.icon,
        onClick = onClick,
        modifier = modifier,
        rating = item.rating,
        quality = quality,
        progress = progress,
        mark = mark,
        captionStyle = captionStyle,
        captionGap = captionGap,
    )
}

/**
 * Riquadro con immagine e titolo sotto. Con il focus ha il bordo avorio e si ingrandisce.
 * [logo]: l'immagine è un logo di canale, che si mostra intero.
 */
@Composable
fun PosterTile(
    name: String,
    image: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    rating: Double = 0.0,
    quality: String? = null,
    progress: WatchProgress? = null,
    mark: SavedList? = null,
    logo: Boolean = false,
    aspect: Float = 2f / 3f,
    captionStyle: TextStyle = MaterialTheme.typography.labelSmall,
    captionGap: Dp = 8.dp,
    onLongClick: (() -> Unit)? = null,
    /** Segno «nuovo» davanti al titolo. */
    isNew: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Column {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.fillMaxWidth().aspectRatio(aspect),
            shape = ClickableSurfaceDefaults.shape(shape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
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
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // Il titolo al posto della locandina c'è solo se manca o non si carica: se no, con
                // l'immagine attenuata (titoli visti) si vedrebbe attraverso.
                var failed by remember(image) { mutableStateOf(false) }
                if (image == null || failed) {
                    Text(
                        name,
                        modifier = Modifier.padding(8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (image != null && logo) {
                    // Fondo chiaro e pieno: copre la scritta e fa vedere i loghi scuri.
                    Box(Modifier.fillMaxSize().background(colors.surface).background(Color(0x33FFFFFF)))
                    AsyncImage(image, null, Modifier.fillMaxSize().padding(12.dp), contentScale = ContentScale.Fit)
                } else if (image != null) {
                    // I titoli visti si attenuano; segni e icone sopra restano pieni.
                    AsyncImage(
                        image, null,
                        Modifier.fillMaxSize().alpha(if (progress?.finished == true) WATCHED_ALPHA else 1f),
                        contentScale = ContentScale.Crop,
                        onError = { failed = true },
                    )
                }
                PosterOverlays(quality, rating, mark, progress)
            }
        }
        Row(Modifier.padding(top = captionGap), verticalAlignment = Alignment.CenterVertically) {
            if (isNew) {
                Box(Modifier.padding(end = 6.dp).size(9.dp).background(NEW_DOT, CircleShape))
            }
            Text(
                name,
                style = captionStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val WATCHED_ALPHA = 0.65f

/** Ambra tenue del segno «nuovo»: caldo ma meno vivo dell'arancio della versione Dev. */
private val NEW_DOT = Color(0xFFE0A458)

/** Qualità, segno, voto e avanzamento sopra l'immagine di un riquadro. */
@Composable
fun BoxScope.PosterOverlays(quality: String?, rating: Double, mark: SavedList?, progress: WatchProgress?) {
    val colors = MaterialTheme.colorScheme
    if (quality != null) {
        Text(
            quality,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                .background(Color(0xCC08161F), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
    if (mark != null) SavedMark(mark, Modifier.align(Alignment.TopEnd).padding(6.dp))
    if (rating > 0) {
        Text(
            "★ " + String.format(Locale.ITALY, "%.1f", rating),
            style = MaterialTheme.typography.labelSmall,
            // Fondo scuro: la locandina sotto può essere di qualsiasi colore.
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart)
                // Sopra la barra di avanzamento, se c'è.
                .padding(start = 6.dp, bottom = if (progress?.resumable == true) 10.dp else 6.dp)
                .background(Color(0xCC08161F), RoundedCornerShape(10.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
    if (progress?.finished == true) {
        Text(
            "✓",
            style = MaterialTheme.typography.labelMedium,
            color = colors.onPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                .size(22.dp)
                .background(colors.primary, CircleShape)
                .wrapContentHeight(),
        )
    } else if (progress?.resumable == true) {
        ProgressLine(progress.fraction, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
    }
}

/** Il segno sulla locandina, come nella versione Apple. */
@Composable
private fun SavedMark(mark: SavedList, modifier: Modifier = Modifier) {
    val ivory = MaterialTheme.colorScheme.primary
    Canvas(
        modifier.size(24.dp).background(Color(0xCC08161F), CircleShape).padding(6.dp),
    ) {
        val w = size.width
        val h = size.height
        val shape = Path()
        if (mark == SavedList.FAVORITES) {
            shape.moveTo(w / 2, h * 0.95f)
            shape.cubicTo(-w * 0.35f, h * 0.45f, w * 0.15f, -h * 0.2f, w / 2, h * 0.27f)
            shape.cubicTo(w * 0.85f, -h * 0.2f, w * 1.35f, h * 0.45f, w / 2, h * 0.95f)
        } else {
            shape.moveTo(w * 0.15f, 0f)
            shape.lineTo(w * 0.85f, 0f)
            shape.lineTo(w * 0.85f, h)
            shape.lineTo(w / 2, h * 0.68f)
            shape.lineTo(w * 0.15f, h)
        }
        shape.close()
        drawPath(shape, if (mark == SavedList.FAVORITES) Color(0xFFE5484D) else ivory)
    }
}
