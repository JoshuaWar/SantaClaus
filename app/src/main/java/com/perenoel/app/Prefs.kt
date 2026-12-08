package com.perenoel.app

import android.content.Context

/** Tous les réglages de l'application, enregistrés sur le téléphone. */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("perenoel", Context.MODE_PRIVATE)

    private fun str(key: String, def: String = ""): String = sp.getString(key, def) ?: def
    private fun putStr(key: String, value: String) = sp.edit().putString(key, value).apply()

    var childName: String
        get() = str("childName")
        set(v) = putStr("childName", v)

    var childAge: String
        get() = str("childAge")
        set(v) = putStr("childAge", v)

    var info: String
        get() = str("info")
        set(v) = putStr("info", v)

    var instructions: String
        get() = str("instructions")
        set(v) = putStr("instructions", v)

    var customPhrases: String
        get() = str("customPhrases")
        set(v) = putStr("customPhrases", v)

    /** "anthropic" ou "openai" */
    var provider: String
        get() = str("provider", "anthropic")
        set(v) = putStr("provider", v)

    var apiKey: String
        get() = str("apiKey")
        set(v) = putStr("apiKey", v)

    var model: String
        get() = str("model")
        set(v) = putStr("model", v)

    var voiceName: String
        get() = str("voiceName")
        set(v) = putStr("voiceName", v)

    var pitch: Float
        get() = sp.getFloat("pitch", 0.75f)
        set(v) = sp.edit().putFloat("pitch", v).apply()

    var rate: Float
        get() = sp.getFloat("rate", 0.95f)
        set(v) = sp.edit().putFloat("rate", v).apply()

    var updateRepo: String
        get() = sp.getString("updateRepo", null) ?: BuildConfig.UPDATE_REPO
        set(v) = putStr("updateRepo", v)

    var autoUpdate: Boolean
        get() = sp.getBoolean("autoUpdate", true)
        set(v) = sp.edit().putBoolean("autoUpdate", v).apply()

    fun effectiveModel(): String =
        model.trim().ifEmpty { defaultModel(provider) }

    companion object {
        const val DEFAULT_ANTHROPIC = "claude-haiku-5-5"
        const val DEFAULT_OPENAI = "gpt-4.1-mini"
        fun defaultModel(provider: String) =
            if (provider == "openai") DEFAULT_OPENAI else DEFAULT_ANTHROPIC
    }
}
