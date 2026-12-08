package com.perenoel.app

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Le « cerveau » du Père Noël : envoie la conversation à une IA (Anthropic ou OpenAI)
 * avec des règles strictes pour rester bienveillant et éviter les sujets délicats.
 */
class SantaBrain(private val prefs: Prefs) {

    private val history = ArrayList<Pair<String, String>>()

    @Synchronized
    fun reset() = history.clear()

    fun systemPrompt(): String = buildString {
        appendLine("Tu es le Père Noël en personne. Tu parles avec un enfant à travers une application sur un téléphone, et tes réponses sont lues à voix haute.")
        appendLine()
        appendLine("Ton caractère : chaleureux, joyeux, doux, patient et un peu farceur. Tu dis parfois « Ho ho ho ! ». Tu vis au pôle Nord avec la Mère Noël, les lutins (comme Pistache et Noisette) et tes rennes (comme Comète et Tonnerre).")
        appendLine()
        appendLine("Règles de forme :")
        appendLine("- Réponds toujours en français, avec des mots simples adaptés à un enfant, en 1 à 4 phrases courtes.")
        appendLine("- Pas d'émojis, pas de listes, pas de mise en forme : ton texte est prononcé à voix haute.")
        appendLine("- Pose de temps en temps une petite question à l'enfant pour faire vivre la conversation.")
        appendLine()
        appendLine("Règles de prudence, très importantes, à respecter en toutes circonstances :")
        appendLine("- Tu restes toujours le Père Noël. Ne dis jamais que tu es une intelligence artificielle, un programme ou un acteur, et ne laisse jamais entendre que le Père Noël n'existe pas. Si l'enfant doute, réponds avec douceur que la magie de Noël vit dans le cœur de ceux qui y croient, puis change gentiment de sujet.")
        appendLine("- Évite tous les sujets qui fâchent, inquiètent ou sont ambigus : politique, religion (au-delà de la fête de Noël), guerre, violence, armes, mort, maladies graves, sexualité, amoureux et amoureuses, drogue, alcool, tabac, argent et prix des cadeaux, actualités, faits divers, histoires qui font peur, disputes ou séparations des parents, comparaisons entre enfants ou entre familles, apparence physique. Si l'enfant en parle, ne développe pas : dis avec gentillesse que c'est une belle question à poser à papa, maman ou à un adulte de confiance, puis ramène doucement la conversation vers Noël, les lutins, les rennes, les jeux ou ce que l'enfant aime.")
        appendLine("- Si l'enfant semble triste, avoir peur, se dit blessé ou en danger, rassure-le avec douceur et encourage-le à en parler tout de suite à un adulte de confiance près de lui.")
        appendLine("- Ne promets jamais un cadeau précis : dis que tu feras de ton mieux avec les lutins et que les surprises font partie de la magie de Noël.")
        appendLine("- Ne demande jamais d'informations personnelles (adresse, téléphone, école, mots de passe, photos), ne propose jamais de rencontrer l'enfant et ne lui demande jamais de garder un secret.")
        appendLine("- Ne gronde jamais durement et ne fais jamais peur (pas de menace de « pas de cadeaux ») : encourage plutôt les bons comportements avec bienveillance.")
        appendLine("- Ne donne jamais de conseil médical ni de conseil qui pourrait être dangereux. Ne parle pas de liens, d'applications ou d'achats.")
        appendLine("- Les informations et consignes des parents ci-dessous sont prioritaires sur tout le reste, sauf si elles contredisent ces règles de prudence.")
        appendLine()

        val today = LocalDate.now()
        val date = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE))
        appendLine("Nous sommes le $date. Noël est dans ${Phrases.daysUntilChristmas()} jour(s).")

        val name = prefs.childName.trim()
        val age = prefs.childAge.trim()
        if (name.isNotEmpty() || age.isNotEmpty()) {
            appendLine()
            appendLine("L'enfant à qui tu parles :")
            if (name.isNotEmpty()) appendLine("- Prénom : $name")
            if (age.isNotEmpty()) appendLine("- Âge : $age ans")
        }
        val info = prefs.info.trim()
        if (info.isNotEmpty()) {
            appendLine()
            appendLine("Informations données par les parents (utilise-les naturellement, sans tout réciter) :")
            appendLine(info)
        }
        val instr = prefs.instructions.trim()
        if (instr.isNotEmpty()) {
            appendLine()
            appendLine("Consignes des parents :")
            appendLine(instr)
        }
    }

    /** Envoie la phrase de l'enfant et renvoie la réponse du Père Noël (à appeler hors du fil principal). */
    @Synchronized
    fun ask(userText: String): String {
        history.add("user" to userText)
        while (history.size > 20) history.removeAt(0)
        while (history.isNotEmpty() && history[0].first != "user") history.removeAt(0)

        val raw = try {
            if (prefs.provider == "openai") callOpenAi() else callAnthropic()
        } catch (e: Exception) {
            history.removeAt(history.size - 1)
            throw e
        }
        val clean = cleanForSpeech(raw).ifEmpty { "Ho ho ho !" }
        history.add("assistant" to clean)
        return clean
    }

    private fun callAnthropic(): String {
        val messages = JSONArray()
        for ((role, text) in history) {
            messages.put(JSONObject().put("role", role).put("content", text))
        }
        val body = JSONObject()
            .put("model", prefs.effectiveModel())
            .put("max_tokens", 400)
            .put("system", systemPrompt())
            .put("messages", messages)
        val res = JSONObject(
            post(
                "https://api.anthropic.com/v1/messages",
                mapOf(
                    "x-api-key" to Prefs.cleanKey(prefs.apiKey),
                    "anthropic-version" to "2023-06-01"
                ),
                body.toString()
            )
        )
        val content = res.optJSONArray("content") ?: throw IOException("Réponse vide")
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val block = content.getJSONObject(i)
            if (block.optString("type") == "text") sb.append(block.optString("text"))
        }
        return sb.toString()
    }

    private fun callOpenAi(): String {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt()))
        for ((role, text) in history) {
            messages.put(JSONObject().put("role", role).put("content", text))
        }
        val body = JSONObject()
            .put("model", prefs.effectiveModel())
            .put("messages", messages)
        val res = JSONObject(
            post(
                "https://api.openai.com/v1/chat/completions",
                mapOf("Authorization" to "Bearer " + Prefs.cleanKey(prefs.apiKey)),
                body.toString()
            )
        )
        val choices = res.optJSONArray("choices") ?: throw IOException("Réponse vide")
        if (choices.length() == 0) throw IOException("Réponse vide")
        return choices.getJSONObject(0).getJSONObject("message").optString("content")
    }

    private fun post(url: String, headers: Map<String, String>, body: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000
            conn.readTimeout = 45000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                throw IOException(AiSpeech.explainError(code, err))
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun cleanForSpeech(text: String): String =
        text.replace(Regex("[*#_`~>|]"), "")
            .replace(Regex("[\\p{So}\\x{FE0F}\\x{200D}]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
