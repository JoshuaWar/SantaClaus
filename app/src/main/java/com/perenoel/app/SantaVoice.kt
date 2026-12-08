package com.perenoel.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * La voix du Père Noël.
 * - Voix réaliste (ElevenLabs / OpenAI) si elle est configurée,
 * - sinon, ou en cas de souci, la synthèse vocale du téléphone.
 */
class SantaVoice(context: Context, private val listener: Listener) : TextToSpeech.OnInitListener {

    interface Listener {
        fun onVoiceReady()
        fun onSpeakStart()
        fun onSpeakDone()
        fun onWord()
        fun onLevel(level: Float)
        fun onVoiceError(message: String)
    }

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val ai = AiSpeech(appContext)
    private val tts: TextToSpeech = TextToSpeech(appContext, this)
    private var appliedVoice: String? = null
    private var counter = 0
    private var token = 0
    private var player: MediaPlayer? = null
    private var visualizer: Visualizer? = null

    var ready = false
        private set

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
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
        }
        main.post { listener.onVoiceReady() }
    }

    /** Fait parler le Père Noël. [forcePhone] = toujours la voix du téléphone (test). */
    fun speak(text: String, prefs: Prefs, forcePhone: Boolean = false) {
        stop()
        val myToken = token
        if (!forcePhone && prefs.usesAiVoice()) {
            executor.execute {
                var error: String? = null
                val file = try {
                    ai.synthesize(text, prefs)
                } catch (e: Exception) {
                    error = e.message ?: e.javaClass.simpleName
                    null
                }
                val err = error
                main.post {
                    if (myToken != token) return@post
                    if (file != null && play(file)) return@post
                    if (err != null) listener.onVoiceError(err)
                    speakPhone(text, prefs)
                }
            }
        } else {
            speakPhone(text, prefs)
        }
    }

    private fun speakPhone(text: String, prefs: Prefs) {
        if (!ready) {
            listener.onSpeakDone()
            return
        }
        applyVoice(prefs.voiceName)
        tts.setPitch(prefs.pitch)
        tts.setSpeechRate(prefs.rate)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "santa-" + counter++)
    }

    private fun play(file: File): Boolean {
        var p: MediaPlayer? = null
        return try {
            val mp = MediaPlayer()
            p = mp
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener { done ->
                if (player === done) {
                    releasePlayer()
                    listener.onSpeakDone()
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                if (player === failed) {
                    releasePlayer()
                    listener.onSpeakDone()
                }
                true
            }
            mp.prepare()
            player = mp
            mp.start()
            attachVisualizer(mp.audioSessionId)
            listener.onSpeakStart()
            true
        } catch (e: Exception) {
            if (player === p) releasePlayer() else p?.release()
            false
        }
    }

    /** Analyse le son joué pour que la bouche suive vraiment la voix. */
    private fun attachVisualizer(sessionId: Int) {
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        try {
            val v = Visualizer(sessionId)
            val range = Visualizer.getCaptureSizeRange()
            v.setCaptureSize(256.coerceIn(range[0], range[1]))
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                    val w = waveform ?: return
                    if (w.isEmpty()) return
                    var sum = 0
                    for (b in w) sum += abs((b.toInt() and 0xFF) - 128)
                    val level = (sum.toFloat() / w.size / 128f * 5f).coerceIn(0f, 1f)
                    main.post { listener.onLevel(level) }
                }

                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {}
            }, Visualizer.getMaxCaptureRate() / 2, true, false)
            v.setEnabled(true)
            visualizer = v
        } catch (e: Exception) {
            visualizer = null
        }
    }

    private fun releasePlayer(): Boolean {
        val p = player ?: return false
        player = null
        try {
            visualizer?.setEnabled(false)
            visualizer?.release()
        } catch (e: Exception) {
            // ignoré
        }
        visualizer = null
        try {
            p.stop()
        } catch (e: Exception) {
            // ignoré
        }
        p.release()
        return true
    }

    private fun applyVoice(name: String) {
        if (name == appliedVoice) return
        appliedVoice = name
        if (name.isBlank()) {
            tts.setLanguage(Locale.FRANCE)
            return
        }
        val v = phoneFrenchVoices().firstOrNull { it.name == name }
        if (v != null) tts.setVoice(v) else tts.setLanguage(Locale.FRANCE)
    }

    /** Voix françaises installées sur le téléphone. */
    fun phoneFrenchVoices(): List<Voice> = try {
        tts.voices?.filter { it.locale.language == "fr" }?.sortedBy { it.name } ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    fun stop() {
        token++
        if (ready) tts.stop()
        if (releasePlayer()) listener.onSpeakDone()
    }

    fun shutdown() {
        stop()
        tts.shutdown()
        executor.shutdownNow()
    }
}
