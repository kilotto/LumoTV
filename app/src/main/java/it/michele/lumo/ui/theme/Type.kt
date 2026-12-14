package it.michele.lumo.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.Typography
import it.michele.lumo.R

/** Sora (SIL OFL, licenza in assets/licenses): un solo file con tutti i pesi. */
@OptIn(ExperimentalTextApi::class)
val Sora = FontFamily(
    listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(R.font.sora, weight = it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun TextStyle.sora() = copy(fontFamily = Sora)

val Typography = Typography().run {
    Typography(
        displayLarge = displayLarge.sora(),
        displayMedium = displayMedium.sora(),
        displaySmall = displaySmall.sora(),
        headlineLarge = headlineLarge.sora(),
        headlineMedium = headlineMedium.sora(),
        headlineSmall = headlineSmall.sora(),
        titleLarge = titleLarge.sora(),
        titleMedium = titleMedium.sora(),
        titleSmall = titleSmall.sora(),
        bodyLarge = bodyLarge.sora(),
        bodyMedium = bodyMedium.sora(),
        bodySmall = bodySmall.sora(),
        labelLarge = labelLarge.sora(),
        labelMedium = labelMedium.sora(),
        labelSmall = labelSmall.sora(),
    )
}
