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
        get() = sp.getFloat("pitch", 0.9f)
        set(v) = sp.edit().putFloat("pitch", v).apply()

    var rate: Float
        get() = sp.getFloat("rate", 0.92f)
        set(v) = sp.edit().putFloat("rate", v).apply()

    /** "phone", "elevenlabs" ou "openai" */
    var voiceEngine: String
        get() = str("voiceEngine", AiSpeech.ENGINE_PHONE)
        set(v) = putStr("voiceEngine", v)

    var voiceKey: String
        get() = str("voiceKey")
        set(v) = putStr("voiceKey", v)

    var elevenVoiceId: String
        get() = str("elevenVoiceId", AiSpeech.DEFAULT_ELEVEN_VOICE)
        set(v) = putStr("elevenVoiceId", v)

    /** Dernière liste de voix ElevenLabs chargée (JSON [{"id","name"}]). */
    var elevenVoices: String
        get() = str("elevenVoices")
        set(v) = putStr("elevenVoices", v)

    var openaiVoice: String
        get() = str("openaiVoice", "onyx")
        set(v) = putStr("openaiVoice", v)

    /** Clé pour la voix ; pour OpenAI, reprend la clé de conversation si elle est aussi OpenAI. */
    fun voiceKeyEffective(): String = voiceKey.trim().ifEmpty {
        if (voiceEngine == AiSpeech.ENGINE_OPENAI && provider == "openai") apiKey.trim() else ""
    }

    fun usesAiVoice(): Boolean =
        voiceEngine != AiSpeech.ENGINE_PHONE && voiceKeyEffective().isNotEmpty()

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
