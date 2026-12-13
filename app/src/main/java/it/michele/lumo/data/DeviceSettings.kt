package it.michele.lumo.data

import android.content.Context

/** Impostazioni del dispositivo, uguali per tutti gli account. */
class DeviceSettings(context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Nasconde canali, film e serie in altissima qualità. */
    var hideSuperHigh: Boolean
        get() = preferences.getBoolean("hideSuperHigh", true)
        set(value) = preferences.edit().putBoolean("hideSuperHigh", value).apply()
}
