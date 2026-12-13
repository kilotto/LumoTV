package it.michele.lumo.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import it.michele.lumo.R

/** Sezioni dell'app. Quelle non ancora pronte si vedono ma non si possono scegliere. */
enum class Section(val title: String, val ready: Boolean) {
    LIVE("TV in diretta", true),
    MOVIES("Film", false),
    SERIES("Serie TV", false),
    SETTINGS("Impostazioni", true),
}

@Composable
fun HomeScreen(focused: Section, onOpen: (Section) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 58.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(40.dp, Alignment.CenterVertically),
    ) {
        Image(
            painterResource(R.drawable.logo_lumo),
            contentDescription = "Lumo",
            modifier = Modifier.width(200.dp).clip(RoundedCornerShape(12.dp)),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Section.entries.forEach { section ->
                val modifier = Modifier.weight(1f).height(120.dp)
                if (section.ready) {
                    Card(
                        onClick = { onOpen(section) },
                        modifier = if (section == focused) modifier.focusRequester(focus) else modifier,
                        colors = CardDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            focusedContainerColor = MaterialTheme.colorScheme.primary,
                            focusedContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Tile(section.title)
                    }
                } else {
                    Column(modifier.alpha(0.4f)) { Tile(section.title, "In arrivo") }
                }
            }
        }
    }
}

@Composable
private fun Tile(title: String, note: String? = null) {
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (note != null) Text(note, style = MaterialTheme.typography.labelMedium)
    }
}
