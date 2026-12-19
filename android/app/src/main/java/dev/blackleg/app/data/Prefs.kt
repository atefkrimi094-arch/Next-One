package dev.blackleg.app.data

import android.content.Context

object Prefs {
    private const val FILE = "blackleg"
    private const val CONSENT = "consent_accepted_v1"
    private const val AI_BASE_URL = "ai_base_url"
    private const val AI_MODEL = "ai_model"
    private const val AI_KEY = "ai_api_key"

    private fun store(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun consentAccepted(context: Context): Boolean = store(context).getBoolean(CONSENT, false)

    fun acceptConsent(context: Context) {
        store(context).edit().putBoolean(CONSENT, true).apply()
    }

    fun resetConsent(context: Context) {
        store(context).edit().remove(CONSENT).apply()
    }

    fun aiSettings(context: Context): AiSettings {
        val store = store(context)
        return AiSettings(
            baseUrl = store.getString(AI_BASE_URL, null) ?: AiSettings.DEFAULT_BASE_URL,
            model = store.getString(AI_MODEL, null) ?: AiSettings.DEFAULT_MODEL,
            apiKey = store.getString(AI_KEY, null).orEmpty(),
        )
    }

    fun saveAiSettings(context: Context, settings: AiSettings) {
        store(context).edit()
            .putString(AI_BASE_URL, settings.baseUrl.trim())
            .putString(AI_MODEL, settings.model.trim())
            .putString(AI_KEY, settings.apiKey.trim())
            .apply()
    }

    fun clearAiSettings(context: Context) {
        store(context).edit()
            .remove(AI_BASE_URL)
            .remove(AI_MODEL)
            .remove(AI_KEY)
            .apply()
    }
}
