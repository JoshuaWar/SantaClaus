package com.perenoel.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** La voix du Père Noël (synthèse vocale du téléphone). */
class SantaVoice(context: Context, private val listener: Listener) : TextToSpeech.OnInitListener {

    interface Listener {
        fun onVoiceReady()
        fun onSpeakStart()
        fun onSpeakDone()
        fun onWord()
    }

    private val main = Handler(Looper.getMainLooper())
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext, this)
    private var appliedVoice: String? = null
    private var counter = 0

    var ready = false
        private set

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val r = tts.setLanguage(Locale.FRANCE)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.FRENCH)
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                main.post { listener.onSpeakStart() }
            }

            override fun onDone(utteranceId: String?) {
                main.post { listener.onSpeakDone() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post { listener.onSpeakDone() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                main.post { listener.onSpeakDone() }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                main.post { listener.onSpeakDone() }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                main.post { listener.onWord() }
            }
        })
        ready = true
        main.post { listener.onVoiceReady() }
    }

    fun speak(text: String, prefs: Prefs) {
        if (!ready) {
            listener.onSpeakDone()
            return
        }
        applyVoice(prefs.voiceName)
        tts.setPitch(prefs.pitch)
        tts.setSpeechRate(prefs.rate)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "santa-" + counter++)
    }

    private fun applyVoice(name: String) {
        if (name == appliedVoice) return
        appliedVoice = name
        if (name.isBlank()) {
            tts.setLanguage(Locale.FRANCE)
            return
        }
        val v = try {
            tts.voices?.firstOrNull { it.name == name }
        } catch (e: Exception) {
            null
        }
        if (v != null) tts.setVoice(v) else tts.setLanguage(Locale.FRANCE)
    }

    fun stop() {
        if (ready) tts.stop()
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
