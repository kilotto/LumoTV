package it.michele.lumo.ui.theme

import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

@Composable
fun LumoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ivory,
            onPrimary = Night,
            background = Background,
            onBackground = Ivory,
            surface = SurfaceColor,
            onSurface = Ivory,
            onSurfaceVariant = IvoryMuted,
            error = ErrorColor,
        ),
        typography = Typography,
        content = content,
    )
}
