package dev.blackleg.app.data

import android.content.Context

object Prefs {
    private const val FILE = "blackleg"
    private const val CONSENT = "consent_accepted_v1"

    private fun store(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun consentAccepted(context: Context): Boolean = store(context).getBoolean(CONSENT, false)

    fun acceptConsent(context: Context) {
        store(context).edit().putBoolean(CONSENT, true).apply()
    }

    fun resetConsent(context: Context) {
        store(context).edit().remove(CONSENT).apply()
    }
}
