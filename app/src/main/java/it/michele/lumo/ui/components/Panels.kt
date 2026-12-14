package it.michele.lumo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * La colonna di sinistra (categorie, menu): un pannello pieno a tutta altezza. Le righe scelte al suo
 * interno usano [it.michele.lumo.ui.theme.SelectedOnPanel], perché il colore solito si confonde.
 */
@Composable
fun SidePanel(title: String, modifier: Modifier = Modifier, width: Dp = 272.dp, compact: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .width(width)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            // Compatto: le voci arrivano più vicine al bordo, con lo stesso margine della barra della Home.
            .padding(start = if (compact) 12.dp else 32.dp, end = if (compact) 8.dp else 12.dp, top = 24.dp, bottom = 20.dp),
    ) {
        // Compatto: il titolo è solo un'etichetta, così ci stanno più voci.
        Text(
            title,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleLarge,
            color = if (compact) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp, bottom = if (compact) 8.dp else 16.dp),
        )
        content()
    }
}

/** Intestazione della colonna di destra: cosa si sta guardando e quanti sono. */
@Composable
fun ContentHeader(title: String, detail: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(detail, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
