package it.michele.lumo.ui.movies

import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

/**
 * Sottotitoli di testo con lo sfondo che lascia aria attorno alle parole (quello di Media3 è
 * aderente al testo e non si può allargare).
 */
@Composable
fun Subtitles(lines: List<CharSequence>, modifier: Modifier = Modifier) {
    if (lines.isEmpty()) return
    val text = buildAnnotatedString {
        lines.forEachIndexed { index, line ->
            if (index > 0) append('\n')
            append(styled(line))
        }
    }
    Text(
        text,
        modifier = modifier
            .widthIn(max = 760.dp)
            .background(Color(0xCC000000), RoundedCornerShape(10.dp))
            .padding(horizontal = 24.dp, vertical = 12.dp),
        color = Color.White,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        textAlign = TextAlign.Center,
    )
}

/** Mantiene corsivo e grassetto del file. */
private fun styled(line: CharSequence): AnnotatedString = buildAnnotatedString {
    append(line.toString().trim('\n'))
    if (line !is Spanned) return@buildAnnotatedString
    line.getSpans(0, line.length, StyleSpan::class.java).forEach { span ->
        val start = line.getSpanStart(span).coerceIn(0, length)
        val end = line.getSpanEnd(span).coerceIn(start, length)
        if (span.style and Typeface.ITALIC != 0) addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
        if (span.style and Typeface.BOLD != 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
    }
}
