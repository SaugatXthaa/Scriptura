package com.scriptura.metropulse

import android.content.Context
import com.scriptura.metropulse.core.SettingsStore

/* SharedPreferences-backed settings (same keys as the web "sc_mp1"). */
actual class SettingsStore actual constructor() {
    private val prefs = AppContext.get().getSharedPreferences("sc_mp1", Context.MODE_PRIVATE)

    actual fun getString(key: String): String? = prefs.getString(key, null)

    actual fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
}
