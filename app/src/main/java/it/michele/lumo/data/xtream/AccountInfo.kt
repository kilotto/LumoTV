package it.michele.lumo.data.xtream

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Stato dell'abbonamento. [expiresAt] è in secondi Unix, null se senza scadenza. */
data class AccountInfo(
    val expiresAt: Long?,
    val maxConnections: Int?,
    val activeConnections: Int?,
    val isTrial: Boolean,
    val serverTimeZone: String?,
)

object AccountParser {
    /**
     * Legge la risposta di player_api.php senza azione. Le API Xtream mescolano stringhe,
     * numeri e null, quindi ogni campo viene letto in modo tollerante.
     */
    fun parse(body: String, nowSeconds: Long): AccountInfo {
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: throw XtreamError.InvalidResponse
        val user = root["user_info"] as? JsonObject ?: throw XtreamError.InvalidResponse
        val expiresAt = user.long("exp_date")?.takeIf { it > 0 }

        if (user.long("auth") != 1L) throw XtreamError.BadCredentials
        when (user.string("status")?.lowercase()) {
            "expired" -> throw XtreamError.Expired(expiresAt)
            "banned", "disabled" -> throw XtreamError.Blocked
        }
        if (expiresAt != null && expiresAt <= nowSeconds) throw XtreamError.Expired(expiresAt)

        return AccountInfo(
            expiresAt = expiresAt,
            maxConnections = user.long("max_connections")?.toInt(),
            activeConnections = user.long("active_cons")?.toInt(),
            isTrial = user.long("is_trial") == 1L,
            serverTimeZone = (root["server_info"] as? JsonObject)?.string("timezone"),
        )
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }

    private fun JsonObject.long(key: String): Long? =
        string(key)?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
}
