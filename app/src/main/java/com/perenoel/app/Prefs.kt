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

    /** Clé ElevenLabs (reprend l'ancienne case unique si ElevenLabs était choisi). */
    var elevenKey: String
        get() = sp.getString("elevenKey", null)
            ?: if (str("voiceEngine") == AiSpeech.ENGINE_ELEVEN) str("voiceKey") else ""
        set(v) = putStr("elevenKey", v)

    /** Clé OpenAI pour la voix (reprend l'ancienne case unique si OpenAI était choisi). */
    var openaiVoiceKey: String
        get() = sp.getString("openaiVoiceKey", null)
            ?: if (str("voiceEngine") == AiSpeech.ENGINE_OPENAI) str("voiceKey") else ""
        set(v) = putStr("openaiVoiceKey", v)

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

    /** Description libre de la voix pour OpenAI (vide = description par défaut). */
    var openaiVoiceStyle: String
        get() = str("openaiVoiceStyle")
        set(v) = putStr("openaiVoiceStyle", v)

    /** Clé pour la voix ; pour OpenAI, reprend la clé de conversation si elle est aussi OpenAI. */
    fun voiceKeyEffective(): String = when (voiceEngine) {
        AiSpeech.ENGINE_ELEVEN -> cleanKey(elevenKey)
        AiSpeech.ENGINE_OPENAI -> cleanKey(openaiVoiceKey).ifEmpty {
            if (provider == "openai") cleanKey(apiKey) else ""
        }
        else -> ""
    }

    fun usesAiVoice(): Boolean =
        voiceEngine != AiSpeech.ENGINE_PHONE && voiceKeyEffective().isNotEmpty()

    /** Afficher le texte des paroles à l'écran (désactivé par défaut). */
    var showText: Boolean
        get() = sp.getBoolean("showText", false)
        set(v) = sp.edit().putBoolean("showText", v).apply()

    /** Visites du lutin et du renne. */
    var visitors: Boolean
        get() = sp.getBoolean("visitors", true)
        set(v) = sp.edit().putBoolean("visitors", v).apply()

    var updateRepo: String
        get() = sp.getString("updateRepo", null) ?: BuildConfig.UPDATE_REPO
        set(v) = putStr("updateRepo", v)

    var autoUpdate: Boolean
        get() = sp.getBoolean("autoUpdate", true)
        set(v) = sp.edit().putBoolean("autoUpdate", v).apply()

    fun effectiveModel(): String =
        model.trim().ifEmpty { defaultModel(provider) }

    companion object {
        /** Retire espaces, retours à la ligne, caractères invisibles et un éventuel « Bearer » collé avec la clé. */
        fun cleanKey(k: String): String =
            k.replace(Regex("[\\s\\u200B-\\u200D\\uFEFF\\u00A0]"), "")
                .removePrefix("Bearer")
                .trim('"', '\'')

        const val DEFAULT_ANTHROPIC = "claude-haiku-5-5"
        const val DEFAULT_OPENAI = "gpt-4.1-mini"
        fun defaultModel(provider: String) =
            if (provider == "openai") DEFAULT_OPENAI else DEFAULT_ANTHROPIC
    }
}
