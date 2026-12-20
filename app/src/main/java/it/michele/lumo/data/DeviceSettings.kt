package it.michele.lumo.data

import android.content.Context

/** Impostazioni del dispositivo, uguali per tutti gli account. */
class DeviceSettings(context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Nasconde canali, film e serie in altissima qualità. */
    var hideSuperHigh: Boolean
        get() = preferences.getBoolean("hideSuperHigh", true)
        set(value) = preferences.edit().putBoolean("hideSuperHigh", value).apply()

    /** Nasconde canali, film e serie per adulti. Attivo di default, come nella versione Apple. */
    var hideAdult: Boolean
        get() = preferences.getBoolean("hideAdult", true)
        set(value) = preferences.edit().putBoolean("hideAdult", value).apply()

    /** Numeri dei canali nascosti dall'utente (un solo account per dispositivo). */
    var hiddenChannels: Set<Int>
        get() = preferences.getStringSet("hiddenChannels", emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        set(value) = preferences.edit().putStringSet("hiddenChannels", value.mapTo(HashSet()) { it.toString() }).apply()

    /** Id delle categorie Live nascoste dall'utente. */
    var hiddenCategories: Set<String>
        get() = preferences.getStringSet("hiddenCategories", emptySet()).orEmpty().toSet()
        set(value) = preferences.edit().putStringSet("hiddenCategories", HashSet(value)).apply()

    /** Secondi di attesa all'avvio di un canale prima di dichiarare che non va (non vale per il Replay). */
    var liveTimeoutSeconds: Int
        get() = preferences.getInt("liveTimeout", 15)
        set(value) = preferences.edit().putInt("liveTimeout", value).apply()
}
