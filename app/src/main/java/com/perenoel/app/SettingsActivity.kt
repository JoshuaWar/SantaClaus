package com.perenoel.app

import android.app.Activity
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.roundToInt

/** Écran des réglages : infos sur l'enfant, consignes, IA, voix, mises à jour. */
class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var childName: EditText
    private lateinit var childAge: EditText
    private lateinit var info: EditText
    private lateinit var instructions: EditText
    private lateinit var phrases: EditText
    private lateinit var provider: RadioGroup
    private lateinit var apiKey: EditText
    private lateinit var model: EditText
    private lateinit var voiceSpinner: Spinner
    private lateinit var pitch: SeekBar
    private lateinit var rate: SeekBar
    private lateinit var updateRepo: EditText
    private lateinit var autoUpdate: CheckBox

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    /** Noms techniques des voix proposées (l'index 0 = voix par défaut). */
    private val voiceNames = ArrayList<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        prefs = Prefs(this)

        childName = findViewById(R.id.childName)
        childAge = findViewById(R.id.childAge)
        info = findViewById(R.id.info)
        instructions = findViewById(R.id.instructions)
        phrases = findViewById(R.id.phrases)
        provider = findViewById(R.id.provider)
        apiKey = findViewById(R.id.apiKey)
        model = findViewById(R.id.model)
        voiceSpinner = findViewById(R.id.voice)
        pitch = findViewById(R.id.pitch)
        rate = findViewById(R.id.rate)
        updateRepo = findViewById(R.id.updateRepo)
        autoUpdate = findViewById(R.id.autoUpdate)

        childName.setText(prefs.childName)
        childAge.setText(prefs.childAge)
        info.setText(prefs.info)
        instructions.setText(prefs.instructions)
        phrases.setText(prefs.customPhrases)
        provider.check(if (prefs.provider == "openai") R.id.providerOpenai else R.id.providerAnthropic)
        apiKey.setText(prefs.apiKey)
        model.setText(prefs.model)
        model.hint = Prefs.defaultModel(prefs.provider)
        provider.setOnCheckedChangeListener { _, _ -> model.hint = Prefs.defaultModel(selectedProvider()) }
        pitch.progress = ((prefs.pitch - 0.4f) * 100f).roundToInt().coerceIn(0, 120)
        rate.progress = ((prefs.rate - 0.5f) * 100f).roundToInt().coerceIn(0, 100)
        updateRepo.setText(prefs.updateRepo)
        autoUpdate.isChecked = prefs.autoUpdate
        findViewById<TextView>(R.id.version).text = getString(R.string.version_fmt, BuildConfig.VERSION_NAME)

        voiceNames.add("")
        setVoiceItems(listOf(getString(R.string.voice_default)))
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                loadVoices()
            }
        }

        findViewById<Button>(R.id.testVoice).setOnClickListener { testVoice() }
        findViewById<Button>(R.id.checkNow).setOnClickListener {
            save()
            Updater.checkAndInstall(this, manual = true)
        }
        findViewById<Button>(R.id.save).setOnClickListener {
            save()
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onPause() {
        super.onPause()
        save()
        tts?.stop()
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    private fun selectedProvider(): String =
        if (provider.checkedRadioButtonId == R.id.providerOpenai) "openai" else "anthropic"

    private fun pitchValue() = 0.4f + pitch.progress / 100f
    private fun rateValue() = 0.5f + rate.progress / 100f

    private fun selectedVoiceName(): String =
        voiceNames.getOrNull(voiceSpinner.selectedItemPosition) ?: ""

    private fun save() {
        prefs.childName = childName.text.toString().trim()
        prefs.childAge = childAge.text.toString().trim()
        prefs.info = info.text.toString().trim()
        prefs.instructions = instructions.text.toString().trim()
        prefs.customPhrases = phrases.text.toString().trim()
        prefs.provider = selectedProvider()
        prefs.apiKey = apiKey.text.toString().trim()
        prefs.model = model.text.toString().trim()
        prefs.pitch = pitchValue()
        prefs.rate = rateValue()
        if (ttsReady) prefs.voiceName = selectedVoiceName()
        prefs.updateRepo = updateRepo.text.toString().trim()
        prefs.autoUpdate = autoUpdate.isChecked
    }

    private fun setVoiceItems(labels: List<String>) {
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        voiceSpinner.adapter = adapter
    }

    private fun loadVoices() {
        val engine = tts ?: return
        val voices = try {
            engine.voices?.filter { it.locale.language == "fr" }?.sortedBy { it.name } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        voiceNames.clear()
        voiceNames.add("")
        val labels = ArrayList<String>()
        labels.add(getString(R.string.voice_default))
        for (v in voices) {
            voiceNames.add(v.name)
            val label = "${v.name} – ${v.locale.displayCountry}"
            labels.add(if (v.isNetworkConnectionRequired) getString(R.string.voice_network, label) else label)
        }
        runOnUiThread {
            setVoiceItems(labels)
            val idx = voiceNames.indexOf(prefs.voiceName)
            voiceSpinner.setSelection(if (idx >= 0) idx else 0)
        }
    }

    private fun testVoice() {
        val engine = tts ?: return
        if (!ttsReady) return
        val name = selectedVoiceName()
        val v = if (name.isEmpty()) null else engine.voices?.firstOrNull { it.name == name }
        if (v != null) engine.setVoice(v) else engine.setLanguage(Locale.FRANCE)
        engine.setPitch(pitchValue())
        engine.setSpeechRate(rateValue())
        engine.speak(getString(R.string.test_sentence), TextToSpeech.QUEUE_FLUSH, null, "test")
    }
}
