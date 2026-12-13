package it.michele.lumo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** Ora attuale in secondi Unix, aggiornata di continuo. */
@Composable
fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis() / 1000) {
        while (true) {
            delay(15_000)
            value = System.currentTimeMillis() / 1000
        }
    }
    return now
}

/** "21:15" nel fuso del dispositivo. */
fun clockTime(seconds: Long): String = SimpleDateFormat("HH:mm", Locale.ITALY).format(Date(seconds * 1000))
