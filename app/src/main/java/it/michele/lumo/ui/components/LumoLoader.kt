package it.michele.lumo.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * Indicatore di caricamento Lumo, come nella versione Apple: un'eclissi che va e viene
 * (un disco d'ombra che scorre sul sole avorio).
 */
@Composable
fun LumoLoader(size: Dp) {
    val sun = MaterialTheme.colorScheme.primary
    val shadow = MaterialTheme.colorScheme.background
    val phase by rememberInfiniteTransition(label = "loader").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(SWING_MILLIS, easing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)),
            RepeatMode.Reverse,
        ),
        label = "eclissi",
    )
    Canvas(Modifier.size(size)) {
        val side = this.size.width
        val disc = Path().apply { addOval(Rect(Offset.Zero, this@Canvas.size)) }
        clipPath(disc) {
            drawCircle(sun)
            drawCircle(shadow, radius = side * 0.46f, center = center + Offset((phase - 0.5f) * side * 1.5f, side * 0.08f))
        }
        drawCircle(sun.copy(alpha = 0.35f), style = Stroke(maxOf(1.dp.toPx(), side / 30)))
    }
}

/** Il riquadro al centro dello schermo: indicatore, messaggio ed eventuale pulsante. */
@Composable
fun LoadingPanel(message: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.surface.copy(alpha = OPACITY), RoundedCornerShape(18.dp))
            .padding(horizontal = 40.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LumoLoader(46.dp)
        Text(message, style = MaterialTheme.typography.bodyLarge)
        action()
    }
}

/** La versione discreta, per quando dietro c'è già qualcosa da guardare. */
@Composable
fun LoadingCapsule(message: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(MaterialTheme.colorScheme.surface.copy(alpha = OPACITY), RoundedCornerShape(50))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LumoLoader(18.dp)
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}

/** I riquadri di caricamento lasciano intravedere ciò che c'è dietro, senza che le scritte si mescolino. */
private const val OPACITY = 0.75f
private const val SWING_MILLIS = 1_430
