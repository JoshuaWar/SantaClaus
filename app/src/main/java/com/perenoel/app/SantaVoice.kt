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
 *
 * Chaque phrase a un numéro : seuls les événements de la phrase en cours comptent,
 * et un délai de sécurité garantit qu'une phrase se termine toujours
 * (la bouche ne peut plus rester « bloquée » en train de parler).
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

    private var tts: TextToSpeech = TextToSpeech(appContext, this)
    private var initializing = true
    private var announcedReady = false
    private var appliedVoice: String? = null

    // Phrase en cours
    private var currentId = 0
    private var currentStarted = false
    private var currentFinished = true
    private var currentDone: (() -> Unit)? = null
    /** Phrase à dire dès que la voix du téléphone est (de nouveau) prête. */
    private var pendingPhone: Pair<String, Prefs>? = null

    private var player: MediaPlayer? = null
    private var visualizer: Visualizer? = null

    var ready = false
        private set

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            val id = idOf(utteranceId)
            main.post { started(id) }
        }

        override fun onDone(utteranceId: String?) {
            val id = idOf(utteranceId)
            main.post { finish(id) }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            val id = idOf(utteranceId)
            main.post { finish(id) }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            val id = idOf(utteranceId)
            main.post { finish(id) }
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            val id = idOf(utteranceId)
            main.post { finish(id) }
        }

        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            val id = idOf(utteranceId)
            main.post { if (id == currentId && !currentFinished) listener.onWord() }
        }
    }

    private fun idOf(utteranceId: String?): Int =
        utteranceId?.removePrefix("santa-")?.toIntOrNull() ?: -1

    override fun onInit(status: Int) {
        main.post {
            initializing = false
            if (status == TextToSpeech.SUCCESS) {
                val r = tts.setLanguage(Locale.FRANCE)
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.FRENCH)
                }
                tts.setOnUtteranceProgressListener(progress)
                appliedVoice = null
                ready = true
            } else {
                ready = false
            }
            // Une phrase attendait que la voix soit prête
            val p = pendingPhone
            pendingPhone = null
            if (p != null && !currentFinished) {
                if (ready) speakPhone(p.first, p.second, currentId, allowRetry = false) else finish(currentId)
            }
            if (!announcedReady) {
                announcedReady = true
                listener.onVoiceReady()
            }
        }
    }

    /**
     * Fait parler le Père Noël.
     * [forcePhone] : toujours la voix du téléphone (test dans les réglages).
     * [onDone] : appelé une seule fois quand cette phrase est finie (ou interrompue).
     */
    fun speak(text: String, prefs: Prefs, forcePhone: Boolean = false, onDone: (() -> Unit)? = null) {
        stop()
        val id = ++currentId
        currentStarted = false
        currentFinished = false
        currentDone = onDone

        // Filet de sécurité : quoi qu'il arrive, la phrase se termine.
        main.postDelayed({
            if (id == currentId && !currentFinished) {
                haltEngines()
                finish(id)
            }
        }, 20000L + text.length * 110L)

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
                    if (id != currentId || currentFinished) return@post
                    if (file != null && play(file, id)) return@post
                    if (err != null) listener.onVoiceError(err)
                    speakPhone(text, prefs, id, allowRetry = true)
                }
            }
        } else {
            speakPhone(text, prefs, id, allowRetry = true)
        }
    }

    private fun speakPhone(text: String, prefs: Prefs, id: Int, allowRetry: Boolean) {
        if (!ready) {
            when {
                initializing -> pendingPhone = text to prefs
                allowRetry -> { pendingPhone = text to prefs; restartTts() }
                else -> finish(id)
            }
            return
        }
        applyVoice(prefs.voiceName)
        tts.setPitch(prefs.pitch)
        tts.setSpeechRate(prefs.rate)
        val r = try {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "santa-$id")
        } catch (e: Exception) {
            TextToSpeech.ERROR
        }
        if (r != TextToSpeech.SUCCESS) {
            if (allowRetry) { pendingPhone = text to prefs; restartTts() } else finish(id)
            return
        }
        // Si rien ne démarre en 5 s, la voix du téléphone s'est sans doute endormie : on la relance.
        main.postDelayed({
            if (id == currentId && !currentFinished && !currentStarted) {
                if (allowRetry) { pendingPhone = text to prefs; restartTts() } else finish(id)
            }
        }, 5000)
    }

    /** Recrée le moteur de synthèse vocale du téléphone (après une mise en veille ou une erreur). */
    private fun restartTts() {
        ready = false
        initializing = true
        appliedVoice = null
        try {
            tts.stop()
            tts.shutdown()
        } catch (e: Exception) {
            // ignoré
        }
        tts = TextToSpeech(appContext, this)
    }

    private fun started(id: Int) {
        if (id != currentId || currentFinished || currentStarted) return
        currentStarted = true
        listener.onSpeakStart()
    }

    private fun finish(id: Int) {
        if (id != currentId || currentFinished) return
        currentFinished = true
        val cb = currentDone
        currentDone = null
        listener.onSpeakDone()
        cb?.invoke()
    }

    private fun play(file: File, id: Int): Boolean {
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
                    finish(id)
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                if (player === failed) {
                    releasePlayer()
                    finish(id)
                }
                true
            }
            mp.prepare()
            player = mp
            mp.start()
            attachVisualizer(mp.audioSessionId)
            started(id)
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

    private fun releasePlayer() {
        val p = player ?: return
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
    }

    private fun haltEngines() {
        if (ready) {
            try {
                tts.stop()
            } catch (e: Exception) {
                // ignoré
            }
        }
        releasePlayer()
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
        if (ready) tts.voices?.filter { it.locale.language == "fr" }?.sortedBy { it.name } ?: emptyList() else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    /** Interrompt la phrase en cours (son rappel de fin est appelé). */
    fun stop() {
        pendingPhone = null
        haltEngines()
        finish(currentId)
    }

    fun shutdown() {
        stop()
        main.removeCallbacksAndMessages(null)
        try {
            tts.shutdown()
        } catch (e: Exception) {
            // ignoré
        }
        executor.shutdownNow()
    }
}
