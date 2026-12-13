package it.michele.lumo.ui.movies

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import it.michele.lumo.data.xtream.Movie
import it.michele.lumo.ui.components.ProgressLine
import java.util.Locale

/** Locandina con titolo. Con il focus ha il bordo avorio e si ingrandisce. */
@Composable
fun PosterCard(
    movie: Movie,
    progress: WatchProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** "4K", "FHD", "HD" o "SD"; null se non si sa. */
    quality: String? = null,
    captionStyle: TextStyle = MaterialTheme.typography.labelSmall,
    captionGap: Dp = 8.dp,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Column {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().aspectRatio(2f / 3f),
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
                // Sotto l'immagine: si vede se la locandina manca o non si carica.
                Text(
                    movie.name,
                    modifier = Modifier.padding(8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (movie.icon != null) {
                    AsyncImage(movie.icon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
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
                if (movie.rating > 0) {
                    Text(
                        "★ " + String.format(Locale.ITALY, "%.1f", movie.rating),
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
                        "Visto",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onPrimary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                            .background(colors.primary, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                } else if (progress?.resumable == true) {
                    ProgressLine(progress.fraction, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
                }
            }
        }
        Text(
            movie.name,
            modifier = Modifier.padding(top = captionGap),
            style = captionStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
