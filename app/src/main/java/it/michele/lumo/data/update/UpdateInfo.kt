package it.michele.lumo.data.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Ciò che dice il file pubblico `versione.json`. Nessun dato dell'utente, nessuna credenziale. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val sha256: String,
    val size: Long,
    val notes: List<String>,
    /** Quando la versione è stata pubblicata (secondi Unix); 0 se il file non lo dice. */
    val published: Long = 0L,
) {
    fun isNewerThan(installedCode: Int) = versionCode > installedCode

    /**
     * L'aggiornamento è obbligatorio se la versione è stata pubblicata da più di [MANDATORY_AFTER_DAYS] giorni.
     * Senza data nel file, o con l'orologio del dispositivo indietro, non lo è mai.
     */
    fun isMandatory(nowSeconds: Long) =
        published > 0 && nowSeconds - published > MANDATORY_AFTER_DAYS * SECONDS_PER_DAY

    companion object {
        /** Null se il file non è valido: codice, link HTTPS e hash SHA-256 (64 cifre esadecimali) sono obbligatori. */
        fun parse(text: String, allowHttp: Boolean = false): UpdateInfo? {
            val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
            fun str(key: String) = (root[key] as? JsonPrimitive)?.contentOrNull?.trim()
            val code = (root["versionCode"] as? JsonPrimitive)?.intOrNull ?: return null
            val url = str("url") ?: return null
            if (!url.startsWith("https://") && !(allowHttp && url.startsWith("http://"))) return null
            val hash = str("sha256")?.lowercase() ?: return null
            if (!HASH.matches(hash)) return null
            val notes = (root["notes"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            return UpdateInfo(
                versionCode = code,
                versionName = str("versionName") ?: code.toString(),
                url = url,
                sha256 = hash,
                size = (root["size"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 } ?: 0L,
                notes = notes,
                published = (root["published"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 } ?: 0L,
            )
        }

        const val MANDATORY_AFTER_DAYS = 7L
        private const val SECONDS_PER_DAY = 86_400L
        private val HASH = Regex("[0-9a-f]{64}")
    }
}

/** Errori dell'aggiornamento, in italiano e con cosa fare. Mai URL nei messaggi. */
sealed class UpdateError(val title: String, val hint: String) : Exception(title) {
    object NoNetwork : UpdateError(
        "Nessuna connessione a Internet",
        "Controlla il Wi-Fi nelle impostazioni della Fire TV, poi riprova.",
    )
    object Unreachable : UpdateError(
        "Non riesco a controllare gli aggiornamenti",
        "Il sito degli aggiornamenti non risponde. Riprova tra qualche minuto.",
    )
    object InvalidFile : UpdateError(
        "File non valido",
        "Il file scaricato è danneggiato ed è stato scartato. Riprova più tardi.",
    )
    object NoSpace : UpdateError(
        "Spazio insufficiente",
        "Libera un po' di spazio (Impostazioni della Fire TV, poi Applicazioni) e riprova.",
    )
    object DownloadFailed : UpdateError(
        "Scaricamento interrotto",
        "Controlla la connessione e riprova.",
    )
    object CannotInstall : UpdateError(
        "Non riesco ad aprire l'installazione",
        "Questa Fire TV non permette di installare da qui. Riprova più tardi.",
    )
}
