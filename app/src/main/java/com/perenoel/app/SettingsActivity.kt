package com.perenoel.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Écran des réglages : infos sur l'enfant, consignes, IA, voix, mises à jour. */
class SettingsActivity : Activity(), SantaVoice.Listener {

    private lateinit var prefs: Prefs
    private lateinit var childName: EditText
    private lateinit var childAge: EditText
    private lateinit var info: EditText
    private lateinit var instructions: EditText
    private lateinit var phrases: EditText
    private lateinit var provider: RadioGroup
    private lateinit var apiKey: EditText
    private lateinit var model: EditText
    private lateinit var voiceEngine: RadioGroup
    private lateinit var aiVoiceBox: LinearLayout
    private lateinit var voiceKeyHelp: TextView
    private lateinit var voiceKey: EditText
    private lateinit var aiVoiceSpinner: Spinner
    private lateinit var styleBox: LinearLayout
    private lateinit var voiceStyle: EditText
    private lateinit var loadVoicesButton: Button
    private lateinit var voiceSpinner: Spinner
    private lateinit var pitch: SeekBar
    private lateinit var rate: SeekBar
    private lateinit var updateRepo: EditText
    private lateinit var autoUpdate: CheckBox
    private lateinit var showText: CheckBox
    private lateinit var visitors: CheckBox

    private lateinit var voice: SantaVoice
    private val executor = Executors.newSingleThreadExecutor()

    /** Voix du téléphone : noms techniques (index 0 = voix par défaut). */
    private val phoneVoiceNames = ArrayList<String>()
    private var phoneVoicesLoaded = false

    /** Voix IA affichées dans la liste : identifiants. */
    private val aiVoiceIds = ArrayList<String>()
    /** Moteur dont les voix sont actuellement affichées. */
    private var shownEngine = ""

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
        voiceEngine = findViewById(R.id.voiceEngine)
        aiVoiceBox = findViewById(R.id.aiVoiceBox)
        voiceKeyHelp = findViewById(R.id.voiceKeyHelp)
        voiceKey = findViewById(R.id.voiceKey)
        aiVoiceSpinner = findViewById(R.id.aiVoice)
        styleBox = findViewById(R.id.styleBox)
        voiceStyle = findViewById(R.id.voiceStyle)
        voiceStyle.setText(prefs.openaiVoiceStyle)
        voiceStyle.hint = AiSpeech.DEFAULT_OPENAI_STYLE
        loadVoicesButton = findViewById(R.id.loadVoices)
        voiceSpinner = findViewById(R.id.voice)
        pitch = findViewById(R.id.pitch)
        rate = findViewById(R.id.rate)
        updateRepo = findViewById(R.id.updateRepo)
        autoUpdate = findViewById(R.id.autoUpdate)
        showText = findViewById(R.id.showText)
        visitors = findViewById(R.id.visitors)
        showText.isChecked = prefs.showText
        visitors.isChecked = prefs.visitors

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

        voiceEngine.check(
            when (prefs.voiceEngine) {
                AiSpeech.ENGINE_ELEVEN -> R.id.engineEleven
                AiSpeech.ENGINE_OPENAI -> R.id.engineOpenai
                else -> R.id.enginePhone
            }
        )
        refreshAiVoiceUi()
        voiceEngine.setOnCheckedChangeListener { _, _ ->
            rememberAiVoiceSelection()
            refreshAiVoiceUi()
        }

        pitch.progress = ((prefs.pitch - 0.4f) * 100f).roundToInt().coerceIn(0, 120)
        rate.progress = ((prefs.rate - 0.5f) * 100f).roundToInt().coerceIn(0, 100)
        updateRepo.setText(prefs.updateRepo)
        autoUpdate.isChecked = prefs.autoUpdate
        findViewById<TextView>(R.id.version).text = getString(R.string.version_fmt, BuildConfig.VERSION_NAME)

        phoneVoiceNames.add("")
        setSpinnerItems(voiceSpinner, listOf(getString(R.string.voice_default)))
        voice = SantaVoice(this, this)

        findViewById<Button>(R.id.testVoice).setOnClickListener {
            save()
            voice.speak(getString(R.string.test_sentence), prefs, forcePhone = true)
        }
        findViewById<Button>(R.id.testAiVoice).setOnClickListener {
            save()
            if (!prefs.usesAiVoice()) {
                Toast.makeText(this, R.string.need_voice_key, Toast.LENGTH_LONG).show()
            } else {
                voice.speak(getString(R.string.test_sentence), prefs)
            }
        }
        loadVoicesButton.setOnClickListener { loadElevenVoices() }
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
        voice.stop()
    }

    override fun onDestroy() {
        voice.shutdown()
        executor.shutdownNow()
        super.onDestroy()
    }

    // --- SantaVoice.Listener ---

    override fun onVoiceReady() {
        loadPhoneVoices()
    }

    override fun onSpeakStart() {}
    override fun onSpeakDone() {}
    override fun onWord() {}
    override fun onLevel(level: Float) {}

    override fun onVoiceError(message: String) {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle(R.string.voice_error_title)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    // --- Lecture des champs ---

    private fun selectedProvider(): String =
        if (provider.checkedRadioButtonId == R.id.providerOpenai) "openai" else "anthropic"

    private fun selectedEngine(): String = when (voiceEngine.checkedRadioButtonId) {
        R.id.engineEleven -> AiSpeech.ENGINE_ELEVEN
        R.id.engineOpenai -> AiSpeech.ENGINE_OPENAI
        else -> AiSpeech.ENGINE_PHONE
    }

    private fun pitchValue() = 0.4f + pitch.progress / 100f
    private fun rateValue() = 0.5f + rate.progress / 100f

    private fun save() {
        prefs.childName = childName.text.toString().trim()
        prefs.childAge = childAge.text.toString().trim()
        prefs.info = info.text.toString().trim()
        prefs.instructions = instructions.text.toString().trim()
        prefs.customPhrases = phrases.text.toString().trim()
        prefs.provider = selectedProvider()
        prefs.apiKey = apiKey.text.toString().trim()
        prefs.model = model.text.toString().trim()
        rememberAiVoiceSelection()
        prefs.voiceEngine = selectedEngine()
        prefs.openaiVoiceStyle = voiceStyle.text.toString().trim()
        prefs.pitch = pitchValue()
        prefs.rate = rateValue()
        if (phoneVoicesLoaded) {
            prefs.voiceName = phoneVoiceNames.getOrNull(voiceSpinner.selectedItemPosition) ?: ""
        }
        prefs.updateRepo = updateRepo.text.toString().trim()
        prefs.autoUpdate = autoUpdate.isChecked
        prefs.showText = showText.isChecked
        prefs.visitors = visitors.isChecked
    }

    // --- Voix réaliste ---

    /** Enregistre la clé et la voix choisies pour le moteur affiché (chaque service a sa propre clé). */
    private fun rememberAiVoiceSelection() {
        val key = Prefs.cleanKey(voiceKey.text.toString())
        when (shownEngine) {
            AiSpeech.ENGINE_ELEVEN -> prefs.elevenKey = key
            AiSpeech.ENGINE_OPENAI -> prefs.openaiVoiceKey = key
        }
        val id = aiVoiceIds.getOrNull(aiVoiceSpinner.selectedItemPosition) ?: return
        when (shownEngine) {
            AiSpeech.ENGINE_ELEVEN -> prefs.elevenVoiceId = id
            AiSpeech.ENGINE_OPENAI -> prefs.openaiVoice = id
        }
    }

    private fun refreshAiVoiceUi() {
        val engine = selectedEngine()
        shownEngine = engine
        aiVoiceIds.clear()
        val labels = ArrayList<String>()
        var selected = ""

        when (engine) {
            AiSpeech.ENGINE_OPENAI -> {
                for ((id, label) in AiSpeech.OPENAI_VOICES) {
                    aiVoiceIds.add(id); labels.add(label)
                }
                selected = prefs.openaiVoice
                voiceKey.setText(prefs.openaiVoiceKey)
                voiceKeyHelp.setText(R.string.voice_key_help_openai)
            }
            AiSpeech.ENGINE_ELEVEN -> {
                aiVoiceIds.add(AiSpeech.DEFAULT_ELEVEN_VOICE)
                labels.add(getString(R.string.default_eleven_voice))
                try {
                    val arr = JSONArray(prefs.elevenVoices.ifBlank { "[]" })
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.optString("id")
                        if (id.isEmpty() || id == AiSpeech.DEFAULT_ELEVEN_VOICE) continue
                        aiVoiceIds.add(id); labels.add(o.optString("name", id))
                    }
                } catch (e: Exception) {
                    // liste illisible : on garde la voix par défaut
                }
                selected = prefs.elevenVoiceId
                if (selected.isNotEmpty() && selected !in aiVoiceIds) {
                    aiVoiceIds.add(selected); labels.add(selected)
                }
                voiceKey.setText(prefs.elevenKey)
                voiceKeyHelp.setText(R.string.voice_key_help_eleven)
            }
        }

        aiVoiceBox.visibility = if (engine == AiSpeech.ENGINE_PHONE) View.GONE else View.VISIBLE
        styleBox.visibility = if (engine == AiSpeech.ENGINE_OPENAI) View.VISIBLE else View.GONE
        loadVoicesButton.visibility = if (engine == AiSpeech.ENGINE_ELEVEN) View.VISIBLE else View.GONE
        setSpinnerItems(aiVoiceSpinner, labels)
        val idx = aiVoiceIds.indexOf(selected)
        if (idx >= 0) aiVoiceSpinner.setSelection(idx)
    }

    private fun loadElevenVoices() {
        val key = Prefs.cleanKey(voiceKey.text.toString())
        if (key.isEmpty()) {
            Toast.makeText(this, R.string.need_voice_key, Toast.LENGTH_LONG).show()
            return
        }
        rememberAiVoiceSelection()
        loadVoicesButton.isEnabled = false
        executor.execute {
            val result: Pair<List<Pair<String, String>>?, String?> = try {
                Pair(AiSpeech.listElevenVoices(key), null)
            } catch (e: Exception) {
                Pair(null, e.message ?: e.javaClass.simpleName)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                loadVoicesButton.isEnabled = true
                val list = result.first
                if (list == null) {
                    onVoiceError(getString(R.string.voices_error, result.second))
                    return@runOnUiThread
                }
                val arr = JSONArray()
                for ((id, name) in list) arr.put(JSONObject().put("id", id).put("name", name))
                prefs.elevenVoices = arr.toString()
                refreshAiVoiceUi()
                Toast.makeText(this, getString(R.string.voices_loaded, list.size), Toast.LENGTH_SHORT).show()
            }
        }
    }

    // --- Voix du téléphone ---

    private fun loadPhoneVoices() {
        val voices = voice.phoneFrenchVoices()
        phoneVoiceNames.clear()
        phoneVoiceNames.add("")
        val labels = ArrayList<String>()
        labels.add(getString(R.string.voice_default))
        for (v in voices) {
            phoneVoiceNames.add(v.name)
            val label = "${v.name} – ${v.locale.displayCountry}"
            labels.add(if (v.isNetworkConnectionRequired) getString(R.string.voice_network, label) else label)
        }
        setSpinnerItems(voiceSpinner, labels)
        val idx = phoneVoiceNames.indexOf(prefs.voiceName)
        voiceSpinner.setSelection(if (idx >= 0) idx else 0)
        phoneVoicesLoaded = true
    }

    private fun setSpinnerItems(spinner: Spinner, labels: List<String>) {
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
    }
}
