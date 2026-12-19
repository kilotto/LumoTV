package it.michele.lumo.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import it.michele.lumo.R
import it.michele.lumo.data.catalog.Guide
import it.michele.lumo.data.catalog.MovieTitles
import it.michele.lumo.data.xtream.Programme
import it.michele.lumo.ui.components.ProgressLine
import it.michele.lumo.ui.components.clockTime
import it.michele.lumo.ui.components.onMenuKey
import it.michele.lumo.ui.posters.PosterOverlays
import it.michele.lumo.ui.theme.Ivory
import it.michele.lumo.ui.theme.Night
import kotlinx.coroutines.delay

/** Le sezioni della Home: una barra a sinistra. */
@Composable
fun SectionRail(
    current: Section,
    /** L'ora, in fondo alla barra: in alto toglierebbe una riga al contenuto. */
    clock: String,
    currentFocus: FocusRequester,
    tvFocus: FocusRequester,
    onOpen: (Section) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .width(84.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.onPrimary)
            // Dal contenuto si entra sempre da TV.
            .focusProperties { onEnter = { if (requestedFocusDirection == FocusDirection.Left) tvFocus.requestFocus() } }
            .focusGroup()
            // Margine dal bordo: i televisori possono tagliarlo.
            .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(painterResource(R.drawable.ic_mark), contentDescription = "Lumo", Modifier.padding(bottom = 16.dp).size(32.dp))
        Section.entries.forEach { section ->
            if (section == Section.SETTINGS) {
                Spacer(Modifier.weight(1f))
                // Separa le Impostazioni dalle azioni sopra; non prende il focus.
                Box(
                    Modifier.fillMaxWidth(0.6f).height(1.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                )
            }
            RailItem(
                section.railIcon, section.railLabel, section.title,
                onClick = { onOpen(section) },
                modifier = (if (section == current) Modifier.focusRequester(currentFocus) else Modifier)
                    .then(if (section == Section.LIVE) Modifier.focusRequester(tvFocus) else Modifier),
            )
            // Sotto la guida: non è una sezione, riscarica canali, film e serie restando qui.
            if (section == Section.GUIDE) {
                RailItem(R.drawable.ic_refresh, "Aggiorna", "Aggiorna i contenuti", onClick = onRefresh, modifier = Modifier)
            }
        }
        Text(clock, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@get:DrawableRes
private val Section.railIcon: Int
    get() = when (this) {
        Section.LIVE -> R.drawable.ic_tv
        Section.MOVIES -> R.drawable.ic_movie
        Section.SERIES -> R.drawable.ic_series
        Section.SEARCH -> R.drawable.ic_search
        Section.GUIDE -> R.drawable.ic_guide
        Section.SETTINGS -> R.drawable.ic_settings
    }

/** La scritta sotto l'icona; le Impostazioni non ne hanno. */
private val Section.railLabel: String?
    get() = when (this) {
        Section.LIVE -> "TV"
        Section.SERIES -> "Serie"
        Section.SETTINGS -> null
        else -> title
    }

@Composable
private fun RailItem(
    @DrawableRes icon: Int,
    label: String?,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(48.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = colors.onBackground,
            focusedContainerColor = colors.primary,
            focusedContentColor = colors.onPrimary,
        ),
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(painterResource(icon), description, Modifier.size(24.dp))
            if (label != null) {
                // Senza spaziatura tra le lettere: «Aggiorna» deve stare su una riga.
                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Riquadro della Home: con il focus ha il bordo avorio. */
@Composable
private fun ScheduleCard(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier,
    width: Dp,
    height: Dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.width(width).height(height),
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
        Box(Modifier.fillMaxSize(), content = content)
    }
}

@Composable
private fun ScheduleLazyRow(row: HomeRow, state: LazyListState, content: @Composable (HomeCard) -> Unit) {
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().focusGroup(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(row.cards, key = { it.key }) { content(it) }
    }
}

/** Il programma in onda sul canale del riquadro; la guida si chiede solo per quelli a schermo. */
@Composable
private fun onAir(
    card: HomeCard,
    now: Long,
    epg: Map<Int, List<Programme>>,
    loadEpg: suspend (Int) -> Unit,
): Programme? {
    val channelId = card.source?.id ?: return null
    val load by rememberUpdatedState(loadEpg)
    LaunchedEffect(channelId, now / 60) {
        delay(400)
        load(channelId)
    }
    return epg[channelId]?.let { Guide.now(it, now) }
}

private fun passed(programme: Programme, now: Long) =
    (now - programme.start).toFloat() / programme.durationSeconds.coerceAtLeast(1)

@Composable
private fun Logo(card: HomeCard, modifier: Modifier, padding: Dp) {
    Box(modifier.background(Ivory, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
        var loaded by remember(card.image) { mutableStateOf(false) }
        if (!loaded) Text(card.title.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = Night)
        if (card.image != null) {
            AsyncImage(card.image, null, Modifier.fillMaxSize().padding(padding), onSuccess = { loaded = true })
        }
    }
}

/** Altezza comune di Adesso in TV e Continua a guardare; il testo parte alla stessa distanza dal bordo. */
private val ROW_CARD_HEIGHT = 108.dp
/** Adesso in TV: logo da 72 dp con 10 dp attorno, nient'altro. */
private val NOW_CARD_HEIGHT = 92.dp
private val LOGO_SIZE = 72.dp
/** Colonna di locandina in Continua a guardare: 10 + logo + 12, come i testi di Adesso in TV. */
private val LOGO_COLUMN = 94.dp - 10.dp

/** «Adesso in TV» senza canali: un invito, non selezionabile (il focus salta alla riga dopo). */
@Composable
fun NowHint(text: String) {
    Box(
        Modifier.padding(horizontal = 24.dp, vertical = 10.dp).fillMaxWidth().height(64.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** «Adesso in TV»: riquadri grandi con il programma, l'orario e quanto ne è passato. */
@Composable
fun NowRow(
    row: HomeRow,
    state: LazyListState,
    now: Long,
    epg: Map<Int, List<Programme>>,
    loadEpg: suspend (Int) -> Unit,
    onClick: (HomeCard) -> Unit,
    onMenu: (HomeCard) -> Unit,
    cardModifier: (HomeCard) -> Modifier,
) {
    ScheduleLazyRow(row, state) { card ->
        NowCard(card, now, epg, loadEpg, { onClick(card) }, { onMenu(card) }, cardModifier(card))
    }
}

/** Il riquadro di un canale con programma, orario e avanzamento; lo usano anche i risultati della Ricerca. */
@Composable
fun NowCard(
    card: HomeCard,
    now: Long,
    epg: Map<Int, List<Programme>>,
    loadEpg: suspend (Int) -> Unit,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 280.dp,
    height: Dp = NOW_CARD_HEIGHT,
    logoHeight: Dp = 112.dp,
    /** Logo sopra e testi sotto (la Ricerca, con riquadri stretti); se no logo a sinistra e testi a destra. */
    stacked: Boolean = false,
) {
    val programme = onAir(card, now, epg, loadEpg)
    ScheduleCard(onClick, onMenu, modifier.onMenuKey(onMenu), width = width, height = height) {
        if (!stacked) {
            Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Logo(card, Modifier.align(Alignment.CenterVertically).size(LOGO_SIZE), 8.dp)
                // Titolo e orario in alto, avanzamento in basso (come in Continua a guardare). La barra sta nella
                // colonna dei testi: non passa sotto il logo.
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            programme?.title ?: card.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            programme?.let { "${card.title}   ${clockTime(it.start)} – ${clockTime(it.stop)}" } ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (programme != null) ProgressLine(passed(programme, now), Modifier.fillMaxWidth())
                }
            }
        } else Column {
            Logo(card, Modifier.padding(start = 6.dp, top = 6.dp, end = 6.dp).fillMaxWidth().height(logoHeight), 12.dp)
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    programme?.title ?: card.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    programme?.let { "${card.title}   ${clockTime(it.start)} – ${clockTime(it.stop)}" } ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (programme != null) ProgressLine(passed(programme, now), Modifier.fillMaxWidth())
            }
        }
    }
}

/** Continua a guardare: locandina piccola con accanto dove si è arrivati. */
@Composable
fun ResumeRow(
    row: HomeRow,
    state: LazyListState,
    onClick: (HomeCard) -> Unit,
    onMenu: (HomeCard) -> Unit,
    cardModifier: (HomeCard) -> Modifier,
) {
    ScheduleLazyRow(row, state) { card ->
        ScheduleCard(
            { onClick(card) }, null,
            cardModifier(card).onMenuKey { onMenu(card) },
            width = 280.dp, height = ROW_CARD_HEIGHT,
        ) {
            Row {
                Box(Modifier.width(LOGO_COLUMN).fillMaxHeight()) {
                    if (card.logo) {
                        Logo(card, Modifier.fillMaxSize(), 8.dp)
                    } else {
                        AsyncImage(card.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    PosterOverlays(card.quality, 0.0, card.mark, null)
                }
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        if (card.logo) card.title else MovieTitles.split(card.title).first,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    card.subtitle?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    card.progress?.takeIf { it.resumable }?.let { progress ->
                        val left = ((progress.durationMillis - progress.positionMillis) / 60_000).coerceAtLeast(1)
                        Text("Restano $left min", style = MaterialTheme.typography.labelSmall)
                        ProgressLine(progress.fraction, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
