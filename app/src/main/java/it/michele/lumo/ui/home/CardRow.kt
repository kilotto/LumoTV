package it.michele.lumo.ui.home

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import it.michele.lumo.ui.components.onMenuKey
import it.michele.lumo.ui.posters.PosterTile

/** Una riga di riquadri. Menu apre le voci; sui riquadri larghi (canali) anche tenere premuto OK. */
@Composable
fun CardRow(
    row: HomeRow,
    state: LazyListState,
    onClick: (HomeCard) -> Unit,
    onMenu: (HomeCard) -> Unit,
    cardModifier: (index: Int, card: HomeCard) -> Modifier,
    horizontalPadding: Dp = 48.dp,
    posterWidth: Dp = 120.dp,
    wideWidth: Dp = 152.dp,
) {
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().focusGroup(),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(row.cards, key = { _, card -> card.key }) { index, card ->
            Box(Modifier.width(if (row.wide) wideWidth else posterWidth)) {
                PosterTile(
                    name = card.title,
                    image = card.image,
                    subtitle = card.subtitle,
                    rating = card.rating,
                    quality = card.quality,
                    isNew = card.isNew,
                    progress = card.progress,
                    mark = card.mark,
                    logo = card.logo,
                    aspect = if (row.wide) 16f / 9f else 2f / 3f,
                    captionStyle = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                    captionGap = 12.dp,
                    onClick = { onClick(card) },
                    onLongClick = if (row.wide) ({ onMenu(card) }) else null,
                    modifier = cardModifier(index, card).onMenuKey { onMenu(card) },
                )
            }
        }
    }
}
