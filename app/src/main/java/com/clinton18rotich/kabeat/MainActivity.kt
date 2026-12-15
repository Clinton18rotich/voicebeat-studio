package com.clinton18rotich.kabeat

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var recordButton: Button
    private lateinit var playAllButton: Button
    private lateinit var stopPlaybackButton: Button
    private lateinit var clearAllButton: Button
    private lateinit var exportButton: Button
    private lateinit var generateIntroButton: Button
    private lateinit var saveIntroButton: Button
    private lateinit var bpmInput: EditText
    private lateinit var barsGroup: RadioGroup
    private lateinit var layersList: ListView
    private lateinit var savedIntrosList: ListView
    private lateinit var monitorCheckbox: CheckBox
    private lateinit var freeRecordCheckbox: CheckBox
    private lateinit var keySpinner: Spinner
    private lateinit var styleSpinner: Spinner
    private lateinit var progressionSpinner: Spinner
    private lateinit var melodyCheckbox: CheckBox
    private lateinit var tuneSpinner: Spinner
    private lateinit var generateButton: Button

    private val engine = LoopEngine()
    private val pcmRecorder = PcmRecorder()
    private val mixer = AudioMixer()
    private val recordingHandler = Handler(Looper.getMainLooper())

    private val layers = mutableListOf<AudioLayer>()
    private lateinit var layersAdapter: ArrayAdapter<String>
    private var savedIntros: List<File> = emptyList()
    private lateinit var savedIntrosAdapter: ArrayAdapter<String>
    private var lastGeneratedIntroFile: File? = null

    private var isInCountIn = false
    private var isRecording = false
    private var isFreeRecording = false
    private var nextLayerId = 1

    private val allKeys = listOf("C Major", "D Major", "E Major", "F Major", "G Major", "A Major", "B Major",
                                 "A Minor", "D Minor", "E Minor", "B Minor")

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                if (freeRecordCheckbox.isChecked) startFreeRecording()
                else beginRecordingSequence()
            } else statusText.text = "Mic permission denied"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status)
        recordButton = findViewById(R.id.recordButton)
        playAllButton = findViewById(R.id.playAllButton)
        stopPlaybackButton = findViewById(R.id.stopPlaybackButton)
        clearAllButton = findViewById(R.id.clearAllButton)
        exportButton = findViewById(R.id.exportButton)
        generateIntroButton = findViewById(R.id.generateIntroButton)
        saveIntroButton = findViewById(R.id.saveIntroButton)
        bpmInput = findViewById(R.id.bpmInput)
        barsGroup = findViewById(R.id.barsGroup)
        layersList = findViewById(R.id.layersList)
        savedIntrosList = findViewById(R.id.savedIntrosList)
        monitorCheckbox = findViewById(R.id.monitorCheckbox)
        freeRecordCheckbox = findViewById(R.id.freeRecordCheckbox)
        keySpinner = findViewById(R.id.keySpinner)
        styleSpinner = findViewById(R.id.styleSpinner)
        progressionSpinner = findViewById(R.id.progressionSpinner)
        melodyCheckbox = findViewById(R.id.melodyCheckbox)
        tuneSpinner = findViewById(R.id.tuneSpinner)
        generateButton = findViewById(R.id.generateButton)

        keySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("🎲 Random Key") + allKeys)
        keySpinner.setSelection(0)
        styleSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Piano — Afrobeats", "Piano — Emotional", "Piano — Gospel", "Piano — Pop",
                   "Guitar — Strum", "Guitar — Fingerpick", "Guitar + Piano"))
        progressionSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Pop", "Emotional", "Afrobeats", "Gospel", "Blues"))
        tuneSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Off", "Subtle", "Strong", "Robot"))

        layersAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        layersList.adapter = layersAdapter
        layersList.setOnItemClickListener { _, _, position, _ -> soloLayer(layers.getOrNull(position)) }
        layersList.setOnItemLongClickListener { _, _, position, _ ->
            val layer = layers.getOrNull(position)
            if (layer != null) { showLayerMenu(layer); true } else false
        }

        savedIntrosAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        savedIntrosList.adapter = savedIntrosAdapter
        savedIntrosList.setOnItemClickListener { _, _, position, _ ->
            val f = savedIntros.getOrNull(position) ?: return@setOnItemClickListener
            mixer.playOnce(f)
            statusText.text = "Playing saved: ${f.name}"
        }
        savedIntrosList.setOnItemLongClickListener { _, _, position, _ ->
            val f = savedIntros.getOrNull(position) ?: return@setOnItemLongClickListener false
            AlertDialog.Builder(this).setTitle("Delete saved intro?")
                .setPositiveButton("Delete") { _, _ ->
                    IntroStore.delete(f)
                    refreshSavedIntros()
                }
                .setNegativeButton("Cancel", null).show()
            true
        }

        recordButton.setOnClickListener {
            when {
                isInCountIn -> cancelCountIn()
                isFreeRecording -> stopFreeRecording()
                isRecording -> stopRecordingEarly()
                else -> checkPermissionAndRecord()
            }
        }
        playAllButton.setOnClickListener { startLoopPlayback() }
        stopPlaybackButton.setOnClickListener { stopAllPlayback() }
        clearAllButton.setOnClickListener { clearAllLayers() }
        exportButton.setOnClickListener { exportMix() }
        generateButton.setOnClickListener { generateInstrumentLayer() }
        generateIntroButton.setOnClickListener { generateIntro() }
        saveIntroButton.setOnClickListener { saveLastIntro() }

        refreshSavedIntros()
    }

    private fun refreshSavedIntros() {
        savedIntros = IntroStore.listIntros(filesDir)
        savedIntrosAdapter.clear()
        savedIntros.forEach { savedIntrosAdapter.add(it.name) }
        savedIntrosAdapter.notifyDataSetChanged()
    }

    private fun saveLastIntro() {
        val src = lastGeneratedIntroFile ?: run {
            statusText.text = "No intro generated yet"
            return
        }
        if (!src.exists()) {
            statusText.text = "Last intro file missing"
            return
        }
        val saved = IntroStore.saveIntro(src, filesDir)
        refreshSavedIntros()
        statusText.text = "💾 Saved ${saved.name}"
    }

    private fun resolveKey(): String {
        val sel = keySpinner.selectedItem.toString()
        return if (sel.contains("Random")) allKeys.random() else sel
    }

    private fun generateIntro() {
        try {
            stopAllPlayback(false)
            val key = resolveKey()
            val style = styleSpinner.selectedItem.toString()
            val bpm = getBpm()
            val file = File(filesDir, "intro_${System.currentTimeMillis()}.wav")

            statusText.text = "Generating unique intro in $key ..."
            thread {
                val ok = IntroComposer.generateIntro(file, key, style, bpm, System.nanoTime())
                runOnUiThread {
                    if (!ok) {
                        statusText.text = "Intro generation failed"
                        return@runOnUiThread
                    }
                    lastGeneratedIntroFile = file
                    saveIntroButton.isEnabled = true
                    statusText.text = "▶ Playing new intro (key $key) — tap 💾 to save"
                    mixer.playOnce(file) {
                        runOnUiThread {
                            if (lastGeneratedIntroFile != null)
                                statusText.text = "Intro done — tap 💾 to save, or 🎲 again for a new one"
                        }
                    }
                }
            }
        } catch (e: Exception) {
            statusText.text = "Intro error: ${e.message}"
        }
    }

    private fun showLayerMenu(layer: AudioLayer) {
        val options = arrayOf("Tune voice", "Delete layer")
        AlertDialog.Builder(this).setTitle(layer.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> tuneVoice(layer)
                    1 -> deleteLayer(layer)
                }
            }.show()
    }

    private fun tuneVoice(layer: AudioLayer) {
        val strength = when (tuneSpinner.selectedItem.toString()) {
            "Subtle" -> VoiceTuner.Strength.SUBTLE
            "Strong" -> VoiceTuner.Strength.STRONG
            "Robot" -> VoiceTuner.Strength.ROBOT
            else -> null
        }
        if (strength == null) {
            statusText.text = "Set Voice Tune dropdown to Subtle / Strong / Robot first"
            return
        }
        val key = resolveKey()
        statusText.text = "Tuning ${layer.label} (${strength.name.lowercase()}) ..."
        thread {
            val ok = VoiceTuner.tune(layer.file, key, strength)
            runOnUiThread {
                statusText.text = if (ok)
                    "Tuned ${layer.label} to $key (${strength.name.lowercase()})"
                else "Tune failed"
            }
        }
    }

    private fun getSelectedBars(): Int = when (barsGroup.checkedRadioButtonId) {
        R.id.bar1 -> 1; R.id.bar4 -> 4; else -> 2
    }

    private fun getBpm(): Int =
        bpmInput.text.toString().toIntOrNull()?.coerceIn(40, 240) ?: 95

    private fun loopDurationSamples(): Int {
        val ms = engine.getLoopDurationMs(getBpm(), getSelectedBars())
        return (ms / 1000.0 * WavUtils.SAMPLE_RATE).toInt()
    }

    private fun checkPermissionAndRecord() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            if (freeRecordCheckbox.isChecked) startFreeRecording()
            else beginRecordingSequence()
        } else requestPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startFreeRecording() {
        stopAllPlayback(false)
        val file = File(filesDir, "layer_${nextLayerId}_free_${System.currentTimeMillis()}.wav")
        isFreeRecording = true; isRecording = true
        recordButton.text = "Stop"
        statusText.text = "🔴 FREE RECORDING — tap Stop when done"
        pcmRecorder.start(file, -1L) { finishRecording(file) }
    }

    private fun stopFreeRecording() {
        if (!isFreeRecording) return
        statusText.text = "Stopping free recording..."
        pcmRecorder.stopAndFinalize()
    }

    private fun beginRecordingSequence() {
        stopAllPlayback(false)
        val bpm = getBpm()
        val recordMs = engine.getLoopDurationMs(bpm, getSelectedBars())
        isInCountIn = true; recordButton.text = "Cancel"
        statusText.text = "Get ready... 4 count-in beeps, then RECORDING for ${"%.1f".format(recordMs / 1000.0)}s"
        engine.start(bpm, 1, { beat, _, total -> statusText.text = "Count-in: ${beat + 1}/$total" }, {
            isInCountIn = false
            startActualRecording(recordMs)
        })
    }

    private fun startActualRecording(recordMs: Long) {
        val file = File(filesDir, "layer_${nextLayerId}_${System.currentTimeMillis()}.wav")
        isRecording = true; recordButton.text = getString(R.string.stop)
        val bars = getSelectedBars(); val barBeats = 4 * bars
        val bpm = getBpm(); val beatMs = 60000L / bpm
        if (monitorCheckbox.isChecked && layers.isNotEmpty()) {
            try { mixer.playLoop(layers.map { it.file }, loopDurationSamples()) }
            catch (e: Exception) { statusText.text = "Monitor failed: ${e.message}" }
        }
        var recBeat = 0
        val visualRunnable = object : Runnable {
            override fun run() {
                if (!isRecording) return
                val bar = recBeat / 4 + 1; val beat = recBeat % 4 + 1
                statusText.text = "🔴 REC  Bar $bar/$bars · Beat $beat/4"
                recBeat++
                if (recBeat < barBeats) recordingHandler.postDelayed(this, beatMs)
            }
        }
        statusText.text = "🔴 REC  Bar 1/$bars · Beat 1/4"
        recordingHandler.postDelayed(visualRunnable, beatMs)
        pcmRecorder.start(file, recordMs) { finishRecording(file) }
    }

    private fun cancelCountIn() {
        isInCountIn = false; engine.stop()
        recordingHandler.removeCallbacksAndMessages(null)
        recordButton.text = getString(R.string.record)
        statusText.text = "Cancelled count-in"
    }

    private fun stopRecordingEarly() {
        pcmRecorder.stopAndFinalize()
        recordingHandler.removeCallbacksAndMessages(null)
        isRecording = false
        recordButton.text = getString(R.string.record)
        statusText.text = "Stopping..."
    }

    private fun finishRecording(file: File) {
        engine.stop()
        recordingHandler.removeCallbacksAndMessages(null)
        isRecording = false; isFreeRecording = false
        recordButton.text = getString(R.string.record)
        if (monitorCheckbox.isChecked) mixer.stop()
        if (!file.exists() || file.length() < 44) {
            statusText.text = "Recording failed (empty)"; return
        }
        val layer = AudioLayer(nextLayerId++, file, label = "Layer ${nextLayerId - 1}")
        layers.add(layer); updateLayersUi()
        playAllButton.isEnabled = true; clearAllButton.isEnabled = true; exportButton.isEnabled = true
        if (freeRecordCheckbox.isChecked) {
            statusText.text = "Saved ${layer.label} (free record) — tap it to play"
        } else {
            statusText.text = "Saved ${layer.label} — looping ${layers.size} layer(s)..."
            startLoopPlayback()
        }
    }

    private fun updateLayersUi() {
        layersAdapter.clear()
        layers.forEach { layersAdapter.add("${it.label} — ${it.file.name}") }
        layersAdapter.notifyDataSetChanged()
    }

    private fun startLoopPlayback() {
        try {
            stopAllPlayback(false)
            if (layers.isEmpty()) return
            mixer.playLoop(layers.map { it.file }, loopDurationSamples())
            stopPlaybackButton.isEnabled = true
            statusText.text = "▶ Looping ${layers.size} layer(s)..."
        } catch (e: Exception) { statusText.text = "Play error: ${e.message}" }
    }

    private fun stopAllPlayback(updateStatus: Boolean = true) {
        try { mixer.stop() } catch (_: Exception) {}
        stopPlaybackButton.isEnabled = false
        if (updateStatus && layers.isNotEmpty()) statusText.text = "Stopped. Tap Play All to loop."
    }

    private fun soloLayer(layer: AudioLayer?) {
        if (layer == null) return
        try { stopAllPlayback(false); mixer.playOnce(layer.file); statusText.text = "Solo: ${layer.label}" }
        catch (e: Exception) { statusText.text = "Solo error: ${e.message}" }
    }

    private fun deleteLayer(layer: AudioLayer?) {
        if (layer == null) return
        stopAllPlayback(false); layer.file.delete(); layers.remove(layer)
        updateLayersUi()
        playAllButton.isEnabled = layers.isNotEmpty()
        clearAllButton.isEnabled = layers.isNotEmpty()
        exportButton.isEnabled = layers.isNotEmpty()
        statusText.text = "Deleted ${layer.label}"
    }

    private fun clearAllLayers() {
        stopAllPlayback(false)
        layers.forEach { it.file.delete() }
        layers.clear(); nextLayerId = 1
        updateLayersUi()
        playAllButton.isEnabled = false; clearAllButton.isEnabled = false; exportButton.isEnabled = false
        statusText.text = "All layers cleared"
    }

    private fun generateInstrumentLayer() {
        try {
            stopAllPlayback(false)
            val key = resolveKey()
            val style = styleSpinner.selectedItem.toString()
            val progression = progressionSpinner.selectedItem.toString()
            val withMelody = melodyCheckbox.isChecked
            val bpm = getBpm(); val bars = getSelectedBars()
            val file = File(filesDir, "inst_${style.replace(" ", "_")}_${System.currentTimeMillis()}.wav")
            statusText.text = "Generating $style in $key ($progression) ..."
            thread {
                val ok = Composer.generate(file, key, style, progression, bpm, bars, withMelody)
                runOnUiThread {
                    if (!ok) { statusText.text = "Generation failed"; return@runOnUiThread }
                    val layer = AudioLayer(nextLayerId++, file, isInstrument = true, label = "$style ($key)")
                    layers.add(layer); updateLayersUi()
                    playAllButton.isEnabled = true; clearAllButton.isEnabled = true; exportButton.isEnabled = true
                    statusText.text = "Generated ${layer.label} — looping"
                    startLoopPlayback()
                }
            }
        } catch (e: Exception) { statusText.text = "Generate error: ${e.message}" }
    }

    private fun exportMix() {
        if (layers.isEmpty()) return
        try {
            stopAllPlayback(false)
            val target = loopDurationSamples()
            val tracks = layers.mapNotNull { WavUtils.readWav(it.file) }
            if (tracks.isEmpty()) { statusText.text = "Nothing to export"; return }
            val mix = WavUtils.mixTracks(tracks, target)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val out = File(dir, "kabeat_mix_$stamp.wav")
            WavUtils.writeWav(out, mix)
            statusText.text = "Exported: Download/${out.name}"
        } catch (e: Exception) { statusText.text = "Export failed: ${e.message}" }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAllPlayback(false)
        try { engine.release() } catch (_: Exception) {}
        try { pcmRecorder.release() } catch (_: Exception) {}
        try { mixer.stop() } catch (_: Exception) {}
    }
}
