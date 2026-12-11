package com.perenoel.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.random.Random

class MainActivity : Activity(), SantaVoice.Listener {

    private lateinit var santa: SantaView
    private lateinit var subtitle: TextView
    private lateinit var input: EditText
    private lateinit var prefs: Prefs
    private lateinit var voice: SantaVoice
    private lateinit var brain: SantaBrain

    private var recognizer: SpeechRecognizer? = null
    private val executor = Executors.newSingleThreadExecutor()
    private var updateChecked = false
    private var voiceErrorShown = false

    // Sommeil
    private val handler = Handler(Looper.getMainLooper())
    private var snore: MediaPlayer? = null
    private var lastInteraction = System.currentTimeMillis()
    private var goingToSleep = false
    private var pendingLaugh = false
    private var greetedOnce = false
    private var resumed = false
    private var pausedAt = 0L
    private val sleepSafety = Runnable { if (goingToSleep) fallAsleep() }
    private val listenTimeout = Runnable {
        if (santa.listening) {
            recognizer?.cancel()
            santa.listening = false
        }
    }
    private val sleepCheck = object : Runnable {
        override fun run() {
            checkSleepy()
            handler.postDelayed(this, 5000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = Prefs(this)
        brain = SantaBrain(prefs)
        santa = findViewById(R.id.santa)
        subtitle = findViewById(R.id.subtitle)
        input = findViewById(R.id.input)
        voice = SantaVoice(this, this)

        // Le Père Noël dort quand on ouvre l'application.
        santa.sleep()

        santa.setOnClickListener {
            if (santa.sleeping) {
                wakeUp(greet = true)
                return@setOnClickListener
            }
            onUserActivity()
            val v = santa.touchedVisitor()
            if (v != null) {
                santa.laugh()
                say(Phrases.visitor(v, tapped = true, p = prefs))
            } else {
                sayRandom()
            }
        }
        santa.onSleigh = {
            if (!santa.speaking && !santa.listening && !santa.thinking && !santa.sleeping &&
                !goingToSleep && !isFinishing && Random.nextFloat() < 0.7f
            ) {
                say(Phrases.sleigh(prefs))
            }
        }
        santa.onVisitor = { v ->
            if (!santa.speaking && !santa.listening && !santa.thinking && !goingToSleep && !isFinishing) {
                say(Phrases.visitor(v, tapped = false, p = prefs))
            }
        }
        findViewById<ImageButton>(R.id.mic).setOnClickListener { startListening() }
        findViewById<ImageButton>(R.id.send).setOnClickListener { sendTyped() }
        findViewById<ImageButton>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTyped(); true
            } else {
                false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        subtitle.visibility = if (prefs.showText) View.VISIBLE else View.GONE
        santa.visitorsEnabled = prefs.visitors
        resumed = true
        // Revenu après une longue absence : il s'est rendormi.
        if (pausedAt != 0L && System.currentTimeMillis() - pausedAt > SLEEP_AFTER_MS && !santa.sleeping) {
            santa.sleep()
        }
        if (santa.sleeping) startSnore()
        handler.removeCallbacks(sleepCheck)
        handler.postDelayed(sleepCheck, 5000)
        if (!updateChecked && prefs.autoUpdate) {
            updateChecked = true
            Updater.checkAndInstall(this, manual = false)
        }
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        pausedAt = System.currentTimeMillis()
        handler.removeCallbacks(sleepCheck)
        stopSnore()
        voice.stop()
        recognizer?.cancel()
        santa.listening = false
        santa.speaking = false
        santa.thinking = false
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopSnore()
        voice.shutdown()
        recognizer?.destroy()
        executor.shutdownNow()
        super.onDestroy()
    }

    // --- Parole ---

    /** Fait parler le Père Noël ; [then] est appelé quand la phrase est finie. */
    private fun say(text: String, then: (() -> Unit)? = null) {
        subtitle.text = text
        santa.mood = moodFor(text)
        // Le rire est déclenché quand le son commence vraiment.
        pendingLaugh = text.lowercase(Locale.FRENCH).contains("ho ho")
        // Avec la voix réaliste, il « réfléchit » le temps que l'audio arrive.
        if (prefs.usesAiVoice()) santa.thinking = true
        voice.speak(text, prefs, onDone = then)
    }

    private fun sayRandom() {
        santa.laugh()
        say(Phrases.random(prefs))
    }

    override fun onVoiceReady() {
        // Rien : il dort ; il dira bonjour quand on le réveillera.
    }

    // --- Sommeil ---

    private fun onUserActivity() {
        lastInteraction = System.currentTimeMillis()
        if (goingToSleep) {
            // L'enfant l'a sollicité pendant qu'il s'endormait : il reste éveillé.
            goingToSleep = false
        }
    }

    private fun wakeUp(greet: Boolean) {
        onUserActivity()
        if (!santa.sleeping) return
        stopSnore()
        santa.wake()
        if (greet) {
            santa.laugh()
            say(if (greetedOnce) Phrases.wakeAgain(prefs) else Phrases.wakeFirst(prefs))
        }
        greetedOnce = true
    }

    private fun checkSleepy() {
        if (santa.sleeping || goingToSleep) return
        if (santa.speaking || santa.listening || santa.thinking) return
        if (System.currentTimeMillis() - lastInteraction < SLEEP_AFTER_MS) return
        goingToSleep = true
        santa.yawn()
        handler.postDelayed({
            if (goingToSleep) say(Phrases.tired(prefs)) { if (goingToSleep) fallAsleep() }
        }, 2300)
        // Sécurité : s'il n'a pas pu parler, il s'endort quand même.
        handler.removeCallbacks(sleepSafety)
        handler.postDelayed(sleepSafety, 30000)
    }

    private fun fallAsleep() {
        goingToSleep = false
        handler.removeCallbacks(sleepSafety)
        santa.mood = SantaView.Mood.NEUTRAL
        if (resumed) startSnore() else santa.sleep()
    }

    private fun startSnore() {
        if (snore == null) {
            snore = MediaPlayer.create(this, R.raw.ronflement)?.apply {
                isLooping = true
                setVolume(0.7f, 0.7f)
            }
        }
        // Le dessin et le son démarrent ensemble pour respirer au même rythme.
        santa.sleep()
        snore?.let {
            try {
                it.seekTo(0)
                it.start()
            } catch (e: Exception) {
                // pas de son : il dort quand même
            }
        }
    }

    private fun stopSnore() {
        snore?.let {
            try {
                it.stop()
            } catch (e: Exception) {
                // ignoré
            }
            it.release()
        }
        snore = null
    }

    override fun onSpeakStart() {
        santa.thinking = false
        santa.speaking = true
        if (pendingLaugh) {
            pendingLaugh = false
            santa.laugh()
        }
    }

    override fun onSpeakDone() {
        santa.thinking = false
        santa.speaking = false
        // Il garde son expression un instant, puis redevient calme.
        santa.postDelayed({ if (!santa.speaking) santa.mood = SantaView.Mood.NEUTRAL }, 1500)
    }

    /** Devine l'expression du Père Noël d'après ce qu'il dit. */
    private fun moodFor(text: String): SantaView.Mood {
        val t = text.lowercase(Locale.FRENCH)
        val surprised = listOf("waouh", "wouah", "incroyable", "oh là", "oh la la", "ça alors", "quelle surprise", "pas possible")
        val tender = listOf("fatigué", "sieste", "triste", "pas grave", "peur", "câlin", "calin", "doucement", "rassure", "courage", "pleur", "bobo")
        return when {
            surprised.any { t.contains(it) } -> SantaView.Mood.SURPRISED
            tender.any { t.contains(it) } -> SantaView.Mood.TENDER
            t.trimEnd().endsWith("?") && !t.contains("ho ho") -> SantaView.Mood.CURIOUS
            else -> SantaView.Mood.HAPPY
        }
    }

    override fun onWord() {
        santa.pulse()
    }

    override fun onLevel(level: Float) {
        santa.setLevel(level)
    }

    override fun onVoiceError(message: String) {
        if (!voiceErrorShown) {
            voiceErrorShown = true
            if (isFinishing || isDestroyed) return
            android.app.AlertDialog.Builder(this)
                .setTitle(R.string.voice_error_title)
                .setMessage(getString(R.string.voice_error_fmt, message))
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    // --- Conversation ---

    private fun sendTyped() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        wakeUp(greet = false)
        input.setText("")
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(input.windowToken, 0)
        handleUserText(text)
    }

    private fun handleUserText(text: String) {
        subtitle.text = getString(R.string.you_said, text)
        if (prefs.apiKey.isBlank()) {
            say(getString(R.string.no_key) + " " + Phrases.random(prefs))
            return
        }
        santa.thinking = true
        executor.execute {
            val result: Pair<String?, String?> = try {
                Pair(brain.ask(text), null)
            } catch (e: Exception) {
                Pair(null, e.message ?: e.javaClass.simpleName)
            }
            val reply = result.first
            val error = result.second
            runOnUiThread {
                lastInteraction = System.currentTimeMillis()
                santa.thinking = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (error != null) {
                    Toast.makeText(this, getString(R.string.error_fmt, error), Toast.LENGTH_LONG).show()
                }
                say(reply ?: getString(R.string.brain_error))
            }
        }
    }

    // --- Micro ---

    private fun startListening() {
        wakeUp(greet = false)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, R.string.no_mic, Toast.LENGTH_LONG).show()
            return
        }
        voice.stop()
        santa.speaking = false

        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also {
            it.setRecognitionListener(recognitionListener)
            recognizer = it
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        santa.listening = true
        subtitle.text = getString(R.string.listening)
        r.cancel()
        r.startListening(intent)
        // Sécurité : l'écoute ne peut pas rester bloquée.
        handler.removeCallbacks(listenTimeout)
        handler.postDelayed(listenTimeout, 20000)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_MIC) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else {
            Toast.makeText(this, R.string.mic_denied, Toast.LENGTH_LONG).show()
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!partial.isNullOrBlank()) subtitle.text = getString(R.string.you_said, partial)
        }

        override fun onResults(results: Bundle?) {
            santa.listening = false
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
            if (text.isNullOrEmpty()) say(getString(R.string.not_heard)) else handleUserText(text)
        }

        override fun onError(error: Int) {
            santa.listening = false
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> say(getString(R.string.not_heard))
                SpeechRecognizer.ERROR_CLIENT -> Unit
                else -> subtitle.text = ""
            }
        }
    }

    companion object {
        private const val REQ_MIC = 42
        /** Il s'endort après 5 minutes sans qu'on lui parle. */
        private const val SLEEP_AFTER_MS = 5 * 60 * 1000L
    }
}
