package it.michele.lumo.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.ui.theme.ProgressTrack
import it.michele.lumo.ui.theme.SelectedOnPanel

/**
 * Una categoria nel pannello di sinistra, compatta: su una riga, con il numero di elementi. Le voci
 * dell'app hanno un'icona; dopo l'ultima una linea ([divider]) le separa da quelle del fornitore.
 * [modifier] va sulla riga che prende il focus.
 */
@Composable
fun CategoryRow(
    name: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    @DrawableRes icon: Int? = null,
    divider: Boolean = false,
) {
    Column {
        TvRow(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.padding(horizontal = 4.dp),
            selected = selected,
            selectedColor = SelectedOnPanel,
            minHeight = 40.dp,
        ) {
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(14.dp))
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Il colore è quello della riga, che con il focus diventa scuro.
            if (count != null) {
                Text("$count", style = MaterialTheme.typography.labelSmall, color = LocalContentColor.current.copy(alpha = 0.7f))
            }
        }
        if (divider) {
            Box(
                Modifier
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(ProgressTrack),
            )
        }
    }
}
