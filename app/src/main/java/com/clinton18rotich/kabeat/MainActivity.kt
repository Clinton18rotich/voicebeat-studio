package com.clinton18rotich.kabeat

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var recordButton: Button
    private lateinit var playAllButton: Button
    private lateinit var stopPlaybackButton: Button
    private lateinit var clearAllButton: Button
    private lateinit var exportButton: Button
    private lateinit var bpmInput: EditText
    private lateinit var barsGroup: RadioGroup
    private lateinit var layersList: ListView
    private lateinit var monitorCheckbox: CheckBox
    private lateinit var keySpinner: Spinner
    private lateinit var styleSpinner: Spinner
    private lateinit var generateButton: Button

    private val engine = LoopEngine()
    private val pcmRecorder = PcmRecorder()
    private val mixer = AudioMixer()
    private val recordingHandler = Handler(Looper.getMainLooper())

    private val layers = mutableListOf<AudioLayer>()
    private lateinit var layersAdapter: ArrayAdapter<String>

    private var isInCountIn = false
    private var isRecording = false
    private var nextLayerId = 1

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) beginRecordingSequence()
            else statusText.text = "Mic permission denied"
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
        bpmInput = findViewById(R.id.bpmInput)
        barsGroup = findViewById(R.id.barsGroup)
        layersList = findViewById(R.id.layersList)
        monitorCheckbox = findViewById(R.id.monitorCheckbox)
        keySpinner = findViewById(R.id.keySpinner)
        styleSpinner = findViewById(R.id.styleSpinner)
        generateButton = findViewById(R.id.generateButton)

        keySpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            listOf("C", "D", "E", "F", "G", "A", "Am", "Dm", "Em")
        )
        styleSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Guitar Strum", "Piano Arpeggio", "Guitar + Piano")
        )

        layersAdapter = object : ArrayAdapter<String>(
            this, android.R.layout.simple_list_item_1, mutableListOf()
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = (super.getView(position, convertView, parent) as LinearLayout).apply {
                    orientation = LinearLayout.HORIZONTAL
                    removeAllViews()
                }
                val label = TextView(context).apply {
                    text = getItem(position) ?: ""
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    textSize = 15f
                    setPadding(16, 24, 16, 24)
                }
                val playBtn = Button(context).apply {
                    text = "▶"
                    textSize = 16f
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                val delBtn = Button(context).apply {
                    text = "🗑"
                    textSize = 16f
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                val idx = position
                playBtn.setOnClickListener { soloLayer(layers.getOrNull(idx)) }
                delBtn.setOnClickListener { deleteLayer(layers.getOrNull(idx)) }
                row.addView(label)
                row.addView(playBtn)
                row.addView(delBtn)
                return row
            }
        }
        // hack: don't replace view with LinearLayout since parent expects TextView
        // Instead use a simple string list with buttons below; keep simple rows here:
        layersList.adapter = layersAdapter
        layersList.setOnItemClickListener { _, _, position, _ -> soloLayer(layers.getOrNull(position)) }
        layersList.setOnItemLongClickListener { _, _, position, _ ->
            deleteLayer(layers.getOrNull(position)); true
        }

        recordButton.setOnClickListener {
            when {
                isInCountIn -> cancelCountIn()
                isRecording -> stopRecordingEarly()
                else -> checkPermissionAndRecord()
            }
        }
        playAllButton.setOnClickListener { startLoopPlayback() }
        stopPlaybackButton.setOnClickListener { stopAllPlayback() }
        clearAllButton.setOnClickListener { clearAllLayers() }
        exportButton.setOnClickListener { exportMix() }
        generateButton.setOnClickListener { generateInstrumentLayer() }
    }

    private fun getSelectedBars(): Int = when (barsGroup.checkedRadioButtonId) {
        R.id.bar1 -> 1
        R.id.bar4 -> 4
        else -> 2
    }

    private fun getBpm(): Int =
        bpmInput.text.toString().toIntOrNull()?.coerceIn(40, 240) ?: 90

    private fun loopDurationSamples(): Int {
        val bpm = getBpm()
        val bars = getSelectedBars()
        val ms = engine.getLoopDurationMs(bpm, bars)
        return (ms / 1000.0 * WavUtils.SAMPLE_RATE).toInt()
    }

    private fun checkPermissionAndRecord() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) beginRecordingSequence()
        else requestPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun beginRecordingSequence() {
        stopAllPlayback(false)
        val bpm = getBpm()
        val bars = getSelectedBars()
        val recordMs = engine.getLoopDurationMs(bpm, bars)

        isInCountIn = true
        recordButton.text = "Cancel"
        statusText.text = "Get ready... 4 count-in beeps, then RECORDING for ${"%.1f".format(recordMs / 1000.0)}s"

        engine.start(bpm, 1, { beat, _, total ->
            statusText.text = "Count-in: ${beat + 1}/$total"
        }, {
            isInCountIn = false
            startActualRecording(recordMs)
        })
    }

    private fun startActualRecording(recordMs: Long) {
        val file = File(filesDir, "layer_${nextLayerId}_${System.currentTimeMillis()}.wav")
        isRecording = true
        recordButton.text = getString(R.string.stop)

        val bars = getSelectedBars()
        val barBeats = 4 * bars
        val bpm = getBpm()
        val beatMs = 60000L / bpm

        // Monitor loop (optional)
        if (monitorCheckbox.isChecked && layers.isNotEmpty()) {
            mixer.playLoop(layers.map { it.file }, loopDurationSamples())
        }

        // Visual beat counter
        var recBeat = 0
        val visualRunnable = object : Runnable {
            override fun run() {
                if (!isRecording) return
                val bar = recBeat / 4 + 1
                val beat = recBeat % 4 + 1
                statusText.text = "🔴 REC  Bar $bar/$bars · Beat $beat/4"
                recBeat++
                if (recBeat < barBeats) recordingHandler.postDelayed(this, beatMs)
            }
        }
        statusText.text = "🔴 REC  Bar 1/$bars · Beat 1/4"
        recordingHandler.postDelayed(visualRunnable, beatMs)

        pcmRecorder.start(file, recordMs) { _ ->
            // called on main thread when recording finishes
            finishRecording(file)
        }
    }

    private fun cancelCountIn() {
        isInCountIn = false
        engine.stop()
        recordingHandler.removeCallbacksAndMessages(null)
        recordButton.text = getString(R.string.record)
        statusText.text = "Cancelled count-in"
    }

    private fun stopRecordingEarly() {
        pcmRecorder.stop()
        recordingHandler.removeCallbacksAndMessages(null)
        isRecording = false
        recordButton.text = getString(R.string.record)
        statusText.text = "Stopping..."
    }

    private fun finishRecording(file: File) {
        engine.stop()
        recordingHandler.removeCallbacksAndMessages(null)
        isRecording = false
        recordButton.text = getString(R.string.record)
        if (monitorCheckbox.isChecked) mixer.stop()

        val layer = AudioLayer(nextLayerId++, file, label = "Layer ${nextLayerId - 1}")
        layers.add(layer)
        updateLayersUi()
        playAllButton.isEnabled = true
        clearAllButton.isEnabled = true
        exportButton.isEnabled = true
        statusText.text = "Saved Layer ${layer.id} — looping ${layers.size} layer(s)..."
        startLoopPlayback()
    }

    private fun updateLayersUi() {
        layersAdapter.clear()
        layers.forEach { layersAdapter.add("${it.label} — ${it.file.name}") }
        layersAdapter.notifyDataSetChanged()
    }

    private fun startLoopPlayback() {
        stopAllPlayback(false)
        if (layers.isEmpty()) return
        mixer.playLoop(layers.map { it.file }, loopDurationSamples())
        stopPlaybackButton.isEnabled = true
        statusText.text = "▶ Looping ${layers.size} layer(s)..."
    }

    private fun stopAllPlayback(updateStatus: Boolean = true) {
        mixer.stop()
        stopPlaybackButton.isEnabled = false
        if (updateStatus && layers.isNotEmpty()) {
            statusText.text = "Stopped. Tap Play All to loop."
        }
    }

    private fun soloLayer(layer: AudioLayer?) {
        if (layer == null) return
        stopAllPlayback(false)
        mixer.playOnce(layer.file)
        statusText.text = "Solo: ${layer.label}"
    }

    private fun deleteLayer(layer: AudioLayer?) {
        if (layer == null) return
        stopAllPlayback(false)
        layer.file.delete()
        layers.remove(layer)
        updateLayersUi()
        playAllButton.isEnabled = layers.isNotEmpty()
        clearAllButton.isEnabled = layers.isNotEmpty()
        exportButton.isEnabled = layers.isNotEmpty()
        statusText.text = "Deleted ${layer.label}"
    }

    private fun clearAllLayers() {
        stopAllPlayback(false)
        layers.forEach { it.file.delete() }
        layers.clear()
        nextLayerId = 1
        updateLayersUi()
        playAllButton.isEnabled = false
        clearAllButton.isEnabled = false
        exportButton.isEnabled = false
        statusText.text = "All layers cleared"
    }

    private fun generateInstrumentLayer() {
        stopAllPlayback(false)
        val key = keySpinner.selectedItem.toString()
        val style = styleSpinner.selectedItem.toString()
        val bpm = getBpm()
        val bars = getSelectedBars()
        val file = File(filesDir, "inst_${style.replace(" ", "_")}_${System.currentTimeMillis()}.wav")

        statusText.text = "Generating $style in $key ..."
        val ok = InstrumentGenerator.generate(file, key, style, bpm, bars)
        if (!ok) {
            statusText.text = "Generation failed"
            return
        }
        val layer = AudioLayer(
            nextLayerId++,
            file,
            isInstrument = true,
            label = "$style ($key)"
        )
        layers.add(layer)
        updateLayersUi()
        playAllButton.isEnabled = true
        clearAllButton.isEnabled = true
        exportButton.isEnabled = true
        statusText.text = "Generated ${layer.label} — tapping Play All to loop"
        startLoopPlayback()
    }

    private fun exportMix() {
        if (layers.isEmpty()) return
        stopAllPlayback(false)
        val target = loopDurationSamples()
        val tracks = layers.mapNotNull { WavUtils.readWav(it.file) }
        if (tracks.isEmpty()) {
            statusText.text = "Nothing to export"
            return
        }
        val mix = WavUtils.mixTracks(tracks, target)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "")
        val out = File(dir, "kabeat_mix_$stamp.wav")
        try {
            WavUtils.writeWav(out, mix)
            statusText.text = "Exported: Download/${out.name}"
        } catch (e: Exception) {
            statusText.text = "Export failed: ${e.message}"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAllPlayback(false)
        engine.release()
        pcmRecorder.release()
        mixer.stop()
    }
}
