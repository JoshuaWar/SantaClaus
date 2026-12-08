package com.perenoel.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Voix réaliste générée par une IA (ElevenLabs ou OpenAI).
 * Les phrases déjà prononcées sont gardées en mémoire sur le téléphone :
 * elles ne sont payées qu'une fois et se rejouent instantanément.
 */
class AiSpeech(context: Context) {

    private val dir = File(context.cacheDir, "voix")

    /** Renvoie un fichier MP3 de la phrase (à appeler hors du fil principal). */
    fun synthesize(text: String, prefs: Prefs): File {
        val engine = prefs.voiceEngine
        val voice = if (engine == ENGINE_OPENAI) prefs.openaiVoice else prefs.elevenVoiceId
        val apiKey = prefs.voiceKeyEffective()
        if (apiKey.isEmpty()) throw IOException("clé de la voix manquante")

        dir.mkdirs()
        val style = if (engine == ENGINE_OPENAI) prefs.openaiVoiceStyle.trim().ifEmpty { DEFAULT_OPENAI_STYLE } else ""
        // Le style fait partie de la clé du cache : si on change le style, les phrases sont régénérées.
        val name = sha1("$engine|$voice|$style|$text")
        val file = File(dir, "$name.mp3")
        if (file.exists() && file.length() > 0) {
            file.setLastModified(System.currentTimeMillis())
            return file
        }
        val audio = if (engine == ENGINE_OPENAI) openAi(text, voice, style, apiKey) else elevenLabs(text, voice, apiKey)
        if (audio.size < 100) throw IOException("audio vide")
        val tmp = File(dir, "$name.tmp")
        tmp.writeBytes(audio)
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw IOException("impossible d'enregistrer l'audio")
        }
        trimCache()
        return file
    }

    private fun elevenLabs(text: String, voiceId: String, apiKey: String): ByteArray {
        val settings = JSONObject()
            .put("stability", 0.5)
            .put("similarity_boost", 0.75)
            .put("style", 0.3)
            .put("use_speaker_boost", true)
        val body = JSONObject()
            .put("text", text)
            .put("model_id", "eleven_multilingual_v2")
            .put("voice_settings", settings)
        val url = "https://api.elevenlabs.io/v1/text-to-speech/" +
            URLEncoder.encode(voiceId.ifBlank { DEFAULT_ELEVEN_VOICE }, "UTF-8") +
            "?output_format=mp3_44100_128"
        return request("POST", url, mapOf("xi-api-key" to apiKey, "Accept" to "audio/mpeg"), body.toString())
    }

    private fun openAi(text: String, voice: String, style: String, apiKey: String): ByteArray {
        val body = JSONObject()
            .put("model", "gpt-4o-mini-tts")
            .put("voice", voice.ifBlank { "onyx" })
            .put("input", text)
            .put("instructions", style)
            .put("response_format", "mp3")
        return request(
            "POST", "https://api.openai.com/v1/audio/speech",
            mapOf("Authorization" to "Bearer $apiKey"), body.toString()
        )
    }

    private fun trimCache() {
        val files = dir.listFiles { f -> f.name.endsWith(".mp3") } ?: return
        if (files.size <= MAX_CACHE) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_CACHE).forEach { it.delete() }
    }

    companion object {
        const val ENGINE_PHONE = "phone"
        const val ENGINE_ELEVEN = "elevenlabs"
        const val ENGINE_OPENAI = "openai"

        /** Description de la voix envoyée à OpenAI (modifiable dans les réglages). */
        const val DEFAULT_OPENAI_STYLE =
            "Langue : français de France, avec un accent français natif parfait, sans aucun accent anglais ou américain. " +
                "Personnage : le Père Noël, un vieil homme d'environ 70 ans, très gentil. " +
                "Voix : grave, chaude, ronde et légèrement rauque, comme un grand-père jovial. " +
                "Ton : joyeux, tendre et rassurant, avec un sourire dans la voix. " +
                "Rythme : calme et posé, assez lent, avec de petites pauses naturelles. " +
                "Les « Ho ho ho » sont un rire profond, franc et chaleureux qui vient du ventre."

        /** « George » : voix masculine chaleureuse de la bibliothèque ElevenLabs. */
        const val DEFAULT_ELEVEN_VOICE = "JBFqnCBsd6RMkjVDRZzb"
        private const val MAX_CACHE = 300

        /** Voix OpenAI, avec une petite description pour aider à choisir. */
        val OPENAI_VOICES = listOf(
            "onyx" to "onyx (grave)",
            "ash" to "ash (homme, chaleureux, à essayer)",
            "ballad" to "ballad (homme, doux, à essayer)",
            "cedar" to "cedar (homme, posé)",
            "echo" to "echo (homme)",
            "verse" to "verse (homme, expressif)",
            "fable" to "fable",
            "alloy" to "alloy",
            "marin" to "marin",
            "sage" to "sage",
            "coral" to "coral (femme)",
            "nova" to "nova (femme)",
            "shimmer" to "shimmer (femme)"
        )

        /** Liste les voix du compte ElevenLabs : paires (identifiant, nom affiché). */
        fun listElevenVoices(apiKey: String): List<Pair<String, String>> {
            val json = JSONObject(
                String(
                    request("GET", "https://api.elevenlabs.io/v1/voices", mapOf("xi-api-key" to apiKey), null),
                    Charsets.UTF_8
                )
            )
            val arr = json.optJSONArray("voices") ?: JSONArray()
            val out = ArrayList<Pair<String, String>>()
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                val id = v.optString("voice_id")
                if (id.isEmpty()) continue
                val labels = v.optJSONObject("labels")
                val details = listOfNotNull(
                    labels?.optString("gender")?.takeIf { it.isNotBlank() },
                    labels?.optString("age")?.takeIf { it.isNotBlank() },
                    labels?.optString("accent")?.takeIf { it.isNotBlank() }
                ).joinToString(", ")
                val name = v.optString("name", id)
                out.add(id to if (details.isEmpty()) name else "$name ($details)")
            }
            return out.sortedBy { it.second.lowercase() }
        }

        private fun request(method: String, url: String, headers: Map<String, String>, body: String?): ByteArray {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = method
                conn.connectTimeout = 15000
                conn.readTimeout = 45000
                for ((k, v) in headers) conn.setRequestProperty(k, v)
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    throw IOException(explainError(code, err))
                }
                return conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }

        /** Transforme une erreur du serveur en message compréhensible. */
        fun explainError(code: Int, body: String): String {
            val detail = try {
                val o = JSONObject(body)
                o.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: o.optJSONObject("detail")?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: o.optString("detail").takeIf { it.isNotBlank() }
                    ?: body.take(200)
            } catch (e: Exception) {
                body.take(200)
            }
            val hint = when (code) {
                401 -> "Clé refusée (401). Vérifiez que c'est bien une clé de ce service, copiée en entier, et qu'elle n'est pas « restreinte »."
                402 -> "Crédit épuisé (402) : ajoutez du crédit sur votre compte."
                403 -> "Accès refusé (403) : cette clé n'a pas le droit d'utiliser ce service."
                429 -> "Trop de demandes ou crédit épuisé (429) : vérifiez la facturation de votre compte."
                else -> "Erreur $code."
            }
            return "$hint\n\nDétail : $detail"
        }

        private fun sha1(s: String): String =
            MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
