package pe.gob.pronabec.smsnotificador.data

import android.content.Context
import pe.gob.pronabec.smsnotificador.BuildConfig

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("pronabec_sms_prefs", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER_URL, BuildConfig.BACKEND_URL) ?: BuildConfig.BACKEND_URL
        set(value) = prefs.edit().putString(KEY_SERVER_URL, value.trim().trimEnd('/')).apply()

    var pauseSeconds: Int
        get() = prefs.getInt(KEY_PAUSE_SECONDS, BuildConfig.SMS_PAUSE_SECONDS).coerceIn(2, 20)
        set(value) = prefs.edit().putInt(KEY_PAUSE_SECONDS, value.coerceIn(2, 20)).apply()

    var selectedSubId: Int
        get() = prefs.getInt(KEY_SUB_ID, -1)
        set(value) = prefs.edit().putInt(KEY_SUB_ID, value).apply()

    var useE164Prefix: Boolean
        get() = prefs.getBoolean(KEY_USE_E164, true)
        set(value) = prefs.edit().putBoolean(KEY_USE_E164, value).apply()

    fun resetToBuildEnvDefaults() {
        prefs.edit()
            .remove(KEY_SERVER_URL)
            .remove(KEY_PAUSE_SECONDS)
            .apply()
    }

    companion object {
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_PAUSE_SECONDS = "pause_seconds"
        private const val KEY_SUB_ID = "selected_sub_id"
        private const val KEY_USE_E164 = "use_e164_prefix"
    }
}
